package com.liskovsoft.smartyoutubetv2.common.kids.fun;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import java.util.Random;

/**
 * SmartTubeKids confetti burst (first video of the day): one view, one animator, a few dozen paper bits
 * drawn as rotated rectangles. Removes itself after {@link #DURATION_MS}. Doesn't take touches.
 */
final class KidsConfettiView extends View {
    private static final long DURATION_MS = 2_000;
    private static final int COUNT = 36;
    private static final int[] COLORS = {0xFFE53935, 0xFF1E88E5, 0xFFFDD835, 0xFF43A047, 0xFFFB8C00, 0xFF8E24AA, 0xFFFFFFFF};
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] mX = new float[COUNT];
    private final float[] mVx = new float[COUNT];
    private final float[] mVy = new float[COUNT];
    private final float[] mSpin = new float[COUNT];
    private final int[] mColor = new int[COUNT];
    private float mT;
    private boolean mSeeded;

    KidsConfettiView(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
    }

    void start(ViewGroup parent) {
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(DURATION_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(animation -> {
            mT = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                parent.removeView(KidsConfettiView.this);
            }
        });
        animator.start();
    }

    private void seed() {
        Random random = new Random();
        float w = getWidth();
        float h = getHeight();
        for (int i = 0; i < COUNT; i++) {
            // Two bursts from the bottom corners, up and towards the middle
            boolean left = i % 2 == 0;
            mX[i] = left ? w * 0.05f : w * 0.95f;
            mVx[i] = (left ? 1 : -1) * w * (0.15f + random.nextFloat() * 0.35f);
            mVy[i] = -h * (1.0f + random.nextFloat() * 0.6f);
            mSpin[i] = 360 + random.nextFloat() * 720;
            mColor[i] = COLORS[random.nextInt(COLORS.length)];
        }
        mSeeded = true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getWidth() == 0) {
            return;
        }
        if (!mSeeded) {
            seed();
        }

        float t = mT * DURATION_MS / 1000f; // seconds
        float gravity = getHeight() * 1.4f;
        float size = 7 * getResources().getDisplayMetrics().density;
        int alpha = mT > 0.8f ? (int) (255 * (1 - mT) / 0.2f) : 255;
        mPaint.setStyle(Paint.Style.FILL);

        for (int i = 0; i < COUNT; i++) {
            float x = mX[i] + mVx[i] * t;
            float y = getHeight() + mVy[i] * t + 0.5f * gravity * t * t;
            mPaint.setColor((mColor[i] & 0x00FFFFFF) | (alpha << 24));
            int save = canvas.save();
            canvas.rotate(mSpin[i] * t, x, y);
            canvas.drawRect(x - size, y - size * 0.5f, x + size, y + size * 0.5f, mPaint);
            canvas.restoreToCount(save);
        }
    }
}
