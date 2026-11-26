package com.liskovsoft.smartyoutubetv2.common.kids.cache;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;

import androidx.annotation.Nullable;

import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.cache.Cache;
import com.google.android.exoplayer2.upstream.cache.CacheDataSource;
import com.google.android.exoplayer2.upstream.cache.CacheDataSourceFactory;
import com.google.android.exoplayer2.upstream.cache.CacheEvictor;
import com.google.android.exoplayer2.upstream.cache.CacheSpan;
import com.google.android.exoplayer2.upstream.cache.ContentMetadata;
import com.google.android.exoplayer2.upstream.cache.SimpleCache;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.youtubeapi.service.UrlFormatsOption;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsContentFilter;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableSet;
import java.util.Set;

/**
 * SmartTubeKids video cache (kids build, parent setting, off by default).<br/>
 * <ul>
 *     <li>Caches what is watched (no pre-download): the single progressive stream (itag 18, video + audio) when YouTube
 *     still sends it, otherwise one DASH video track + one audio track (see {@link KidsDashCache}).</li>
 *     <li>Cache key = videoId + itag (the googlevideo URLs expire); a DASH video is "fully cached" when both
 *     tracks are complete.</li>
 *     <li>Stored in filesDir/kids_video_cache (upstream deletes the cache dir on exit).</li>
 *     <li>Eviction keeps the most watched videos; never the one playing; never lets the free space drop below 1 GB.</li>
 *     <li>Fully cached videos start immediately (no player request) and are the offline Home.</li>
 * </ul>
 */
public final class KidsVideoCache {
    public static final String OFFLINE_URL = "https://kids.cache.invalid/videoplayback?itag=";
    private static final long MIN_FREE_SPACE = 1024L * 1024 * 1024; // keep 1 GB free on the device
    private static SimpleCache sCache;
    private static Context sContext;
    @Nullable
    private static volatile String sCurrentVideoId;
    @Nullable
    private static volatile String sCurrentItag;
    @Nullable
    private static volatile String sCurrentAudioItag;
    @Nullable
    private static volatile String sCurrentFormats;
    @Nullable
    private static volatile String sLocalManifestVideoId;
    @Nullable
    private static String sStatsVideoId;
    @Nullable
    private static volatile String sLastMissReason;
    @Nullable
    private static volatile String sCacheStartVideoId; // the current video started from the cache
    private static final java.util.Set<String> sNoCacheStart = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    /**
     * @return the video that started from the cache (and forgets it), or null
     */
    @Nullable
    public static String takeCacheStart() {
        String videoId = sCacheStartVideoId;
        sCacheStartVideoId = null;
        return videoId;
    }

    /**
     * A cached start showed no picture: the next start of this video goes to the network (this app session)
     */
    public static void skipCacheStart(String videoId) {
        sNoCacheStart.add(videoId);
    }

    private KidsVideoCache() {
    }

    public static boolean isEnabled(@Nullable Context context) {
        if (context == null) {
            return false;
        }
        KidsData data = KidsData.instance(context);
        return data.isKidsBuild() && data.isVideoCacheEnabled();
    }

