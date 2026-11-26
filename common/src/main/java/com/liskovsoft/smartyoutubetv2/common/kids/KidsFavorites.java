package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SmartTubeKids "Favoritos": videos the child marked with the heart. Stored only on the device
 * (filesDir/kids_favorites.json), newest first. Favourites are also kept longest in the video cache.
 */
public final class KidsFavorites {
    private static final String FILE_NAME = "kids_favorites.json";
    private static final int MAX_FAVORITES = 200;
    private static Map<String, Entry> sEntries;
    @Nullable
    private static java.lang.ref.WeakReference<MediaGroup> sLastRow;

    private static final class Entry {
        String videoId;
        String title;
        String author;
        String channelId;
        String thumbUrl;
        long addedMs;
    }

    private KidsFavorites() {
    }

    public static boolean isEnabled(Context context) {
        KidsData data = KidsData.instance(context);
        return data.isKidsBuild() && data.isFavoritesEnabled();
    }

    public static synchronized boolean isFavorite(Context context, @Nullable String videoId) {
        if (videoId == null) {
            return false;
        }
        ensureLoaded(context);
        return sEntries.containsKey(videoId);
    }

    /**
     * @return true if the video is a favourite now
     */
    public static synchronized boolean toggle(Context context, @Nullable Video video) {
        if (video == null || video.videoId == null) {
            return false;
        }

        ensureLoaded(context);

        if (sEntries.remove(video.videoId) != null) {
            save(context);
            notifyChanged(context);
            return false;
        }

        Entry entry = new Entry();
        entry.videoId = video.videoId;
        entry.title = video.getTitle();
        entry.author = video.getAuthor();
        entry.channelId = video.channelId;
        entry.thumbUrl = video.cardImageUrl;
        entry.addedMs = System.currentTimeMillis();

        // newest first
        Map<String, Entry> result = new LinkedHashMap<>();
        result.put(entry.videoId, entry);
        for (Entry old : sEntries.values()) {
            if (result.size() >= MAX_FAVORITES) {
                break;
            }
            result.put(old.videoId, old);
        }
        sEntries = result;
        save(context);
        notifyChanged(context);
        return true;
    }

