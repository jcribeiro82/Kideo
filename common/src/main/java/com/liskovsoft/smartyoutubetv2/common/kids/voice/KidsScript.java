package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroView;

import java.util.ArrayList;
import java.util.List;

/**
 * SmartTubeKids: a little "script" of hero steps driven by the voice. A spoken step runs its action when the clip
 * STARTS and the next step begins only after the clip ENDS (and a minimum time, so a movement can finish).
 * Missing clips fall back to timers (see {@link KidsVoice}). The hero's mouth moves while it speaks.
 */
public final class KidsScript {
    private interface Step {
        void run(Runnable next);
    }

    private final KidsVoice mVoice;
    @Nullable
    private final KidsHeroView mHero;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final List<Step> mSteps = new ArrayList<>();
    private int mIndex;
    private boolean mCancelled;
    @Nullable
    private Runnable mOnFinished;

    public KidsScript(KidsVoice voice, @Nullable KidsHeroView hero) {
        mVoice = voice;
        mHero = hero;
    }

    /**
     * Says a phrase; {@code onStart} runs when the voice starts; the next step waits for the end and at least {@code minMs}
     */
    public KidsScript say(@Nullable String text, @Nullable String key, @Nullable Runnable onStart, long minMs) {
        mSteps.add(next -> {
            long[] startMs = {SystemClock.uptimeMillis()};
            mVoice.say(text, key, new KidsVoice.Listener() {
                @Override
                public void onStart() {
                    startMs[0] = SystemClock.uptimeMillis();
                    if (mHero != null) {
                        mHero.setTalking(true);
                    }
                    if (onStart != null) {
                        onStart.run();
                    }
                }

                @Override
                public void onDone() {
                    if (mHero != null) {
                        mHero.setTalking(false);
                    }
                    long left = minMs - (SystemClock.uptimeMillis() - startMs[0]);
                    mHandler.postDelayed(next, Math.max(0, left));
                }
            });
        });
        return this;
    }

    public KidsScript say(@Nullable String text, @Nullable String key, @Nullable Runnable onStart) {
        return say(text, key, onStart, 0);
    }

    public KidsScript run(Runnable action) {
        mSteps.add(next -> {
            action.run();
            next.run();
        });
        return this;
    }

    public KidsScript pause(long ms) {
        mSteps.add(next -> mHandler.postDelayed(next, ms));
        return this;
    }

    public KidsScript onFinished(@Nullable Runnable onFinished) {
        mOnFinished = onFinished;
        return this;
    }

    public void start() {
        mIndex = 0;
        mCancelled = false;
        runNext();
    }

    /**
     * Stops the script and the voice (e.g. the child answered while the hero was talking)
     */
    public void cancel() {
        mCancelled = true;
        mHandler.removeCallbacksAndMessages(null);
        mVoice.stop();
        if (mHero != null) {
            mHero.setTalking(false);
        }
    }

    public boolean isRunning() {
        return !mCancelled && mIndex <= mSteps.size() && mIndex > 0;
    }

    private void runNext() {
        if (mCancelled) {
            return;
        }
        if (mIndex >= mSteps.size()) {
            mIndex = mSteps.size() + 1;
            if (mOnFinished != null) {
                mOnFinished.run();
            }
            return;
        }
        Step step = mSteps.get(mIndex++);
        step.run(() -> {
            if (!mCancelled) {
                mHandler.post(this::runNext);
            }
        });
    }
}