    /**
     * With the cache on, the player data is first requested from a client with direct per-format URLs
     * (cacheable DASH instead of SABR); the normal client chain is the fallback. Call at start and on toggle.
     */
    public static void applyClientOption(Context context) {
        KidsData data = KidsData.instance(context);
        // the video cache needs direct URLs; "Arranque rÃ¡pido" uses them for speed (no JS challenge, prefetch)
        boolean enabled = isEnabled(context) || (data.isKidsBuild() && data.isFastStartEnabled());
        UrlFormatsOption.setEnabled(enabled);
        // The client that gave direct URLs is remembered for ~24 h (tried first after a restart)
        com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs prefs = com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs.instance(context);
        String winner = prefs.getString("kids_url_client", null);
        long winnerTime = prefs.getLong("kids_url_client_time", 0);
        UrlFormatsOption.setSavedWinner(winner != null && System.currentTimeMillis() - winnerTime < 24 * 60 * 60 * 1000L ? winner : null);
        UrlFormatsOption.setOnWinner(enabled ? name -> {
            prefs.putString("kids_url_client", name);
            prefs.putLong("kids_url_client_time", System.currentTimeMillis());
            KidsPerf.log("player data: %s remembered as the direct-URL client", name);
            return kotlin.Unit.INSTANCE;
        } : null);
        // Timing breakdown of the player data request (client requests, PoToken, player JS, n/sig, formats)
        com.liskovsoft.youtubeapi.service.PlayerDataTrace.setListener(data.isKidsBuild() ? message -> {
            KidsPerf.log("player data: %s", message);
            return kotlin.Unit.INSTANCE;
        } : null);
        UrlFormatsOption.setListener(enabled ? (client, hasUrls, ms) -> {
            KidsPerf.log("player data from %s: %s (%d ms)", client,
                    hasUrls ? "direct URLs" : "no URLs, normal clients", ms);
            return kotlin.Unit.INSTANCE;
        } : null);
    }

    public static void setCurrentVideo(@Nullable String videoId) {
        sCurrentVideoId = videoId;
    }

    @Nullable
    public static String getCurrentVideo() {
        return sCurrentVideoId;
    }

    /**
     * Set by the media source factory when the progressive stream is opened
     */
    public static void setCurrentItag(@Nullable String itag) {
        sCurrentItag = itag;
    }

    /**
     * Before opening a stream that came from the network (player request)
     */
    public static void onNetworkPlayback(Context context, String videoId, @Nullable MediaItemFormatInfo formatInfo) {
        setCurrentVideo(videoId);
        sCurrentItag = null;
        sCurrentAudioItag = null;
        sCurrentFormats = null;
        sLocalManifestVideoId = null;
        if (isEnabled(context)) {
            KidsPerf.setVideoSource("network");
            KidsPerf.log("video cache: MISS %s (network: %s)", videoId, sLastMissReason != null ? sLastMissReason : "?");
            KidsDashCache.logOffered(videoId, formatInfo);
        }
        backfillChannel(context, videoId, formatInfo);
    }

    /**
     * The player data knows the channel: save it in the stats (older entries have none), so the next start from
     * the cache can pass the filter without the network
     */
    private static void backfillChannel(Context context, String videoId, @Nullable MediaItemFormatInfo formatInfo) {
        if (formatInfo == null || formatInfo.getChannelId() == null || formatInfo.getChannelId().isEmpty()) {
            return;
        }
        KidsVideoStats.Stat stat = KidsVideoStats.peek(context, videoId);
        if (stat != null && stat.channelId == null) {
            stat.channelId = formatInfo.getChannelId();
            if (stat.author == null) {
                stat.author = formatInfo.getAuthor();
            }
            KidsVideoStats.save(context);
            KidsPerf.log("video cache: channel %s saved for %s", stat.channelId, videoId);
        }
    }

    /**
     * DASH path: picks the cached video + audio pair of the current video and attaches the cache.
     * @return the pair, or null to play without the cache (logged)
     */
    @Nullable
    public static KidsDashCache.Pair prepareDash(Context context, MediaItemFormatInfo formatInfo) {
        String videoId = sCurrentVideoId;
        if (!isEnabled(context) || videoId == null) {
            return null;
        }
        KidsDashCache.Pair pair = KidsDashCache.pick(videoId, formatInfo);
        if (pair == null) {
            return null;
        }
        KidsDashCache.setContentLengths(getCache(context), pair);
        sCurrentItag = pair.video.getITag();
        sCurrentAudioItag = pair.audio.getITag();
        sCurrentFormats = KidsDashCache.toJson(pair, formatInfo.getLengthSeconds());
        KidsPerf.log("video cache: DASH cache attached %s (video itag %s %dp %s B, audio itag %s %s B)", videoId,
                pair.video.getITag(), pair.video.getHeight(), pair.video.getClen(), pair.audio.getITag(), pair.audio.getClen());
        return pair;
    }

