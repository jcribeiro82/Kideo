package com.liskovsoft.smartyoutubetv2.common.kids.hero;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * SmartTubeKids articulated hero (full body, jointed limbs) drawn in code by {@link KidsHeroPainter}.<br/>
 * {@link #play} starts an action; the pose is a function of the time since then, so the movement starts exactly
 * when the voice clip starts (see KidsScript). One animator, running only while the view is shown.
 * The whole figure always fits: viewport {@link #VIEW_TOP}..{@link #VIEW_BOTTOM} x ±{@link #VIEW_HALF_W} units
 * (the standing hero is 100 units: ~73% of the view height).<br/>
 * Pictogram mode draws the action's key pose as a stick figure with arrows (no animation).
 */
public final class KidsHeroView extends View {
    public static final float VIEW_TOP = KidsHeroPainter.VIEW_TOP;
    public static final float VIEW_BOTTOM = KidsHeroPainter.VIEW_BOTTOM;
    public static final float VIEW_HALF_W = KidsHeroPainter.VIEW_HALF_W;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final RectF mRect = new RectF();
    private final CanvasPen mPen = new CanvasPen();
    private int mAction = KidsHeroRig.IDLE;
    private int mAfterAction = KidsHeroRig.IDLE;
    private long mStartMs = SystemClock.uptimeMillis();
    private float mTargetX = 30;
    private float mTargetY = -70;
    private boolean mTalking;
    private boolean mPictogram;
    private int mLastClap;
    @Nullable
    private Runnable mOnClap;
    @Nullable
    private ValueAnimator mAnimator;
    private float mScale;
    private float mOriginX;
    private float mOriginY;

    public KidsHeroView(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        mPaint.setStrokeJoin(Paint.Join.ROUND);
    }

    /**
     * Static pictogram of an action (stick figure + arrows)
     */
    public void setPictogram(int action) {
        mPictogram = true;
        mAction = action;
        stopAnimator();
        invalidate();
    }

    public void play(int action) {
        mAction = action;
        mAfterAction = action;
        mStartMs = SystemClock.uptimeMillis();
        mLastClap = 0;
        invalidate();
    }

    /**
     * One jump, then back to idle (e.g. on each number of "um, dois, três")
     */
    public void jumpOnce() {
        play(KidsHeroRig.JUMP_ONCE);
        mAfterAction = KidsHeroRig.IDLE;
    }

    /**
     * Points at the centre of a view (anywhere on the screen)
     */
    public void pointAt(@Nullable View target) {
        if (target == null) {
            return;
        }
        pointAt(target, target.getWidth() / 2f, target.getHeight() / 2f);
    }

    /**
     * Points at a point inside a view (its local coordinates)
     */
    public void pointAt(View target, float x, float y) {
        int[] t = new int[2];
        int[] me = new int[2];
        target.getLocationInWindow(t);
        getLocationInWindow(me);
        updateMapping();
        if (mScale <= 0) {
            return;
        }
        mTargetX = (t[0] + x - me[0] - mOriginX) / mScale;
        mTargetY = (t[1] + y - me[1] - mOriginY) / mScale;
        play(KidsHeroRig.POINT);
    }

    public int getAction() {
        return mAction;
    }

    /**
     * Mouth moves while the voice plays
     */
    public void setTalking(boolean talking) {
        mTalking = talking;
    }

    /**
     * Called each time the hands meet in {@link KidsHeroRig#CLAP}
     */
    public void setOnClapListener(@Nullable Runnable onClap) {
        mOnClap = onClap;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateAnimator();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimator();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateAnimator();
    }

    private void updateAnimator() {
        if (mPictogram || !isShown()) {
            stopAnimator();
            return;
        }
        if (mAnimator == null) {
            mAnimator = ValueAnimator.ofFloat(0, 1);
            mAnimator.setDuration(1_000);
            mAnimator.setRepeatCount(ValueAnimator.INFINITE);
            mAnimator.setInterpolator(new LinearInterpolator());
            mAnimator.addUpdateListener(a -> invalidate());
            mAnimator.start();
        }
    }

    private void stopAnimator() {
        if (mAnimator != null) {
            mAnimator.cancel();
            mAnimator = null;
        }
    }

    private void updateMapping() {
        float w = getWidth();
        float h = getHeight();
        mScale = Math.min(h / (VIEW_BOTTOM - VIEW_TOP), w / (2 * VIEW_HALF_W));
        mOriginX = w / 2;
        mOriginY = (h - (VIEW_BOTTOM - VIEW_TOP) * mScale) / 2 - VIEW_TOP * mScale;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        updateMapping();
        if (mScale <= 0) {
            return;
        }

        int save = canvas.save();
        canvas.translate(mOriginX, mOriginY);
        canvas.scale(mScale, mScale);
        mPen.canvas = canvas;

        if (mPictogram) {
            KidsHeroPainter.paintPictogram(mAction, mPen);
        } else {
            float t = (SystemClock.uptimeMillis() - mStartMs) / 1000f;
            if (mAction == KidsHeroRig.JUMP_ONCE && t > KidsHeroRig.JUMP_ONCE_SEC) {
                mAction = mAfterAction == KidsHeroRig.JUMP_ONCE ? KidsHeroRig.IDLE : mAfterAction;
                mStartMs = SystemClock.uptimeMillis();
                t = 0;
            }
            if (mAction == KidsHeroRig.CLAP && mOnClap != null) {
                int claps = KidsHeroRig.clapCount(t);
                if (claps > mLastClap) {
                    mLastClap = claps;
                    mOnClap.run();
                }
            }
            KidsHeroRig.Pose pose = KidsHeroRig.pose(mAction, t, mTargetX, mTargetY);
            if (mTalking && pose.mouth == KidsHeroRig.MOUTH_SMILE) {
                pose.mouth = ((SystemClock.uptimeMillis() / 140) % 2 == 0) ? KidsHeroRig.MOUTH_OPEN : KidsHeroRig.MOUTH_SMILE;
            }
            KidsHeroPainter.paint(KidsHeroRig.solve(pose), mPen);
        }

        canvas.restoreToCount(save);
    }

    private final class CanvasPen implements KidsHeroPainter.Pen {
        Canvas canvas;

        @Override
        public void line(float x1, float y1, float x2, float y2, float width, int color) {
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(width);
            mPaint.setColor(color);
            canvas.drawLine(x1, y1, x2, y2, mPaint);
        }

        @Override
        public void circle(float cx, float cy, float r, int color) {
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(color);
            canvas.drawCircle(cx, cy, r, mPaint);
        }

        @Override
        public void ring(float cx, float cy, float r, float width, int color) {
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(width);
            mPaint.setColor(color);
            canvas.drawCircle(cx, cy, r, mPaint);
        }

        @Override
        public void oval(float left, float top, float right, float bottom, int color) {
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(color);
            mRect.set(left, top, right, bottom);
            canvas.drawOval(mRect, mPaint);
        }

        @Override
        public void poly(float[] xy, int color) {
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(color);
            mPath.reset();
            mPath.moveTo(xy[0], xy[1]);
            for (int i = 2; i < xy.length; i += 2) {
                mPath.lineTo(xy[i], xy[i + 1]);
            }
            mPath.close();
            canvas.drawPath(mPath, mPaint);
        }

        @Override
        public void arc(float left, float top, float right, float bottom, float startDeg, float sweepDeg, float width, int color) {
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(width);
            mPaint.setColor(color);
            mRect.set(left, top, right, bottom);
            canvas.drawArc(mRect, startDeg, sweepDeg, false, mPaint);
        }
    }
}
