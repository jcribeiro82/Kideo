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
 * SmartTubeKids: kids Home rows persisted to disk (filesDir, survives the process being killed and cache cleanups).
 */
final class KidsHomeCache {
    private static final String TAG = KidsHomeCache.class.getSimpleName();
    private static final String FILE_NAME = "kids_home_cache.json";
    private static final int MAX_ITEMS_PER_ROW = 40;
    private static Map<String, Row> sRows;
    private static boolean sSavePending;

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

        if (!file.exists()) {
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

    private static JSONObject toJson(MediaItem item) throws Exception {
        JSONObject json = new JSONObject();
        json.put("v", item.getVideoId());
        json.putOpt("t", item.getTitle());
        json.putOpt("a", item.getAuthor());
        json.putOpt("c", item.getChannelId());
        json.putOpt("i", item.getCardImageUrl());
        json.putOpt("b", item.getBackgroundImageUrl());
        json.putOpt("d", item.getBadgeText());
        json.put("p", item.getPublishedDate());
        json.put("l", item.isLive());
        return json;
    }

    private static MediaItem fromJson(JSONObject json) {
        Video video = new Video();
        video.videoId = json.optString("v", null);
        video.title = json.optString("t", null);
        video.author = json.optString("a", null);
        video.channelId = json.optString("c", null);
        video.cardImageUrl = json.optString("i", null);
        video.bgImageUrl = json.optString("b", null);
        video.badge = json.optString("d", null);
        video.isLive = json.optBoolean("l", false);
        return SimpleMediaItem.from(video);
    }

    private static File getFile(Context context) {
        return new File(context.getFilesDir(), FILE_NAME);
    }
}