    /**
     * Not cacheable answer (SABR / live / no pair): logged once per video
     */
    public static void logNotCached(Context context, String path) {
        if (isEnabled(context)) {
            KidsPerf.log("video cache: %s plays via %s (not cached)", sCurrentVideoId, path);
        }
    }

    /**
     * The local manifest of a fully cached DASH video is being opened (the chunks must come from the cache)
     * @return its videoId, once
     */
    @Nullable
    public static String takeLocalManifestVideoId() {
        String videoId = sLocalManifestVideoId;
        sLocalManifestVideoId = null;
        return videoId;
    }

    /**
     * Fully cached video: open it from the cache immediately, without the player request
     * @return true if the playback started from the cache
     */
    public static boolean tryPlayFromCache(Context context, @Nullable PlaybackView player, @Nullable Video video) {
        sLastMissReason = null;
        if (player == null || video == null || video.videoId == null || !isEnabled(context)) {
            return false;
        }

        if (sNoCacheStart.contains(video.videoId)) {
            sLastMissReason = "cached start showed no picture before";
            return false;
        }

        KidsVideoStats.Stat stat = KidsVideoStats.peek(context, video.videoId);
        String reason = KidsVideoStats.cacheMissReason(stat, (videoId, itag) -> checkFullyCached(context, videoId, itag));
        if (reason != null) {
            sLastMissReason = reason;
            return false;
        }

        // The same gate as for network videos. Links, autoplay and the test hook don't carry the channel:
        // the channel saved when this video was allowed and cached is used then.
        if (!KidsContentFilter.allowPlayback(video, null)) {
            if (stat.channelId == null) { // cached by an older version: find the channel in the saved Home rows / Favoritos
                String known = com.liskovsoft.smartyoutubetv2.common.kids.KidsManager.findKnownChannel(context, video.videoId);
                if (known != null) {
                    stat.channelId = known;
                    KidsVideoStats.save(context);
                    KidsPerf.log("video cache: channel %s found for %s (saved lists)", known, video.videoId);
                }
            }
            Video saved = new Video();
            saved.videoId = video.videoId;
            saved.channelId = stat.channelId;
            saved.author = stat.author;
            saved.title = stat.title;
            if (stat.channelId == null || !KidsContentFilter.allowPlayback(saved, null)) {
                sLastMissReason = "blocked by the filter (channel " + stat.channelId + ")";
                return false;
            }
            video.channelId = stat.channelId;
            if (video.author == null) {
                video.author = stat.author;
            }
        }

        setCurrentVideo(video.videoId);
        sCurrentItag = stat.itag;
        sCurrentAudioItag = stat.audioItag;
        sCurrentFormats = stat.formats;

        if (stat.audioItag != null) { // DASH pair: local manifest, every byte from the cache
            InputStream mpd = KidsDashCache.buildLocalMpd(stat.formats, stat.durationMs);
            if (mpd == null) {
                return false;
            }
            sLocalManifestVideoId = video.videoId;
            KidsPerf.setVideoSource("cache");
            KidsPerf.log("video cache: HIT %s (DASH itags %s+%s, start from cache, %d KB)", video.videoId, stat.itag,
                    stat.audioItag, stat.bytes / 1024);
            player.openDash(mpd);
            player.showProgressBar(false);
            player.showBackground(null); // show the video surface (opening hid it), like the network path does
            sCacheStartVideoId = video.videoId;
            return true;
        }

        KidsPerf.setVideoSource("cache");
        KidsPerf.log("video cache: HIT %s (start from cache, %d KB)", video.videoId, stat.bytes / 1024);
        player.openUrlList(java.util.Collections.singletonList(OFFLINE_URL + stat.itag));
        player.showProgressBar(false);
        // Opening a media source hides the video surface (to mask the previous video's last frame); the network path
        // shows it again after the player data. Without this the cached video played with sound and a black picture.
        player.showBackground(null);
        sCacheStartVideoId = video.videoId;
        return true;
    }

