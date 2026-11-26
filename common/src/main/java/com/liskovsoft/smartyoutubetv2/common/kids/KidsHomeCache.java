package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import io.reactivex.schedulers.Schedulers;

/**
 * SmartTubeKids: kids Home rows persisted to disk (filesDir, survives the process being killed and cache cleanups),
 * with their thumbnails saved next to them (filesDir/kids_home/thumbs). Cards of saved rows load the local files.
 */
final class KidsHomeCache {
    private static final String TAG = KidsHomeCache.class.getSimpleName();
    private static final String FILE_NAME = "kids_home_cache.json";
    private static final int MAX_ITEMS_PER_ROW = 40;
    private static Map<String, Row> sRows;
    private static boolean sSavePending;
    private static File sThumbsDir;
    // Original thumbnail URLs of the rows loaded from disk (their cards use the local file)
    private static final Map<String, String> sOriginalUrls = new HashMap<>();
    // One row at a time, its thumbnails 3 at a time
    private static final java.util.concurrent.ExecutorService sThumbJobs = java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.ExecutorService sThumbDownloads = java.util.concurrent.Executors.newFixedThreadPool(3);

    static final class Row {
        final long timeMs;
        final List<MediaItem> items;

        Row(long timeMs, List<MediaItem> items) {
            this.timeMs = timeMs;
            this.items = items;
        }
    }

    private KidsHomeCache() {
    }

    /**
     * The channel whose saved Home row contains this video, or null
     */
    @Nullable
    static synchronized String findChannelOf(Context context, String videoId) {
        ensureLoaded(context);
        for (Map.Entry<String, Row> entry : sRows.entrySet()) {
            for (MediaItem item : entry.getValue().items) {
                if (item != null && videoId.equals(item.getVideoId())) {
                    return item.getChannelId() != null ? item.getChannelId() : entry.getKey();
                }
            }
        }
        return null;
    }

    @Nullable
    static synchronized Row get(Context context, String channelId) {
        ensureLoaded(context);
        return sRows.get(channelId);
    }

    static synchronized void put(Context context, String channelId, List<MediaItem> items) {
        ensureLoaded(context);
        sRows.put(channelId, new Row(System.currentTimeMillis(), items));
        scheduleSave(context);
    }

    /**
     * Downloads the row's thumbnails into filesDir/kids_home/thumbs/<videoId>.jpg (same URL as the cards, 3 at a time,
     * paused while a video plays) and then saves the row, so the saved Home always has its pictures.
     */
    static void putWithThumbnails(Context context, String channelId, List<MediaItem> items) {
        Context appContext = context.getApplicationContext();
        sThumbJobs.execute(() -> {
            downloadThumbnails(appContext, channelId, items);
            put(appContext, channelId, items);
        });
    }

    /**
     * Saved rows without (all) their thumbnails: download the missing ones (the list isn't touched)
     */
    static void backfillThumbnails(Context context, String channelId, List<MediaItem> items) {
        Context appContext = context.getApplicationContext();
        sThumbJobs.execute(() -> downloadThumbnails(appContext, channelId, items));
    }

