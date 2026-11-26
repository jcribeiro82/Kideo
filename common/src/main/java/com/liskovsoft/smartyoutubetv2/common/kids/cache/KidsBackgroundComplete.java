package com.liskovsoft.smartyoutubetv2.common.kids.cache;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.os.SystemClock;

import androidx.annotation.Nullable;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DataSpec;
import com.google.android.exoplayer2.upstream.cache.Cache;
import com.google.android.exoplayer2.upstream.cache.CacheUtil;
import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.ExoMediaSourceFactory;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsFavorites;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsScreenTime;
import com.liskovsoft.smartyoutubetv2.common.prefs.AllowedChannelData;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * SmartTubeKids: completes partially saved videos in the background (parent setting, off by default), so they play
 * offline and start instantly. Strict limits so the cache doesn't fill up:
 * <ul>
 *     <li>Favourites first (always candidates; most recently favourited first), own budget ~1 GB.</li>
 *     <li>Then videos played 2+ times or 50%+ saved, ranked by the "most watched" score; budget 20% of the cache size.</li>
 *     <li>Only allowed channels, no error penalty, direct URLs (the URL client; SABR-only answers are skipped).</li>
 *     <li>At most 10 videos per run; never makes room by evicting a video that is watched more than the candidate.</li>
 *     <li>Wi-Fi, charging, battery 50%+, screen off for 5+ min (or the app in the background), 1 GB+ free on the
 *     device. Stops at once when the screen turns on or a video starts.</li>
 * </ul>
 * Runs from a periodic JobScheduler job (API 21+), see {@link KidsCompleteJobService}.
 */
public final class KidsBackgroundComplete {
    private static final int JOB_ID = 42_001;
    private static final int MAX_PER_RUN = 10;
    private static final long FAVOURITES_BUDGET = 1024L * 1024 * 1024; // ~1 GB, apart from the others
    private static final double OTHERS_BUDGET_FRACTION = 0.20;
    private static final long MIN_FREE_SPACE = 1024L * 1024 * 1024;
    private static final long SCREEN_OFF_MS = 5 * 60 * 1000L;
    private static final AtomicBoolean sCancel = new AtomicBoolean();
    private static long sScreenOffSinceMs = -1; // elapsedRealtime, -1 = unknown
    private static boolean sReceiverRegistered;

    private KidsBackgroundComplete() {
    }

    public static boolean isEnabled(Context context) {
        KidsData data = KidsData.instance(context);
        return data.isKidsBuild() && data.isVideoCacheEnabled() && data.isBackgroundCompleteEnabled();
    }

    /**
     * App start and setting changes: (re)schedules or cancels the periodic job, and watches the screen
     */
    public static void apply(Context context) {
        Context app = context.getApplicationContext();
        JobScheduler scheduler = (JobScheduler) app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (scheduler == null) {
            return;
        }
        if (!isEnabled(app)) {
            scheduler.cancel(JOB_ID);
            return;
        }
        registerScreenReceiver(app);
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(app, KidsCompleteJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED) // Wi-Fi
                .setRequiresCharging(true)
                .setPeriodic(60 * 60 * 1000L)
                .build();
        try {
            scheduler.schedule(job);
        } catch (Exception e) {
            KidsPerf.log("background complete: can't schedule (%s)", e.getMessage());
        }
    }

    /**
     * A video starts or the screen turns on: stop downloading now
     */
    public static void cancel() {
        sCancel.set(true);
    }

