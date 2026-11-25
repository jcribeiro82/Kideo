package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;
import android.net.ConnectivityManager;
import android.os.SystemClock;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.FutureTarget;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.utils.ClickbaitRemover;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * SmartTubeKids: downloads the thumbnails of every kids Home video into Glide's disk cache in the background,
 * so scrolling never waits for images.<br/>
 * Same URL as the cards (ClickbaitRemover + thumbnail quality) and the source data cache (DATA), so the cards hit it.
 * Low priority, 2 at a time, paused while a video plays, only on unmetered networks (Wi-Fi), max 300 per run.
 */
final class KidsThumbnailPrefetcher {
    private static final int MAX_PER_RUN = 300;
    private static final int THREADS = 2;
    private static final AtomicBoolean sRunning = new AtomicBoolean();

    private KidsThumbnailPrefetcher() {
    }

    static void prefetch(Context context, List<MediaGroup> rows) {
        Context appContext = context.getApplicationContext();

        if (!isUnmetered(appContext) || !sRunning.compareAndSet(false, true)) {
            return;
        }

        int quality = MainUIData.instance(appContext).getThumbQuality();
        Set<String> urls = new LinkedHashSet<>();

        for (MediaGroup row : rows) {
            if (row == null || row.getMediaItems() == null) {
                continue;
            }
            for (MediaItem item : row.getMediaItems()) {
                if (urls.size() >= MAX_PER_RUN) {
                    break;
                }
                String url = ClickbaitRemover.updateThumbnail(Video.from(item), quality);
                if (url != null) {
                    urls.add(url);
                }
            }
        }

        List<String> queue = new ArrayList<>(urls);
        ExecutorService executor = Executors.newFixedThreadPool(THREADS, runnable -> {
            Thread thread = new Thread(runnable, "KidsThumbPrefetch");
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
        AtomicInteger done = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        long startMs = SystemClock.elapsedRealtime();

        for (String url : queue) {
            executor.execute(() -> {
                try {
                    while (KidsScreenTime.isPlaying()) { // don't compete with the video
                        Thread.sleep(2_000);
                    }
                    if (!isUnmetered(appContext)) {
                        return;
                    }
                    FutureTarget<File> target = Glide.with(appContext).downloadOnly().load(url).submit();
                    target.get(20, TimeUnit.SECONDS);
                    done.incrementAndGet();
                } catch (Exception e) {
                    failed.incrementAndGet();
                }
            });
        }

        executor.shutdown();
        new Thread(() -> {
            try {
                executor.awaitTermination(30, TimeUnit.MINUTES);
            } catch (InterruptedException e) {
                // ignore
            }
            KidsPerf.log("thumbnail prefetch: %d of %d cached, %d failed, %d ms",
                    done.get(), queue.size(), failed.get(), SystemClock.elapsedRealtime() - startMs);
            sRunning.set(false);
        }, "KidsThumbPrefetchLog").start();
    }

    private static boolean isUnmetered(Context context) {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        return cm != null && cm.getActiveNetworkInfo() != null && cm.getActiveNetworkInfo().isConnected() && !cm.isActiveNetworkMetered();
    }
}