    /**
     * First frame of a video (stats, once per video)
     */
    public static void onPlayStarted(Context context, @Nullable Video video) {
        if (video == null || video.videoId == null || video.videoId.equals(sStatsVideoId)) {
            return;
        }
        sStatsVideoId = video.videoId;
        onPlay(context, video, video.videoId.equals(sCurrentVideoId) ? sCurrentItag : null);
    }

    public static String key(String videoId, String itag) {
        return videoId + "_" + itag;
    }

    @Nullable
    public static String itagOf(String url) {
        try {
            return Uri.parse(url).getQueryParameter("itag");
        } catch (Exception e) {
            return null;
        }
    }

    public static synchronized Cache getCache(Context context) {
        if (sCache == null) {
            sContext = context.getApplicationContext();
            sCache = new SimpleCache(new File(sContext.getFilesDir(), "kids_video_cache"), new MostWatchedEvictor());
        }
        return sCache;
    }

    /**
     * Data source for the progressive stream: reads the cache first, writes what is downloaded
     */
    public static DataSource.Factory wrap(Context context, DataSource.Factory upstream) {
        return new CacheDataSourceFactory(getCache(context), upstream, CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR);
    }

    /**
     * Start of the app: how many videos the stats say are complete, and how many the cache really has
     */
    public static void logState(Context context) {
        if (!isEnabled(context)) {
            return;
        }
        int flagged = 0;
        int verified = 0;
        for (KidsVideoStats.Stat stat : KidsVideoStats.getFullyCached(context)) {
            flagged++;
            if (KidsVideoStats.cacheMissReason(stat, (videoId, itag) -> checkFullyCached(context, videoId, itag)) == null) {
                verified++;
            }
        }
        KidsPerf.log("video cache: %d fully cached videos (%d verified in the cache, %d MB used)", flagged, verified,
                getUsedBytes(context) / (1024 * 1024));
    }

    /**
     * Bytes of a file already in the cache
     */
    public static long cachedBytes(Context context, String videoId, String itag) {
        long sum = 0;
        for (CacheSpan span : getCache(context).getCachedSpans(key(videoId, itag))) {
            if (span.isCached) {
                sum += span.length;
            }
        }
        return sum;
    }

    /**
     * File length (from the cache metadata), 0 = unknown
     */
    public static long contentLength(Context context, String videoId, String itag) {
        return Math.max(0, ContentMetadata.getContentLength(getCache(context).getContentMetadata(key(videoId, itag))));
    }

    /**
     * Bytes of other videos the eviction may remove for a video with this score (only videos watched less)
     */
    public static long evictableBytesBelow(Context context, double score, String exceptVideoId) {
        Cache cache = getCache(context);
        long sum = 0;
        for (String key : cache.getKeys()) {
            String videoId = key.contains("_") ? key.substring(0, key.lastIndexOf('_')) : key;
            if (videoId.equals(exceptVideoId) || videoId.equals(sCurrentVideoId)) {
                continue;
            }
            if (KidsVideoStats.keepScore(context, KidsVideoStats.peek(context, videoId)) < score) {
                for (CacheSpan span : cache.getCachedSpans(key)) {
                    sum += span.length;
                }
            }
        }
        return sum;
    }

    public static boolean isFullyCached(Context context, String videoId) {
        if (!isEnabled(context)) {
            return false;
        }
        KidsVideoStats.Stat stat = KidsVideoStats.peek(context, videoId);
        return stat != null && stat.fullyCached && stat.itag != null && checkStat(context, stat) > 0;
    }

