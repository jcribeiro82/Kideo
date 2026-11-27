package com.liskovsoft.smartyoutubetv2.common.kids;

import android.os.SystemClock;

import androidx.annotation.Nullable;

import java.io.File;

/**
 * SmartTubeKids performance log: <code>adb logcat -s KidsPerf</code>
 */
public final class KidsPerf {
    private static final String TAG = "KidsPerf";
    private static long sAppStartMs = -1;
    private static File sLogFile;
    private static boolean sFirstRowLogged;
    private static String sVideoId;
    private static long sVideoStartMs = -1;
    private static String sVideoSource = "network";

    private KidsPerf() {
    }

    public static void onAppStart(android.content.Context context) {
        sLogFile = new File(context.getFilesDir(), "kids_perf.log");
        if (sAppStartMs == -1) {
            sAppStartMs = SystemClock.elapsedRealtime();
        }
    }

    public static void onFirstRow(String source) {
        if (sFirstRowLogged || sAppStartMs == -1) {
            return;
        }

        sFirstRowLogged = true;
        log("app start -> first Home row: %d ms (%s)", SystemClock.elapsedRealtime() - sAppStartMs, source);
    }

    public static void onChannelFetched(String channelId, long durationMs, int videos) {
        log("channel %s fetched in %d ms, %d videos", channelId, durationMs, videos);
    }

    public static void onVideoStart(@Nullable String videoId) {
        if (sAppStartMs == -1) { // kids build only (set by KidsManager.init)
            return;
        }

        sVideoId = videoId;
        sVideoStartMs = SystemClock.elapsedRealtime();
    }

    public static void onFormatInfo(@Nullable String videoId) {
        if (sVideoStartMs != -1 && videoId != null && videoId.equals(sVideoId)) {
            log("video %s: tap -> player data %d ms", videoId, SystemClock.elapsedRealtime() - sVideoStartMs);
        }
    }

    public static void onFirstFrame(@Nullable String videoId) {
        if (sVideoStartMs != -1 && videoId != null && videoId.equals(sVideoId)) {
            log("video %s: tap -> playing %d ms (%s)", videoId, SystemClock.elapsedRealtime() - sVideoStartMs, sVideoSource);
            sVideoSource = "network";
            sVideoStartMs = -1;
        }
    }

    /**
     * Where the current video comes from: "cache" or "network" (time to first frame log)
     */
    public static void setVideoSource(String source) {
        sVideoSource = source;
    }

    public static long dirSize(@Nullable File dir) {
        if (dir == null || !dir.exists()) {
            return 0;
        }

        if (dir.isFile()) {
            return dir.length();
        }

        long size = 0;
        File[] files = dir.listFiles();

        if (files != null) {
            for (File file : files) {
                size += dirSize(file);
            }
        }

        return size;
    }

    /**
     * logcat (tag KidsPerf) and filesDir/kids_perf.log (the logcat buffer is small on a 1 GB device):
     * adb shell run-as io.github.jcribeiro82.kideo cat files/kids_perf.log
     */
    public static void log(String format, Object... args) {
        String line = String.format(java.util.Locale.ROOT, format, args);
        android.util.Log.i(TAG, line);
        appendToFile(line);
    }

    private static synchronized void appendToFile(String line) {
        File file = sLogFile;
        if (file == null) {
            return;
        }
        try {
            if (file.length() > 64 * 1024) { // keep it small
                File old = new File(file.getPath() + ".1");
                old.delete();
                file.renameTo(old);
            }
            java.io.FileWriter writer = new java.io.FileWriter(file, true);
            try {
                writer.write(new java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.ROOT).format(new java.util.Date()) + " " + line + '\n');
            } finally {
                writer.close();
            }
        } catch (Exception e) {
            // ignore
        }
    }
}
