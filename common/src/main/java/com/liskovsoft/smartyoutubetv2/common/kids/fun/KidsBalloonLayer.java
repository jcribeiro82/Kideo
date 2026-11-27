package com.liskovsoft.smartyoutubetv2.common.kids.fun;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.liskovsoft.smartyoutubetv2.common.R;

import java.util.Random;

/**
 * SmartTubeKids "rebenta os balões" while waiting (Home loading, video buffering).<br/>
 * A full screen, see-through layer: only the balloons take touches, everything else goes to the views below,
 * so it never blocks nor delays anything. At most {@link #MAX_BALLOONS} balloons, one {@link ValueAnimator} each
 * (property changes only, no redraw while floating); everything stops when the layer is hidden or detached.<br/>
 * Over the player ({@link #setConsumeTouches}) every tap inside the layer is taken (no player controls popping up),
 * except the top-left corner where the big back button is.<br/>
 * With {@link #setAvoidLeft} the balloons stay right of the hero loader (bottom-left corner), and a web line is drawn
 * from the top-left corner down to the hero.
 */
public final class KidsBalloonLayer extends FrameLayout {
    private static final int MAX_BALLOONS = 5;
    private static final int[] COLORS = {0xFFE53935, 0xFF1E88E5, 0xFFFDD835, 0xFF43A047, 0xFFFB8C00, 0xFF8E24AA};
    private static int sPopped; // this app session
    private static java.lang.ref.WeakReference<KidsBalloonLayer> sPlayerLayer = new java.lang.ref.WeakReference<>(null);
    private boolean mConsumeTouches;
    private int mAvoidLeft;
    @androidx.annotation.Nullable
    private View mAnchor; // the hero loader hanging from the web line
    @androidx.annotation.Nullable
    private Runnable mOnPop;
    private final android.graphics.Paint mWebPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private final Random mRandom = new Random();
    private final BalloonView[] mBalloons = new BalloonView[MAX_BALLOONS];
    private final TextView mCounter;
    private final BurstView mBurst;
    private boolean mRunning;

    public KidsBalloonLayer(Context context) {
        super(context);
        setClickable(false);
        setFocusable(false);
        setWillNotDraw(false);
        mWebPaint.setColor(0xDDFFFFFF);
        mWebPaint.setStrokeWidth(Math.max(2, 3 * getResources().getDisplayMetrics().density));

        for (int i = 0; i < MAX_BALLOONS; i++) {
            BalloonView balloon = new BalloonView(context);
            balloon.setVisibility(View.INVISIBLE);
            mBalloons[i] = balloon;
            addView(balloon, new LayoutParams(dp(76), dp(122)));
        }

        // The explosion (fragments, falling string, "POP!"), one reusable view above the balloons
        mBurst = new BurstView(context);
        addView(mBurst, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        mCounter = new TextView(context);
        mCounter.setTextSize(20);
        mCounter.setTypeface(com.liskovsoft.smartyoutubetv2.common.kids.KidsFonts.bold(context));
        mCounter.setTextColor(0xFF0D3C8C);
        mCounter.setPadding(dp(14), dp(4), dp(14), dp(4));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFFFFD54F);
        background.setCornerRadius(dp(18));
        mCounter.setBackground(background);
        mCounter.setVisibility(sPopped > 0 ? View.VISIBLE : View.GONE);
        mCounter.setText(context.getString(R.string.kids_balloons, sPopped));
        LayoutParams counterParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        counterParams.setMargins(dp(16), dp(16), dp(16), dp(16));
        addView(mCounter, counterParams);
    }

    /**
     * Over the player: take every tap (balloons and empty space) except the back button corner
     */
    public void setConsumeTouches(boolean consume) {
        mConsumeTouches = consume;
        if (consume) {
            sPlayerLayer = new java.lang.ref.WeakReference<>(this);
        }
    }

    /**
     * True while balloons are shown over the player (the player must not show its controls on taps)
     */
    public static boolean isPlayerLayerActive() {
        KidsBalloonLayer layer = sPlayerLayer.get();
        return layer != null && layer.mRunning && layer.isShown();
    }

