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
    public static final long ERROR_DECAY_MS = 7L * 24 * 60 * 60 * 1000;
    public static final int PERMANENT_ERRORS = 100; // >= KidsRowOrder.HIDE_ERRORS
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
        public int errors; // failed loads/plays (see recordError)
        public long lastErrorMs;
        public String lastErrorReason;
        public boolean hadErrors; // stays after the counter decays
        public boolean permanent; // failed again after a decayed penalty: hidden and never prefetched (parent clears it)
        public long bgBytes; // bytes saved by the background completion (its budget)

        /**
         * Errors that still count: forgotten 7 days after the last one; a permanent penalty always counts as hidden
         */
        public int effectiveErrors(long nowMs) {
            if (permanent) {
                return PERMANENT_ERRORS;
            }
            return errors > 0 && nowMs - lastErrorMs <= ERROR_DECAY_MS ? errors : 0;
        }

        /**
         * A new failure
         * @return true if it made the penalty permanent (it had failed before and that penalty had decayed)
         */
        public boolean applyError(long nowMs, String reason) {
            boolean decayedBefore = hadErrors && nowMs - lastErrorMs > ERROR_DECAY_MS;
            if (effectiveErrors(nowMs) == 0) {
                errors = 0; // the old ones have decayed
            }
            errors++;
            lastErrorMs = nowMs;
            lastErrorReason = reason;
            hadErrors = true;
            if (decayedBefore && !permanent) {
                permanent = true;
                return true;
            }
            return false;
        }

        public void clearErrors() {
            errors = 0;
            lastErrorMs = 0;
            lastErrorReason = null;
            hadErrors = false;
            permanent = false;
        }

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
        // Favourites are kept before everything else; among them the most recently favourited is kept longest
        long favouritedMs = KidsFavorites.getAddedMs(context, stat.videoId);
        return stat.score() + (favouritedMs > 0 ? 1e6 + favouritedMs / 1e9 : 0);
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

    /**
     * A video failed to load or play: one more error (rows push it back, 3+ hide it, no prefetch)
     */
    public static void recordError(Context context, @Nullable String videoId, String reason) {
        if (videoId == null) {
            return;
        }
        int errors;
        boolean permanent;
        synchronized (KidsVideoStats.class) {
            Stat stat = get(context, videoId);
            permanent = stat.applyError(System.currentTimeMillis(), reason);
            errors = stat.errors;
            save(context);
        }
        com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("video error penalty %s: %d (%s)", videoId, errors, reason);
        if (permanent) {
            com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("video error penalty %s: permanent", videoId);
        }
    }

    /**
     * A full play: one error less (transient failures recover)
     */
    public static synchronized void recordSuccess(Context context, @Nullable String videoId) {
        if (videoId == null) {
            return;
        }
        Stat stat = peek(context, videoId);
        if (stat != null && stat.errors > 0) {
            stat.errors--;
            save(context);
        }
    }

    /**
     * Parent settings: videos penalised now (recent errors or permanent)
     */
    public static synchronized int getPenalisedCount(Context context) {
        ensureLoaded(context);
        long now = System.currentTimeMillis();
        int count = 0;
        for (Stat stat : sStats.values()) {
            if (stat.effectiveErrors(now) > 0) {
                count++;
            }
        }
        return count;
    }

    /**
     * Parent settings "Limpar": all penalties, including the permanent ones and the history
     */
    public static synchronized void clearErrors(Context context) {
        ensureLoaded(context);
        for (Stat stat : sStats.values()) {
            stat.clearErrors();
        }
        save(context);
    }

    public static synchronized int getErrors(Context context, @Nullable String videoId) {
        if (videoId == null) {
            return 0;
        }
        Stat stat = peek(context, videoId);
        return stat != null ? stat.effectiveErrors(System.currentTimeMillis()) : 0;
    }

    /**
     * A copy of all entries
     */
    public static synchronized List<Stat> getAll(Context context) {
        ensureLoaded(context);
        return new ArrayList<>(sStats.values());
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
                if (stat.bgBytes > 0) {
                    json.put("bg", stat.bgBytes);
                }
                if (stat.errors > 0 || stat.hadErrors) {
                    json.put("e", stat.errors);
                    json.put("el", stat.lastErrorMs);
                    json.putOpt("er", stat.lastErrorReason);
                    json.put("he", stat.hadErrors);
                    json.put("pp", stat.permanent);
                }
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

    /**
     * One entry of kids_video_stats.json (all versions: missing fields get their defaults)
     */
    static Stat fromJson(JSONObject json) throws org.json.JSONException {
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
        stat.errors = json.optInt("e");
        stat.lastErrorMs = json.optLong("el");
        stat.lastErrorReason = json.has("er") ? json.optString("er", null) : null;
        stat.hadErrors = json.optBoolean("he", stat.errors > 0);
        stat.permanent = json.optBoolean("pp", false);
        stat.bgBytes = json.optLong("bg");
        return stat;
    }

    /**
     * Bytes of a complete file in the cache (0 = not complete or missing)
     */
    public interface CacheLength {
        long fullLength(String videoId, String itag);
    }

    /**
     * Why a video can't start from the cache, or null if it can (HIT)
     */
    @Nullable
    public static String cacheMissReason(@Nullable Stat stat, CacheLength cache) {
        if (stat == null) {
            return "not in stats";
        }
        if (stat.itag == null) {
            return "no itag saved";
        }
        if (!stat.fullyCached) {
            return "not fully cached";
        }
        if (cache.fullLength(stat.videoId, stat.itag) <= 0) {
            return "file missing or incomplete (key " + stat.videoId + "_" + stat.itag + ")";
        }
        if (stat.audioItag != null && cache.fullLength(stat.videoId, stat.audioItag) <= 0) {
            return "audio file missing or incomplete (key " + stat.videoId + "_" + stat.audioItag + ")";
        }
        if (stat.audioItag != null && stat.formats == null) {
            return "DASH formats not saved";
        }
        return null;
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
                Stat stat = fromJson(array.getJSONObject(i));
                sStats.put(stat.videoId, stat);
            }
        } catch (Exception e) {
            // ignore
        } finally {
            FileHelpers.closeStream(is);
        }
    }
}
