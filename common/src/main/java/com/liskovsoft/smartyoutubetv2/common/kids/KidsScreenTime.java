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

        data.incVideosSinceBreak();
        return false;
    }

    public static void onPlay(Context context) {
        if (sPlaying || !KidsData.instance(context).isKidsBuild()) {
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
        int videos = data.getBreakEveryVideos();
        int minutes = data.getBreakEveryMinutes();

        return (videos > 0 && data.getVideosSinceBreak() >= videos) ||
                (minutes > 0 && data.getMsSinceBreak() >= minutes * 60_000L);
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
        if (sContext != null) {
            KidsData.instance(sContext).addWatchedMs(now - sPlayingSinceMs);
        }
        sPlayingSinceMs = now;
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