    private static void registerScreenReceiver(Context app) {
        if (sReceiverRegistered) {
            return;
        }
        sReceiverRegistered = true;
        PowerManager power = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
        sScreenOffSinceMs = power != null && !power.isInteractive() ? SystemClock.elapsedRealtime() : -1;
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        app.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                    sScreenOffSinceMs = -1;
                    cancel();
                } else {
                    sScreenOffSinceMs = SystemClock.elapsedRealtime();
                }
            }
        }, filter);
    }

    /**
     * @return why it can't run now, or null
     */
    @Nullable
    private static String checkConditions(Context context) {
        if (!isEnabled(context)) {
            return "off";
        }
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo info = cm != null ? cm.getActiveNetworkInfo() : null;
        if (info == null || !info.isConnected() || info.getType() != ConnectivityManager.TYPE_WIFI) {
            return "not on Wi-Fi";
        }
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery == null || battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == 0) {
            return "not charging";
        }
        int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level < 0 || level * 100 / Math.max(1, scale) < 50) {
            return "battery below 50%";
        }
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        boolean screenOn = power != null && power.isInteractive();
        boolean appForeground = com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsFun.isForeground();
        if (screenOn && appForeground) {
            return "the app is in use";
        }
        if (!screenOn && sScreenOffSinceMs >= 0 && SystemClock.elapsedRealtime() - sScreenOffSinceMs < SCREEN_OFF_MS) {
            return "screen off for less than 5 min";
        }
        if (KidsScreenTime.isPlaying()) {
            return "a video is playing";
        }
        if (context.getFilesDir().getUsableSpace() < MIN_FREE_SPACE) {
            return "less than 1 GB free on the device";
        }
        return null;
    }

    private static final class Candidate {
        final String videoId;
        final boolean favourite;
        final double score;
        final String channelId;

        Candidate(String videoId, boolean favourite, double score, String channelId) {
            this.videoId = videoId;
            this.favourite = favourite;
            this.score = score;
            this.channelId = channelId;
        }
    }

    /**
     * One run (from the job, off the main thread)
     */
    public static void run(Context context) {
        sCancel.set(false);
        AppPrefs prefs = AppPrefs.instance(context);
        String why = checkConditions(context);
        if (why != null) {
            KidsPerf.log("background complete: skipped (%s)", why);
            return;
        }
        prefs.putLong("kids_bg_last_run", System.currentTimeMillis());

        Cache cache = KidsVideoCache.getCache(context);
        long limit = KidsData.instance(context).getVideoCacheSizeMb() * 1024L * 1024;
        long othersBudget = (long) (limit * OTHERS_BUDGET_FRACTION);
        List<Candidate> candidates = findCandidates(context, cache);
        KidsPerf.log("background complete: %d candidates; budget favourites %d/%d MB, others %d/%d MB", candidates.size(),
                usedBytes(context, true) / (1024 * 1024), FAVOURITES_BUDGET / (1024 * 1024),
                usedBytes(context, false) / (1024 * 1024), othersBudget / (1024 * 1024));

        int done = 0;
        for (Candidate candidate : candidates) {
            if (done >= MAX_PER_RUN || sCancel.get()) {
                break;
            }
            why = checkConditions(context);
            if (why != null) {
                KidsPerf.log("background complete: stopped (%s)", why);
                break;
            }
            long budget = candidate.favourite ? FAVOURITES_BUDGET - usedBytes(context, true) : othersBudget - usedBytes(context, false);
            if (budget <= 0) {
                KidsPerf.log("background complete: %s budget used up", candidate.favourite ? "favourites" : "others");
                continue;
            }
            try {
                if (complete(context, cache, candidate, budget, limit)) {
                    done++;
                }
            } catch (Exception e) {
                KidsPerf.log("background complete: %s failed (%s)", candidate.videoId, e.getClass().getSimpleName());
            }
        }
        prefs.putInt("kids_bg_completed_total", prefs.getInt("kids_bg_completed_total", 0) + done);
        KidsPerf.log("background complete: run finished, %d videos completed", done);
    }

    private static List<Candidate> findCandidates(Context context, Cache cache) {
        AllowedChannelData allowed = AllowedChannelData.instance(context);
        long now = System.currentTimeMillis();
        List<Candidate> favourites = new ArrayList<>();
        for (String videoId : KidsFavorites.getVideoIds(context)) { // most recently favourited first
            KidsVideoStats.Stat stat = KidsVideoStats.peek(context, videoId);
            String channelId = KidsFavorites.findChannelOf(context, videoId);
            if (stat != null && (stat.permanent || stat.fullyCached && KidsVideoCache.isFullyCached(context, videoId))) {
                continue;
            }
            if (channelId != null && allowed.containsChannelId(channelId)) {
                favourites.add(new Candidate(videoId, true, Double.MAX_VALUE, channelId));
            }
        }
        List<Candidate> others = new ArrayList<>();
        for (KidsVideoStats.Stat stat : KidsVideoStats.getAll(context)) {
            if (KidsFavorites.isFavorite(context, stat.videoId) || stat.fullyCached || stat.itag == null
                    || stat.effectiveErrors(now) > 0 || stat.channelId == null || !allowed.containsChannelId(stat.channelId)) {
                continue;
            }
            long cached = KidsVideoCache.cachedBytes(context, stat.videoId, stat.itag);
            long total = KidsVideoCache.contentLength(context, stat.videoId, stat.itag);
            boolean halfWatched = total > 0 && cached * 2 >= total;
            if (cached > 0 && (stat.plays >= 2 || halfWatched)) {
                others.add(new Candidate(stat.videoId, false, KidsVideoStats.keepScore(context, stat), stat.channelId));
            }
        }
        Collections.sort(others, (a, b) -> Double.compare(b.score, a.score));
        List<Candidate> result = new ArrayList<>(favourites);
        result.addAll(others);
        return result;
    }

    private static long usedBytes(Context context, boolean favourites) {
        long sum = 0;
        for (KidsVideoStats.Stat stat : KidsVideoStats.getAll(context)) {
            if (stat.bgBytes > 0 && KidsFavorites.isFavorite(context, stat.videoId) == favourites) {
                sum += stat.bgBytes;
            }
        }
        return sum;
    }

    private static boolean complete(Context context, Cache cache, Candidate candidate, long budget, long limit) throws Exception {
        MediaItemFormatInfo info = YouTubeServiceManager.instance().getMediaItemService().getFormatInfo(candidate.videoId);
        if (info == null || info.isUnplayable()) {
            KidsPerf.log("background complete: %s skipped (no player data)", candidate.videoId);
            return false;
        }

        // The tracks to save: the progressive stream if there is one, else one DASH video + audio pair
        List<String[]> tracks = new ArrayList<>(); // itag, url, length
        String audioItag = null;
        String formats = null;
        MediaFormat progressive = null;
        if (info.getUrlFormats() != null) {
            for (MediaFormat format : info.getUrlFormats()) {
                if (format.getUrl() != null && (progressive == null || "18".equals(format.getITag()))) {
                    progressive = format;
                }
            }
        }
        if (progressive != null) {
            tracks.add(new String[] {progressive.getITag(), progressive.getUrl(), progressive.getClen()});
        } else {
            KidsDashCache.Pair pair = KidsDashCache.pick(candidate.videoId, info);
            if (pair == null) {
                KidsPerf.log("background complete: %s skipped (SABR only, no direct URLs)", candidate.videoId);
                return false;
            }
            KidsDashCache.setContentLengths(cache, pair);
            tracks.add(new String[] {pair.video.getITag(), pair.video.getUrl(), pair.video.getClen()});
            tracks.add(new String[] {pair.audio.getITag(), pair.audio.getUrl(), pair.audio.getClen()});
            audioItag = pair.audio.getITag();
            formats = KidsDashCache.toJson(pair, info.getLengthSeconds());
        }

        // Room: within the budget, and only free space or videos watched less than this one
        long need = 0;
        for (String[] track : tracks) {
            long length = parseLong(track[2]);
            need += Math.max(0, length - KidsVideoCache.cachedBytes(context, candidate.videoId, track[0]));
        }
        if (need > budget) {
            KidsPerf.log("background complete: %s skipped (needs %d MB, budget left %d MB)", candidate.videoId,
                    need / (1024 * 1024), budget / (1024 * 1024));
            return false;
        }
        long free = limit - cache.getCacheSpace();
        if (need > free && KidsVideoCache.evictableBytesBelow(context, candidate.score, candidate.videoId) < need - free) {
            KidsPerf.log("background complete: %s skipped (would evict videos watched more)", candidate.videoId);
            return false;
        }

        long before = KidsVideoCache.cachedBytes(context, candidate.videoId, tracks.get(0)[0])
                + (tracks.size() > 1 ? KidsVideoCache.cachedBytes(context, candidate.videoId, tracks.get(1)[0]) : 0);
        DataSource.Factory factory = new ExoMediaSourceFactory(context).getDownloadDataSourceFactory();
        for (String[] track : tracks) {
            String key = KidsVideoCache.key(candidate.videoId, track[0]);
            DataSpec spec = new DataSpec(Uri.parse(track[1]), 0, C.LENGTH_UNSET, key);
            CacheUtil.cache(spec, cache, null, factory.createDataSource(), null, sCancel);
            if (sCancel.get()) {
                KidsPerf.log("background complete: %s interrupted", candidate.videoId);
                return false;
            }
        }
        long after = KidsVideoCache.cachedBytes(context, candidate.videoId, tracks.get(0)[0])
                + (tracks.size() > 1 ? KidsVideoCache.cachedBytes(context, candidate.videoId, tracks.get(1)[0]) : 0);

        KidsVideoStats.Stat stat = KidsVideoStats.get(context, candidate.videoId);
        synchronized (KidsVideoStats.class) {
            stat.itag = tracks.get(0)[0];
            stat.audioItag = audioItag;
            stat.formats = formats;
            if (stat.channelId == null) {
                stat.channelId = candidate.channelId;
            }
            if (stat.title == null) {
                stat.title = info.getTitle();
            }
            if (stat.author == null) {
                stat.author = info.getAuthor();
            }
            if (stat.durationMs == 0) {
                stat.durationMs = parseLong(info.getLengthSeconds()) * 1000;
            }
            stat.bgBytes += Math.max(0, after - before);
        }
        KidsVideoCache.onStop(context, candidate.videoId, false); // refreshes the 'fully cached' flag
        KidsPerf.log("background complete: %s (+%d MB)%s", candidate.videoId, Math.max(0, after - before) / (1024 * 1024),
                candidate.favourite ? " favourite" : "");
        return true;
    }

    /**
     * Parent screen: "Favoritos guardados: N de M"
     */
    public static int[] getFavouritesSaved(Context context) {
        List<String> ids = KidsFavorites.getVideoIds(context);
        int saved = 0;
        for (String videoId : ids) {
            if (KidsVideoCache.isFullyCached(context, videoId)) {
                saved++;
            }
        }
        return new int[] {saved, ids.size()};
    }

    /**
     * Parent screen: last run, videos completed, MB used by the completion
     */
    public static String getStatus(Context context) {
        AppPrefs prefs = AppPrefs.instance(context);
        long last = prefs.getLong("kids_bg_last_run", 0);
        String when = last == 0 ? "-" : android.text.format.DateFormat.format("dd/MM HH:mm", last).toString();
        long mb = (usedBytes(context, true) + usedBytes(context, false)) / (1024 * 1024);
        return context.getString(com.liskovsoft.smartyoutubetv2.common.R.string.kids_bg_complete_status, when,
                prefs.getInt("kids_bg_completed_total", 0), mb);
    }

    private static long parseLong(@Nullable String value) {
        try {
            return value != null ? Long.parseLong(value.trim()) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
