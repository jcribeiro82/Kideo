package com.liskovsoft.smartyoutubetv2.common.kids.cache;

import android.content.Context;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsFavorites;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SmartTubeKids: per video watching stats and the minimal data to replay a cached video offline
 * (filesDir/kids_video_stats.json).
 */
public final class KidsVideoStats {
    private static final String FILE_NAME = "kids_video_stats.json";
    private static Map<String, Stat> sStats;

    public static final class Stat {
        public final String videoId;
        public int plays;
        public int completed;
        public long lastPlayedMs;
        public String itag; // progressive itag, or the video itag of a DASH pair
        public String audioItag; // DASH pair only (null for the progressive stream)
        public String formats; // DASH pair: format details for the local manifest (JSON)
        public long bytes;
        public boolean fullyCached;
        public String title;
        public String author;
        public String channelId;
        public String thumbUrl;
        public long durationMs;

        Stat(String videoId) {
            this.videoId = videoId;
        }

        /**
         * Higher = keep longer in the cache (most watched first, then most recent)
         */
        public double score() {
            return plays + completed * 0.5 + lastPlayedMs / 1e13;
        }
    }

    /**
     * Cache priority: the child's favourites ('Favoritos') count as the most watched, then {@link Stat#score()}
     */
    public static double keepScore(Context context, @Nullable Stat stat) {
        if (stat == null) {
            return -1;
        }
        return stat.score() + (KidsFavorites.isFavorite(context, stat.videoId) ? 1e6 : 0);
    }

    private KidsVideoStats() {
    }

    public static synchronized Stat get(Context context, String videoId) {
        ensureLoaded(context);
        Stat stat = sStats.get(videoId);
        if (stat == null) {
            stat = new Stat(videoId);
            sStats.put(videoId, stat);
        }
        return stat;
    }

    @Nullable
    public static synchronized Stat peek(Context context, String videoId) {
        ensureLoaded(context);
        return sStats.get(videoId);
    }

    /**
     * Fully cached videos, favourites and most watched first
     */
    public static synchronized List<Stat> getFullyCached(Context context) {
        ensureLoaded(context);
        List<Stat> result = new ArrayList<>();
        for (Stat stat : sStats.values()) {
            if (stat.fullyCached) {
                result.add(stat);
            }
        }
        Collections.sort(result, (a, b) -> Double.compare(keepScore(context, b), keepScore(context, a)));
        return result;
    }

    public static synchronized void clearCacheFlags(Context context) {
        ensureLoaded(context);
        for (Stat stat : sStats.values()) {
            stat.fullyCached = false;
            stat.bytes = 0;
        }
        save(context);
    }

    public static synchronized void save(Context context) {
        if (sStats == null) {
            return;
        }

        try {
            JSONArray array = new JSONArray();
            for (Stat stat : sStats.values()) {
                JSONObject json = new JSONObject();
                json.put("v", stat.videoId);
                json.put("p", stat.plays);
                json.put("c", stat.completed);
                json.put("l", stat.lastPlayedMs);
                json.putOpt("i", stat.itag);
                json.putOpt("ai", stat.audioItag);
                json.putOpt("fm", stat.formats);
                json.put("b", stat.bytes);
                json.put("f", stat.fullyCached);
                json.putOpt("t", stat.title);
                json.putOpt("a", stat.author);
                json.putOpt("ch", stat.channelId);
                json.putOpt("th", stat.thumbUrl);
                json.put("d", stat.durationMs);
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

    private static void ensureLoaded(Context context) {
        if (sStats != null) {
            return;
        }

        sStats = new LinkedHashMap<>();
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
                Stat stat = new Stat(json.getString("v"));
                stat.plays = json.optInt("p");
                stat.completed = json.optInt("c");
                stat.lastPlayedMs = json.optLong("l");
                stat.itag = json.has("i") ? json.optString("i", null) : null;
                stat.audioItag = json.has("ai") ? json.optString("ai", null) : null;
                stat.formats = json.has("fm") ? json.optString("fm", null) : null;
                stat.bytes = json.optLong("b");
                stat.fullyCached = json.optBoolean("f");
                stat.title = json.has("t") ? json.optString("t", null) : null;
                stat.author = json.has("a") ? json.optString("a", null) : null;
                stat.channelId = json.has("ch") ? json.optString("ch", null) : null;
                stat.thumbUrl = json.has("th") ? json.optString("th", null) : null;
                stat.durationMs = json.optLong("d");
                sStats.put(stat.videoId, stat);
            }
        } catch (Exception e) {
            // ignore
        } finally {
            FileHelpers.closeStream(is);
        }
    }
}