    /**
     * Balloons start right of this x (the hero loader is on the left)
     */
    public void setAvoidLeft(int px) {
        mAvoidLeft = px;
    }

    /**
     * The hero loader: a web line goes from the top-left corner to its top
     */
    public void setWebAnchor(@androidx.annotation.Nullable View anchor) {
        if (anchor != null && !com.liskovsoft.smartyoutubetv2.common.kids.KidsTheme.isWeb(getContext())) {
            anchor = null; // no web line in the neutral theme (the balloons still avoid the loader)
        }
        mAnchor = anchor;
        invalidate();
    }

    public void setOnPopListener(@androidx.annotation.Nullable Runnable onPop) {
        mOnPop = onPop;
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent event) {
        if (!mConsumeTouches) {
            return super.onTouchEvent(event);
        }
        int corner = (int) (120 * getResources().getDisplayMetrics().density);
        return !(event.getX() < corner && event.getY() < corner); // the back button corner stays free
    }

    @Override
    protected void onDraw(android.graphics.Canvas canvas) {
        super.onDraw(canvas);
        if (mAnchor != null && mAnchor.getVisibility() == View.VISIBLE && mAnchor.getWidth() > 0) {
            float x = mAnchor.getLeft() + mAnchor.getWidth() / 2f;
            float y = mAnchor.getTop() + mAnchor.getHeight() * 0.12f;
            canvas.drawLine(x * 0.35f, 0, x, y, mWebPaint);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        KidsSfx.warmUp(getContext()); // the first pop must be heard
        update();
    }

    @Override
    protected void onDetachedFromWindow() {
        setRunning(false);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        update();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (oldh == 0 && h > 0) {
            post(this::update);
        }
    }

    private void update() {
        setRunning(isShown() && getHeight() > 0);
    }

    private void setRunning(boolean running) {
        if (mRunning == running) {
            return;
        }

        mRunning = running;

        for (int i = 0; i < MAX_BALLOONS; i++) {
            if (running) {
                mBalloons[i].launch(500 + i * 1_300L); // staggered
            } else {
                mBalloons[i].halt();
            }
        }
    }

    private void onPopped() {
        sPopped++;
        mCounter.setText(getContext().getString(R.string.kids_balloons, sPopped));
        mCounter.setVisibility(View.VISIBLE);
        KidsSfx.play(getContext(), KidsSfx.POP);
        if (mOnPop != null) {
            mOnPop.run();
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    /**
     * Balloon explosion: 10 rubber fragments in the balloon colour fly out with gravity and fade (~450 ms), the string
     * falls, and a yellow comic star with "POP!" (Luckiest Guy) flashes. One view and one animator, reused.
     */
    private static final class BurstView extends View {
        private static final int FRAGMENTS = 10;
        private static final long DURATION_MS = 450;
        private final android.graphics.Paint mPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint mText = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final Path mPath = new Path();
        private final float[] mAngle = new float[FRAGMENTS];
        private final float[] mSpeed = new float[FRAGMENTS];
        private final float[] mSize = new float[FRAGMENTS];
        private final float[] mSpin = new float[FRAGMENTS];
        private final Random mRandom = new Random();
        private ValueAnimator mAnimator;
        private float mT = 1;
        private float mX;
        private float mY;
        private float mRadius;
        private int mColor;
        private float mStringX;
        private float mStringY;
        private float mStringLength;

        BurstView(Context context) {
            super(context);
            setClickable(false);
            setFocusable(false);
            mText.setTypeface(com.liskovsoft.smartyoutubetv2.common.kids.KidsFonts.fun(context));
            mText.setTextAlign(android.graphics.Paint.Align.CENTER);
        }

        void burst(float x, float y, float radius, int color, float stringX, float stringY, float stringLength) {
            mX = x;
            mY = y;
            mRadius = radius;
            mColor = color;
            mStringX = stringX;
            mStringY = stringY;
            mStringLength = stringLength;
            for (int i = 0; i < FRAGMENTS; i++) {
                mAngle[i] = (float) (Math.PI * 2 * i / FRAGMENTS + (mRandom.nextFloat() - 0.5f) * 0.5f);
                mSpeed[i] = radius * (3.5f + mRandom.nextFloat() * 3f); // px per second
                mSize[i] = radius * (0.16f + mRandom.nextFloat() * 0.14f);
                mSpin[i] = (mRandom.nextFloat() - 0.5f) * 1_400;
            }
            if (mAnimator != null) {
                mAnimator.cancel();
            }
            mAnimator = ValueAnimator.ofFloat(0, 1);
            mAnimator.setDuration(DURATION_MS);
            mAnimator.setInterpolator(new LinearInterpolator());
            mAnimator.addUpdateListener(a -> {
                mT = (float) a.getAnimatedValue();
                invalidate();
            });
            mAnimator.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (mAnimator != null) {
                mAnimator.cancel();
                mAnimator = null;
            }
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (mT >= 1) {
                return;
            }
            float seconds = mT * DURATION_MS / 1000f;
            float gravity = getHeight() * 2.2f;
            int alpha = (int) (255 * (1 - mT));

            // Falling string
            mPaint.setStyle(android.graphics.Paint.Style.STROKE);
            mPaint.setStrokeWidth(Math.max(2, mRadius * 0.06f));
            mPaint.setColor((alpha << 24) | 0x00FFFFFF);
            float drop = 0.5f * gravity * seconds * seconds;
            canvas.drawLine(mStringX, mStringY + drop, mStringX + mRadius * 0.15f * mT, mStringY + drop + mStringLength, mPaint);

            // Rubber fragments
            mPaint.setStyle(android.graphics.Paint.Style.FILL);
            mPaint.setColor((alpha << 24) | (mColor & 0x00FFFFFF));
            for (int i = 0; i < FRAGMENTS; i++) {
                float fx = mX + (float) Math.cos(mAngle[i]) * mSpeed[i] * seconds;
                float fy = mY + (float) Math.sin(mAngle[i]) * mSpeed[i] * seconds + 0.5f * gravity * seconds * seconds;
                float s = mSize[i];
                int save = canvas.save();
                canvas.rotate(mSpin[i] * seconds, fx, fy);
                mPath.reset(); // a jagged rubber bit
                mPath.moveTo(fx - s, fy - s * 0.4f);
                mPath.lineTo(fx + s * 0.2f, fy - s * 0.7f);
                mPath.lineTo(fx + s, fy - s * 0.1f);
                mPath.lineTo(fx + s * 0.4f, fy + s * 0.6f);
                mPath.lineTo(fx - s * 0.6f, fy + s * 0.4f);
                mPath.close();
                canvas.drawPath(mPath, mPaint);
                canvas.restoreToCount(save);
            }

            // Comic "POP!" star (grows fast, then fades)
            float k = mT < 0.3f ? mT / 0.3f : 1;
            float scale = 0.6f + 0.5f * k;
            int starAlpha = mT < 0.6f ? 255 : (int) (255 * (1 - (mT - 0.6f) / 0.4f));
            float r = mRadius * 1.3f * scale;
            mPath.reset();
            for (int i = 0; i < 16; i++) {
                double a = -Math.PI / 2 + Math.PI * i / 8;
                float rr = i % 2 == 0 ? r : r * 0.62f;
                float px = mX + (float) Math.cos(a) * rr;
                float py = mY + (float) Math.sin(a) * rr;
                if (i == 0) {
                    mPath.moveTo(px, py);
                } else {
                    mPath.lineTo(px, py);
                }
            }
            mPath.close();
            mPaint.setColor((starAlpha << 24) | 0x00FFD54F);
            canvas.drawPath(mPath, mPaint);
            mPaint.setStyle(android.graphics.Paint.Style.STROKE);
            mPaint.setStrokeWidth(Math.max(2, r * 0.05f));
            mPaint.setColor((starAlpha << 24) | 0x00E53935);
            canvas.drawPath(mPath, mPaint);
            mText.setTextSize(r * 0.55f);
            mText.setColor((starAlpha << 24) | 0x00D32F2F);
            canvas.drawText("POP!", mX, mY + r * 0.2f, mText);
        }
    }

    private final class BalloonView extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mPath = new Path();
        private final RectF mRect = new RectF();
        private ValueAnimator mAnimator;
        private int mColor;
        private boolean mPopping;

        BalloonView(Context context) {
            super(context);
            setFocusable(false);
            setOnClickListener(v -> pop());
        }

        void launch(long delayMs) {
            halt();
            mPopping = false;
            mColor = COLORS[mRandom.nextInt(COLORS.length)];
            invalidate();

            int width = KidsBalloonLayer.this.getWidth();
            int height = KidsBalloonLayer.this.getHeight();
            int minX = Math.min(mAvoidLeft, Math.max(0, width - getLayoutParams().width - 1));
            int baseX = minX + mRandom.nextInt(Math.max(1, width - getLayoutParams().width - minX));
            float sway = dp(14);
            float phase = mRandom.nextFloat() * 6.28f;
            setTranslationX(baseX);
            setTranslationY(height);
            setScaleX(1f);
            setScaleY(1f);
            setAlpha(1f);
            setVisibility(View.VISIBLE);

            mAnimator = ValueAnimator.ofFloat(0, 1);
            mAnimator.setDuration(7_000 + mRandom.nextInt(3_000));
            mAnimator.setStartDelay(delayMs);
            mAnimator.setInterpolator(new LinearInterpolator());
            mAnimator.addUpdateListener(animation -> {
                float t = (float) animation.getAnimatedValue();
                setTranslationY(height - t * (height + getHeight()));
                setTranslationX(baseX + sway * (float) Math.sin(phase + t * 9));
            });
            mAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
                private boolean mCancelled;

                @Override
                public void onAnimationCancel(android.animation.Animator animation) {
                    mCancelled = true;
                }

                @Override
                public void onAnimationEnd(android.animation.Animator animation) {
                    if (!mCancelled && mRunning) {
                        launch(mRandom.nextInt(800)); // a new one from below
                    }
                }
            });
            mAnimator.start();
        }

        void halt() {
            if (mAnimator != null) {
                mAnimator.cancel();
                mAnimator = null;
            }
            animate().cancel();
            setVisibility(View.INVISIBLE);
        }

        private void pop() {
            if (mPopping || getVisibility() != View.VISIBLE) {
                return;
            }
            mPopping = true;
            if (mAnimator != null) {
                mAnimator.cancel();
                mAnimator = null;
            }
            onPopped();
            // Gone at once: rubber bits fly out, the string falls, "POP!"
            float w = getWidth();
            float bodyH = getHeight() * 0.72f;
            float x = getTranslationX();
            float y = getTranslationY();
            mBurst.burst(x + w / 2, y + bodyH / 2, Math.min(w, bodyH) / 2, mColor, x + w / 2, y + bodyH, getHeight() - bodyH);
            setVisibility(View.INVISIBLE);
            postDelayed(() -> {
                if (mRunning && mPopping) {
                    launch(0); // a new one appears
                }
            }, 350);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            float bodyH = h * 0.72f;

            // String
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(dp(2));
            mPaint.setColor(0xCCFFFFFF);
            mPath.reset();
            mPath.moveTo(w / 2, bodyH + dp(6));
            mPath.cubicTo(w * 0.35f, bodyH + (h - bodyH) * 0.4f, w * 0.65f, bodyH + (h - bodyH) * 0.7f, w / 2, h);
            canvas.drawPath(mPath, mPaint);

            // Knot
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(mColor);
            mPath.reset();
            mPath.moveTo(w / 2, bodyH - dp(2));
            mPath.lineTo(w / 2 - dp(7), bodyH + dp(8));
            mPath.lineTo(w / 2 + dp(7), bodyH + dp(8));
            mPath.close();
            canvas.drawPath(mPath, mPaint);

            // Body
            mRect.set(dp(3), dp(2), w - dp(3), bodyH);
            canvas.drawOval(mRect, mPaint);
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(dp(2));
            mPaint.setColor(0x55000000);
            canvas.drawOval(mRect, mPaint);

            // Shine
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(0x88FFFFFF);
            mRect.set(w * 0.22f, bodyH * 0.12f, w * 0.42f, bodyH * 0.38f);
            canvas.drawOval(mRect, mPaint);
        }
    }
}
