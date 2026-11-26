package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.kids.quiz.KidsQuiz;

import java.util.Calendar;

/**
 * SmartTubeKids screen time: daily limit (only real playback time counts), bedtime window and movement breaks.<br/>
 * All checks happen before a video starts ({@link #intercept}) and every 15 s while a video plays.
 */
public final class KidsScreenTime {
    private static final long TICK_MS = 15_000;
    private static final long WARNING_MS = 5 * 60 * 1_000;
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static Context sContext;
    private static boolean sPlaying;
    private static long sPlayingSinceMs;
    @Nullable
    private static Runnable sPendingAfterBreak;
    private static final Runnable sTick = KidsScreenTime::tick;
    private static final KidsPlayCounters sCounters = new KidsPlayCounters();
    @Nullable
    private static String sVideoId;

    private KidsScreenTime() {
    }

    /**
     * Gate before a video starts: screen time, then breaks, then the learning challenge.
     * @return true if the video must not start now (a screen is shown)
     */
    public static boolean intercept(@Nullable Context context, boolean autoplay, Runnable onPass) {
        if (context == null) {
            return false;
        }

        KidsData data = KidsData.instance(context);

        if (!data.isKidsBuild() || !data.isFilterActive()) {
            return false;
        }

        if (isTimeOver(data)) {
            showScreen(context, KidsTimeActivity.MODE_LIMIT);
            return true;
        }

        if (isBreakDue(data)) {
            sPendingAfterBreak = onPass;
            showScreen(context, KidsTimeActivity.MODE_BREAK);
            return true;
        }

        if (KidsQuiz.intercept(context, autoplay, onPass)) {
            return true;
        }

        return false; // the video counts only after 30 s of real playback (onVideoCounted)
    }

    public static void onPlay(Context context, @Nullable String videoId) {
        if (!KidsData.instance(context).isKidsBuild()) {
            return;
        }
        com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsBackgroundComplete.cancel(); // a video plays: no downloads
        if (sPlaying && videoId != null && !videoId.equals(sVideoId)) {
            flush(); // the previous video's time goes to the previous video
        }
        sVideoId = videoId;
        if (sPlaying) {
            return;
        }

        sContext = context.getApplicationContext();
        sPlaying = true;
        sPlayingSinceMs = SystemClock.elapsedRealtime();
        sHandler.removeCallbacks(sTick);
        sHandler.postDelayed(sTick, TICK_MS);
    }

    public static boolean isPlaying() {
        return sPlaying;
    }

    public static void onStop() {
        if (!sPlaying) {
            return;
        }

        flush();
        sPlaying = false;
        sHandler.removeCallbacks(sTick);
    }

    /**
     * Minutes left today, -1 = no limit
     */
    public static long getRemainingMs(KidsData data) {
        if (data.getDailyLimitMin() <= 0 || data.isUnlimitedToday()) {
            return -1;
        }

        return Math.max(0, data.getDailyLimitMin() * 60_000L + data.getExtraMsToday() - data.getWatchedMsToday());
    }

    public static boolean isBedtime(KidsData data) {
        if (!data.isBedtimeEnabled() || data.isUnlimitedToday()) {
            return false;
        }

        Calendar now = Calendar.getInstance();
        int minutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int start = data.getBedtimeStart();
        int end = data.getBedtimeEnd();

        return start <= end ? minutes >= start && minutes < end : minutes >= start || minutes < end;
    }

    /**
     * Bedtime routine: the 30 minutes before bedtime (calm rows only, dimmer Home)
     */
    public static boolean isCalmTime(KidsData data) {
        if (!data.isKidsBuild() || !data.isBedtimeEnabled() || data.isUnlimitedToday() || isBedtime(data)) {
            return false;
        }
        Calendar now = Calendar.getInstance();
        int minutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int until = (data.getBedtimeStart() - minutes + 24 * 60) % (24 * 60);
        return until > 0 && until <= 30;
    }

    static boolean isTimeOver(KidsData data) {
        return getRemainingMs(data) == 0 || isBedtime(data);
    }

    private static boolean isBreakDue(KidsData data) {
        return KidsPlayCounters.isBreakDue(data.getBreakEveryVideos(), data.getBreakEveryMinutes(),
                data.getVideosSinceBreak(), data.getMsSinceBreak());
    }

    /**
     * A video reached 30 s of real playback: now it counts (videos today, break/challenge counters, stats)
     */
    private static void onVideoCounted(Context context, String videoId) {
        KidsData data = KidsData.instance(context);
        data.incVideosSinceBreak();
        KidsQuiz.onVideoCounted();
        com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsVideoCache.countPlay(context, videoId);
        com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsFun.onVideoCounted(context, videoId);
        KidsPerf.log("video %s counted (30 s watched)", videoId);
    }

    /**
     * Called by the break screen when it ends (or a parent skips it)
     */
    static void onBreakFinished(Context context) {
        KidsData.instance(context).resetBreakCounters();
        Runnable pending = sPendingAfterBreak;
        sPendingAfterBreak = null;
        if (pending != null) {
            pending.run(); // starts the video (the gate runs again: no break now)
        }
    }

    private static void tick() {
        if (!sPlaying || sContext == null) {
            return;
        }

        flush();

        KidsData data = KidsData.instance(sContext);
        long remaining = getRemainingMs(data);

        if (isTimeOver(data)) {
            pausePlayer();
            showScreen(sContext, KidsTimeActivity.MODE_LIMIT);
            onStop();
            return;
        }

        if (remaining > 0 && remaining <= WARNING_MS && !data.isWarnedToday()) {
            data.setWarnedToday();
            MessageHelpers.showLongMessage(sContext, KidsManager.withName(sContext, sContext.getString(R.string.kids_time_warning)));
        }

        sHandler.postDelayed(sTick, TICK_MS);
    }

    private static void flush() {
        long now = SystemClock.elapsedRealtime();
        long delta = now - sPlayingSinceMs;
        sPlayingSinceMs = now;
        if (sContext != null && sPlaying) {
            KidsData.instance(sContext).addWatchedMs(delta);
            if (sCounters.addPlayback(sVideoId, delta)) {
                onVideoCounted(sContext, sVideoId);
            }
        }
    }

    private static void pausePlayer() {
        if (sContext == null) {
            return;
        }

        PlaybackView view = PlaybackPresenter.instance(sContext).getView();
        if (view != null) {
            view.setPlayWhenReady(false);
        }
    }

    private static void showScreen(Context context, int mode) {
        Intent intent = new Intent(context, KidsTimeActivity.class);
        intent.putExtra(KidsTimeActivity.EXTRA_MODE, mode);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            context.startActivity(intent);
        } catch (Exception e) {
            // not declared (non kids build)
        }
    }
}