    /**
     * Configuration export: the favourites file content ("[]" when empty)
     */
    public static synchronized String exportJson(Context context) {
        ensureLoaded(context);
        save(context);
        File file = new File(context.getFilesDir(), FILE_NAME);
        InputStream is = null;
        try {
            is = new FileInputStream(file);
            return Helpers.toString(is);
        } catch (Exception e) {
            return "[]";
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    /**
     * Configuration import: merged by video id (the device's entries are kept)
     */
    public static synchronized void mergeJson(Context context, String importedJson) {
        String merged = com.liskovsoft.smartyoutubetv2.common.kids.KidsConfig.mergeFavorites(exportJson(context), importedJson);
        try {
            FileOutputStream os = new FileOutputStream(new File(context.getFilesDir(), FILE_NAME));
            try {
                os.write(merged.getBytes("UTF-8"));
            } finally {
                os.close();
            }
        } catch (Exception e) {
            // ignore
        }
        sEntries = null;
        notifyChanged(context);
    }

    /**
     * The 'Favoritos' Home row is updated right away (in place)
     */
    private static void notifyChanged(Context context) {
        Context appContext = context.getApplicationContext();
        com.liskovsoft.smartyoutubetv2.common.utils.Utils.post(() ->
                com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter.instance(appContext).kidsUpdateFavoritesRow());
    }

    /**
     * Is this Home row the 'Favoritos' row?
     */
    public static boolean isRow(@Nullable MediaGroup group) {
        return group != null && sLastRow != null && sLastRow.get() == group;
    }

    /**
     * The favourites, most recently added first
     */
    public static synchronized List<String> getVideoIds(Context context) {
        ensureLoaded(context);
        return new ArrayList<>(sEntries.keySet());
    }

    /**
     * When the video was favourited (0 = not a favourite)
     */
    public static synchronized long getAddedMs(Context context, @Nullable String videoId) {
        if (videoId == null) {
            return 0;
        }
        ensureLoaded(context);
        Entry entry = sEntries.get(videoId);
        return entry != null ? entry.addedMs : 0;
    }

    @Nullable
    public static synchronized String findChannelOf(Context context, String videoId) {
        ensureLoaded(context);
        Entry entry = sEntries.get(videoId);
        return entry != null ? entry.channelId : null;
    }

    public static synchronized int getCount(Context context) {
        ensureLoaded(context);
        return sEntries.size();
    }

    public static synchronized void clear(Context context) {
        sEntries = new LinkedHashMap<>();
        FileHelpers.delete(new File(context.getFilesDir(), FILE_NAME));
        notifyChanged(context);
    }

    /**
     * 'Favoritos' Home row (null when off or empty)
     */
    @Nullable
    public static synchronized MediaGroup createRow(Context context) {
        if (!isEnabled(context)) {
            return null;
        }

        ensureLoaded(context);

        if (sEntries.isEmpty()) {
            return null;
        }

        File thumbs = new File(new File(context.getFilesDir(), "kids_home"), "thumbs");
        List<MediaItem> items = new ArrayList<>();
        for (Entry entry : sEntries.values()) {
            Video video = new Video();
            video.videoId = entry.videoId;
            video.title = entry.title;
            video.author = entry.author;
            video.channelId = entry.channelId;
            File thumb = new File(thumbs, entry.videoId + ".jpg");
            video.cardImageUrl = thumb.length() > 0 ? thumb.getAbsolutePath() : entry.thumbUrl;
            items.add(SimpleMediaItem.from(video));
        }

        MediaGroup row = new KidsChannelGroup(items, KidsStrings.get(context, R.string.kids_favorites_row), null);
        sLastRow = new java.lang.ref.WeakReference<>(row);
        return row;
    }

    private static void ensureLoaded(Context context) {
        if (sEntries != null) {
            return;
        }

        sEntries = new LinkedHashMap<>();
        File file = new File(context.getFilesDir(), FILE_NAME);

        if (!file.exists()) {
            return;
        }

        InputStream is = null;
        try {
            is = new FileInputStream(file);
            JSONArray array = new JSONArray(Helpers.toString(is));
            for (int i = 0; i < array.length(); i++) {
                JSONObject json = array.getJSONObject(i);
                Entry entry = new Entry();
                entry.videoId = json.getString("v");
                entry.title = json.has("t") ? json.optString("t", null) : null;
                entry.author = json.has("a") ? json.optString("a", null) : null;
                entry.channelId = json.has("ch") ? json.optString("ch", null) : null;
                entry.thumbUrl = json.has("th") ? json.optString("th", null) : null;
                entry.addedMs = json.optLong("ts");
                sEntries.put(entry.videoId, entry);
            }
        } catch (Exception e) {
            // ignore
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    private static void save(Context context) {
        try {
            JSONArray array = new JSONArray();
            for (Entry entry : sEntries.values()) {
                JSONObject json = new JSONObject();
                json.put("v", entry.videoId);
                json.putOpt("t", entry.title);
                json.putOpt("a", entry.author);
                json.putOpt("ch", entry.channelId);
                json.putOpt("th", entry.thumbUrl);
                json.put("ts", entry.addedMs);
                array.put(json);
            }
            File file = new File(context.getFilesDir(), FILE_NAME);
            File tmp = new File(file.getPath() + ".tmp");
            FileOutputStream os = new FileOutputStream(tmp);
            try {
                os.write(array.toString().getBytes("UTF-8"));
            } finally {
                os.close();
            }
            if (!tmp.renameTo(file)) {
                FileHelpers.delete(file);
                tmp.renameTo(file);
            }
        } catch (Exception e) {
            // ignore
        }
    }
}