    private static void downloadThumbnails(Context appContext, String channelId, List<MediaItem> items) {
        {
            long startMs = android.os.SystemClock.elapsedRealtime();
            int quality = com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData.instance(appContext).getThumbQuality();
            File dir = getThumbsDir(appContext);
            dir.mkdirs();
            List<java.util.concurrent.Callable<Boolean>> tasks = new ArrayList<>();

            for (MediaItem item : items) {
                if (item == null || item.getVideoId() == null || tasks.size() >= MAX_ITEMS_PER_ROW) {
                    continue;
                }
                File target = new File(dir, item.getVideoId() + ".jpg");
                if (target.length() > 0) {
                    continue; // already saved
                }
                String url = com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover.updateThumbnail(Video.from(item), quality);
                if (url == null || url.startsWith("/")) {
                    continue;
                }
                tasks.add(() -> download(url, target));
            }

            int saved = 0;
            try {
                for (java.util.concurrent.Future<Boolean> result : sThumbDownloads.invokeAll(tasks)) {
                    if (Boolean.TRUE.equals(result.get())) {
                        saved++;
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Thumbnails error: %s", e.getMessage());
            }

            if (!tasks.isEmpty()) {
                KidsPerf.log("channel %s: %d of %d thumbnails saved in %d ms", channelId, saved, tasks.size(),
                        android.os.SystemClock.elapsedRealtime() - startMs);
            }
        }
    }

    private static boolean download(String url, File target) {
        java.net.HttpURLConnection connection = null;
        InputStream is = null;
        java.io.OutputStream os = null;
        File tmp = new File(target.getPath() + ".tmp");
        try {
            for (int i = 0; i < 60 && KidsScreenTime.isPlaying(); i++) { // don't compete with the video (2 min max)
                Thread.sleep(2_000);
            }
            connection = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(15_000);
            int code = connection.getResponseCode();
            if (code != 200) {
                logFailure("HTTP " + code + " " + url);
                return false;
            }
            is = connection.getInputStream();
            os = new FileOutputStream(tmp);
            byte[] buffer = new byte[8192];
            int read;
            while ((read = is.read(buffer)) > 0) {
                os.write(buffer, 0, read);
            }
            os.close();
            os = null;
            return tmp.renameTo(target);
        } catch (Exception e) {
            logFailure(e.getClass().getSimpleName() + ": " + e.getMessage() + " " + url);
            return false;
        } finally {
            FileHelpers.closeStream(is);
            FileHelpers.closeStream(os);
            if (connection != null) {
                connection.disconnect();
            }
            if (tmp.exists()) {
                tmp.delete();
            }
        }
    }

    private static int sFailuresLogged;

    private static void logFailure(String message) {
        if (sFailuresLogged++ < 5) { // the first few only
            KidsPerf.log("thumbnail download failed: %s", message);
        }
    }

    private static File getThumbsDir(Context context) {
        return new File(new File(context.getFilesDir(), "kids_home"), "thumbs");
    }

    /**
     * Thumbnails not used by any saved row are deleted
     */
    static synchronized void pruneThumbnails(Context context) {
        ensureLoaded(context);
        java.util.Set<String> used = new java.util.HashSet<>();
        for (Row row : sRows.values()) {
            for (MediaItem item : row.items) {
                if (item.getVideoId() != null) {
                    used.add(item.getVideoId() + ".jpg");
                }
            }
        }
        File[] files = getThumbsDir(context).listFiles();
        if (files == null) {
            return;
        }
        List<File> kept = new ArrayList<>();
        long total = 0;
        int removed = 0;
        for (File file : files) {
            if (!used.contains(file.getName())) {
                file.delete();
                removed++;
            } else {
                kept.add(file);
                total += file.length();
            }
        }
        long before = total;
        if (total > MAX_THUMBS_BYTES) { // cap: oldest files first (they are downloaded again if still needed)
            java.util.Collections.sort(kept, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            for (File file : kept) {
                if (total <= MAX_THUMBS_BYTES * 8 / 10) {
                    break;
                }
                total -= file.length();
                file.delete();
                removed++;
            }
        }
        KidsPerf.log("saved thumbnails: %d KB (was %d KB), %d removed", total / 1024, before / 1024, removed);
    }

    private static final long MAX_THUMBS_BYTES = 150L * 1024 * 1024;

    /**
     * Many channels may be saved in a row: write the file once, a few seconds after the last change
     */
    private static void scheduleSave(Context context) {
        if (sSavePending) {
            return;
        }

        sSavePending = true;
        Schedulers.single().scheduleDirect(() -> {
            synchronized (KidsHomeCache.class) {
                sSavePending = false;
                save(context);
            }
        }, 3, TimeUnit.SECONDS);
    }

    /**
     * Loads the saved rows (also sets the thumbnails folder used by {@link #fromJson})
     */
    static synchronized void init(Context context) {
        ensureLoaded(context);
    }

    static synchronized void clear(Context context) {
        sRows = new HashMap<>();
        FileHelpers.delete(getFile(context));
    }

    private static void ensureLoaded(Context context) {
        if (sRows != null) {
            return;
        }

        sRows = new HashMap<>();
        File file = getFile(context);
        sThumbsDir = getThumbsDir(context);

        if (!file.exists()) {
            seedFromSnapshot(context); // first run: the pack's Home snapshot, refreshed in the background
            return;
        }

        InputStream is = null;
        try {
            is = new FileInputStream(file);
            JSONObject root = new JSONObject(Helpers.toString(is));
            JSONArray rows = root.getJSONArray("rows");
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                JSONArray jsonItems = row.getJSONArray("items");
                List<MediaItem> items = new ArrayList<>();
                for (int j = 0; j < jsonItems.length(); j++) {
                    items.add(fromJson(jsonItems.getJSONObject(j)));
                }
                sRows.put(row.getString("id"), new Row(row.getLong("time"), items));
            }
        } catch (Exception e) {
            Log.e(TAG, "Load error: %s", e.getMessage());
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    /**
     * The active country pack's snapshot/home.json (else the built-in assets/kids/snapshot/home.json): rows saved
     * with time 0, so they are shown at once and fetched again in the background (stale-while-revalidate)
     */
    private static void seedFromSnapshot(Context context) {
        String json = null;
        com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.Pack country =
                com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.country(context);
        if (country != null) {
            json = country.readText("snapshot/home.json");
        }
        if (json == null) {
            InputStream is = null;
            try {
                is = context.getAssets().open("kids/snapshot/home.json");
                json = Helpers.toString(is);
            } catch (Exception e) {
                return; // no snapshot
            } finally {
                FileHelpers.closeStream(is);
            }
        }
        int count = 0;
        for (Map.Entry<String, List<JSONObject>> row : KidsHomeSnapshot.parse(json).entrySet()) {
            List<MediaItem> items = new ArrayList<>();
            for (JSONObject item : row.getValue()) {
                items.add(fromJson(item));
            }
            sRows.put(row.getKey(), new Row(0, items));
            count += items.size();
        }
        KidsPerf.log("Home: snapshot with %d videos in %d channels", count, sRows.size());
    }

    private static void save(Context context) {
        try {
            JSONArray rows = new JSONArray();
            for (Map.Entry<String, Row> entry : sRows.entrySet()) {
                JSONArray items = new JSONArray();
                int count = 0;
                for (MediaItem item : entry.getValue().items) {
                    if (count++ >= MAX_ITEMS_PER_ROW) {
                        break;
                    }
                    items.put(toJson(item));
                }
                JSONObject row = new JSONObject();
                row.put("id", entry.getKey());
                row.put("time", entry.getValue().timeMs);
                row.put("items", items);
                rows.put(row);
            }
            JSONObject root = new JSONObject();
            root.put("rows", rows);

            File file = getFile(context);
            File tmp = new File(file.getPath() + ".tmp");
            FileOutputStream os = new FileOutputStream(tmp);
            try {
                os.write(root.toString().getBytes("UTF-8"));
            } finally {
                os.close();
            }
            if (!tmp.renameTo(file)) {
                FileHelpers.delete(file);
                tmp.renameTo(file);
            }
        } catch (Exception e) {
            Log.e(TAG, "Save error: %s", e.getMessage());
        }
    }

    static JSONObject toJson(MediaItem item) throws Exception {
        JSONObject json = new JSONObject();
        json.put("v", item.getVideoId());
        json.putOpt("t", item.getTitle());
        json.putOpt("a", item.getAuthor());
        json.putOpt("c", item.getChannelId());
        String image = item.getCardImageUrl();
        if (image != null && image.startsWith("/")) { // local thumbnail: keep the original URL
            image = sOriginalUrls.get(item.getVideoId());
        }
        json.putOpt("i", image);
        json.putOpt("b", item.getBackgroundImageUrl());
        json.putOpt("d", item.getBadgeText());
        json.put("p", item.getPublishedDate());
        json.put("l", item.isLive());
        return json;
    }

    static MediaItem fromJson(JSONObject json) {
        Video video = new Video();
        video.videoId = json.optString("v", null);
        video.title = json.optString("t", null);
        video.author = json.optString("a", null);
        video.channelId = json.optString("c", null);
        video.cardImageUrl = json.optString("i", null);
        if (video.videoId != null && video.cardImageUrl != null) {
            sOriginalUrls.put(video.videoId, video.cardImageUrl);
        }
        File thumb = sThumbsDir != null && video.videoId != null ? new File(sThumbsDir, video.videoId + ".jpg") : null;
        if (thumb != null && thumb.length() > 0) {
            video.cardImageUrl = thumb.getAbsolutePath(); // local file: no network, survives cache cleanups
        }
        video.bgImageUrl = json.optString("b", null);
        video.badge = json.optString("d", null);
        video.isLive = json.optBoolean("l", false);
        return SimpleMediaItem.from(video);
    }

    private static File getFile(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }
}
