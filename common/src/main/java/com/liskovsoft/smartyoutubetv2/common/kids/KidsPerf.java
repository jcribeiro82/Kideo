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
    private static boolean sFirstRowLogged;
    private static String sVideoId;
    private static long sVideoStartMs = -1;

    private KidsPerf() {
    }

    public static void onAppStart() {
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
            log("video %s: tap -> playing %d ms", videoId, SystemClock.elapsedRealtime() - sVideoStartMs);
            sVideoStartMs = -1;
        }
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

    public static void log(String format, Object... args) {
        android.util.Log.i(TAG, String.format(format, args));
    }
}
