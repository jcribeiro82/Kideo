package com.liskovsoft.smartyoutubetv2.common.kids.cache;

import android.content.Context;
import android.os.SystemClock;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf;
import com.liskovsoft.youtubeapi.service.UrlFormatsOption;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * SmartTubeKids: fetches the player data of the 2-3 most likely next videos in the background, so a tap starts the
 * video without waiting for the player request:
 * <ul>
 *     <li>when the Home rows appear: the first video of 'Destaques' and of 'Favoritos';</li>
 *     <li>when a video starts playing: the next one in its row.</li>
 * </ul>
 * One at a time, a few seconds after the trigger (so it doesn't compete with what's on screen), only with the fast
 * client on (direct URLs). The results are kept ~20 min by MediaServiceCore (UrlFormatsOption).
 */
public final class KidsPrefetch {
    private static final int MAX_QUEUE = 3;
    private static final long DELAY_MS = 2_500;
    private static final ExecutorService sExecutor = Executors.newSingleThreadExecutor();
    private static final Deque<String> sQueue = new ArrayDeque<>();
    private static boolean sRunning;
    private static Context sContext;

    private KidsPrefetch() {
    }

    public static boolean isEnabled(@Nullable Context context) {
        if (context != null) {
            sContext = context.getApplicationContext();
        }
        return context != null && KidsData.instance(context).isKidsBuild() && UrlFormatsOption.isEnabled();
    }

    /**
     * Home rows on screen: first video of the first rows ('Destaques', 'Favoritos', ...)
     */
    public static void onHomeRows(Context context, List<MediaGroup> rows) {
        if (!isEnabled(context) || rows == null) {
            return;
        }
        int added = 0;
        for (MediaGroup row : rows) {
            List<MediaItem> items = row != null ? row.getMediaItems() : null;
            if (items != null && !items.isEmpty() && items.get(0).getVideoId() != null && !items.get(0).isLive()) {
                add(items.get(0).getVideoId());
                if (++added >= 2) {
                    break;
                }
            }
        }
    }

    /**
     * A video started playing: the next one in its row is the most likely next video
     */
    public static void onPlaying(Context context, @Nullable Video video) {
        if (!isEnabled(context) || video == null) {
            return;
        }
        VideoGroup group = video.getGroup();
        List<Video> videos = group != null ? group.getVideos() : null;
        if (videos == null) {
            return;
        }
        int index = videos.indexOf(video);
        if (index >= 0 && index + 1 < videos.size()) {
            Video next = videos.get(index + 1);
            if (next.videoId != null && !next.isLive) {
                add(next.videoId);
            }
        }
    }

    private static synchronized void add(String videoId) {
        if (sQueue.contains(videoId) || (sContext != null && KidsVideoStats.getErrors(sContext, videoId) > 0)) {
            return; // queued already, or a video that failed recently
        }
        sQueue.addLast(videoId);
        while (sQueue.size() > MAX_QUEUE) {
            sQueue.removeFirst();
        }
        if (!sRunning) {
            sRunning = true;
            sExecutor.execute(KidsPrefetch::drain);
        }
    }

    private static void drain() {
        SystemClock.sleep(DELAY_MS);
        while (true) {
            String videoId;
            synchronized (KidsPrefetch.class) {
                videoId = sQueue.pollFirst();
                if (videoId == null) {
                    sRunning = false;
                    return;
                }
            }
            long start = SystemClock.elapsedRealtime();
            try {
                UrlFormatsOption.prefetch(videoId);
            } catch (Exception e) {
                KidsPerf.log("prefetch %s failed: %s", videoId, e.getMessage());
            }
            KidsPerf.log("prefetch %s: %d ms", videoId, SystemClock.elapsedRealtime() - start);
            SystemClock.sleep(500);
        }
    }
}