    /**
     * @return total bytes when the video (progressive, or both DASH tracks) is complete in the cache, otherwise 0
     */
    private static long checkStat(Context context, KidsVideoStats.Stat stat) {
        long video = checkFullyCached(context, stat.videoId, stat.itag);
        if (stat.audioItag == null || video == 0) {
            return video;
        }
        long audio = checkFullyCached(context, stat.videoId, stat.audioItag);
        return audio > 0 ? video + audio : 0;
    }

    /**
     * @return content length when all bytes are in the cache, otherwise 0
     */
    public static long checkFullyCached(Context context, String videoId, String itag) {
        Cache cache = getCache(context);
        String key = key(videoId, itag);
        long length = ContentMetadata.getContentLength(cache.getContentMetadata(key));
        return length > 0 && cache.isCached(key, 0, length) ? length : 0;
    }

    /**
     * Called when a video starts playing (stats + metadata for offline replay)
     */
    public static void onPlay(Context context, Video video, @Nullable String itag) {
        if (!isEnabled(context) || video == null || video.videoId == null) {
            return;
        }
        KidsVideoStats.Stat stat = KidsVideoStats.get(context, video.videoId);
        stat.lastPlayedMs = System.currentTimeMillis(); // 'plays' counts only after 30 s (countPlay)
        if (itag != null) {
            stat.itag = itag;
            stat.audioItag = sCurrentAudioItag; // null for the progressive stream
            stat.formats = sCurrentAudioItag != null ? sCurrentFormats : null;
        }
        stat.title = video.getTitle();
        stat.author = video.getAuthor();
        if (video.channelId != null) { // never erase a known channel
            stat.channelId = video.channelId;
        }
        stat.thumbUrl = video.cardImageUrl;
        stat.durationMs = video.getDurationMs();
        KidsVideoStats.save(context);
    }

    /**
     * The video was really watched (30 s or more): one more play for the "most watched" eviction order
     */
    public static void countPlay(Context context, @Nullable String videoId) {
        // Counted with or without the video cache: the Home rows put the most watched videos first
        if (videoId == null || !KidsData.instance(context).isKidsBuild()) {
            return;
        }
        KidsVideoStats.Stat stat = KidsVideoStats.get(context, videoId);
        stat.plays++;
        KidsVideoStats.save(context);
    }

    /**
     * Called when a video ends or stops: completion + 'fully cached' flag
     */
    public static void onStop(Context context, @Nullable String videoId, boolean completed) {
        if (videoId == null || !KidsData.instance(context).isKidsBuild()) {
            return;
        }
        KidsVideoStats.Stat stat = completed ? KidsVideoStats.get(context, videoId) : KidsVideoStats.peek(context, videoId);
        if (stat == null) {
            return;
        }
        if (completed) {
            stat.completed++; // also without the cache (Home row order)
        }
        if (isEnabled(context) && stat.itag != null) {
            long length = checkStat(context, stat);
            boolean wasCached = stat.fullyCached;
            stat.fullyCached = length > 0;
            stat.bytes = length > 0 ? length : stat.bytes;
            if (stat.fullyCached && !wasCached) {
                KidsPerf.log("video cache: %s fully cached (%d KB)", videoId, length / 1024);
            }
        }
        KidsVideoStats.save(context);
    }

    public static long getUsedBytes(Context context) {
        return getCache(context).getCacheSpace();
    }

    public static int getFullyCachedCount(Context context) {
        return KidsVideoStats.getFullyCached(context).size();
    }

    /**
     * 'Limpar vídeos guardados'
     */
    public static void clear(Context context) {
        Cache cache = getCache(context);
        for (String key : new ArrayList<>(cache.getKeys())) {
            removeKey(cache, key);
        }
        KidsVideoStats.clearCacheFlags(context);
    }

    public static boolean isOnline(Context context) {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo info = cm != null ? cm.getActiveNetworkInfo() : null;
        return info != null && info.isConnected();
    }

    private static void removeKey(Cache cache, String key) {
        NavigableSet<CacheSpan> spans = cache.getCachedSpans(key);
        for (CacheSpan span : new ArrayList<>(spans)) {
            try {
                cache.removeSpan(span);
            } catch (Exception e) {
                // ignore
            }
        }
    }

