package com.liskovsoft.smartyoutubetv2.common.kids;

import androidx.annotation.Nullable;

/**
 * SmartTubeKids playback counting (plain Java, unit tested). Children switch videos a lot, so everything is
 * time-based by default and a video only counts (videos today, break/challenge counters, stats) once it has really
 * been watched for {@link #COUNT_AFTER_MS}.
 */
public final class KidsPlayCounters {
    public static final long COUNT_AFTER_MS = 30_000;
    @Nullable
    private String mVideoId;
    private long mVideoMs;
    private boolean mCounted;

    /**
     * Adds watched time of the current video
     * @return true exactly once per video, when it reaches 30 s of real playback
     */
    public boolean addPlayback(@Nullable String videoId, long ms) {
        if (videoId == null || ms <= 0) {
            return false;
        }
        if (!videoId.equals(mVideoId)) {
            mVideoId = videoId;
            mVideoMs = 0;
            mCounted = false;
        }
        mVideoMs += ms;
        if (!mCounted && mVideoMs >= COUNT_AFTER_MS) {
            mCounted = true;
            return true;
        }
        return false;
    }

    public long getVideoMs() {
        return mVideoMs;
    }

    /**
     * Movement break: every N minutes of real playback (default 20); every N counted videos only if set (default off)
     */
    public static boolean isBreakDue(int everyVideos, int everyMinutes, int videosSinceBreak, long msSinceBreak) {
        return (everyVideos > 0 && videosSinceBreak >= everyVideos)
                || (everyMinutes > 0 && msSinceBreak >= everyMinutes * 60_000L);
    }

    /**
     * Challenge before the next video: at most once per N minutes of real playback (0 = never by time)
     */
    public static boolean isQuizDueByTime(int everyMinutes, long msSinceQuiz) {
        return everyMinutes > 0 && msSinceQuiz >= everyMinutes * 60_000L;
    }
}