    /**
     * Keeps the favourites and the most watched videos: evicts first the videos watched only once / least plays, then the oldest.
     * Never evicts the playing video. The limit shrinks when the device's free space would drop below 1 GB.
     */
    private static final class MostWatchedEvictor implements CacheEvictor {
        @Override
        public boolean requiresCacheSpanTouches() {
            return false;
        }

        @Override
        public void onCacheInitialized() {
        }

        @Override
        public void onStartFile(Cache cache, String key, long position, long length) {
            long needed = length != C_LENGTH_UNSET ? length : 2 * 1024 * 1024;
            long limit = effectiveLimit(cache);

            while (cache.getCacheSpace() + needed > limit) {
                String victim = pickVictim(cache, key);
                if (victim == null) {
                    break;
                }
                KidsPerf.log("video cache: evict %s (limit %d MB)", victim, limit / (1024 * 1024));
                String victimId = victim.contains("_") ? victim.substring(0, victim.lastIndexOf('_')) : victim;
                if (com.liskovsoft.smartyoutubetv2.common.kids.KidsFavorites.isFavorite(sContext, victimId)) {
                    KidsPerf.log("video cache: evicting favourite %s (the cache is too small for all favourites; "
                            + "the most recently favourited are kept)", victimId);
                }
                removeKey(cache, victim);
                String videoId = victim.contains("_") ? victim.substring(0, victim.lastIndexOf('_')) : victim;
                KidsVideoStats.Stat stat = KidsVideoStats.peek(sContext, videoId);
                if (stat != null) {
                    stat.fullyCached = false;
                    stat.bytes = 0;
                    KidsVideoStats.save(sContext);
                }
            }
        }

        @Override
        public void onSpanAdded(Cache cache, CacheSpan span) {
        }

        @Override
        public void onSpanRemoved(Cache cache, CacheSpan span) {
        }

        @Override
        public void onSpanTouched(Cache cache, CacheSpan oldSpan, CacheSpan newSpan) {
        }

        private long effectiveLimit(Cache cache) {
            long limit = KidsData.instance(sContext).getVideoCacheSizeMb() * 1024L * 1024;
            long free = sContext.getFilesDir().getUsableSpace();
            long allowed = cache.getCacheSpace() + Math.max(0, free - MIN_FREE_SPACE);
            if (allowed < limit) {
                KidsPerf.log("video cache: limit reduced to %d MB (device free space %d MB)",
                        allowed / (1024 * 1024), free / (1024 * 1024));
                return allowed;
            }
            return limit;
        }

        @Nullable
        private String pickVictim(Cache cache, String writingKey) {
            String current = sCurrentVideoId;
            String victim = null;
            double victimScore = Double.MAX_VALUE;
            Set<String> keys = cache.getKeys();

            for (String key : keys) {
                if (key.equals(writingKey) || (current != null && key.startsWith(current + "_"))) {
                    continue;
                }
                String videoId = key.contains("_") ? key.substring(0, key.lastIndexOf('_')) : key;
                KidsVideoStats.Stat stat = KidsVideoStats.peek(sContext, videoId);
                double score = KidsVideoStats.keepScore(sContext, stat); // favourites are kept longest
                if (score < victimScore) {
                    victimScore = score;
                    victim = key;
                }
            }

            return victim;
        }

        private static final long C_LENGTH_UNSET = -1;
    }

    /**
     * Offline Home: fully cached videos, most watched first
     */
    public static List<KidsVideoStats.Stat> getOfflineVideos(Context context) {
        List<KidsVideoStats.Stat> result = new ArrayList<>();
        for (KidsVideoStats.Stat stat : KidsVideoStats.getFullyCached(context)) {
            if (isFullyCached(context, stat.videoId)) {
                result.add(stat);
            }
        }
        return result;
    }
}
