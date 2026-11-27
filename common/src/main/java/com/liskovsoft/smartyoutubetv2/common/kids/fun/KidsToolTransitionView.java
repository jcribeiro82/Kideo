package com.liskovsoft.smartyoutubetv2.common.kids.fun;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import androidx.annotation.Nullable;

/**
 * SmartTubeKids "Ferramentas": a short (≤ 600 ms) playful effect on the pressed card, chosen at random:
 * <ul>
 *     <li>a hammer taps the card three times;</li>
 *     <li>a key opens a padlock on the card;</li>
 *     <li>the hero (≥ 1/3 of the screen height) shoots a web line that pulls the card.</li>
 * </ul>
 * Purely decorative: it starts together with the video request and never delays it. One view, one animator;
 * the card itself only gets a small temporary translation, restored at the end.
 */
final class KidsToolTransitionView extends View {
    static final long DURATION_MS = 600;
    private static final int HAMMER = 0;
    private static final int LOCK = 1;
    private static final int WEB = 2;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final RectF mRect = new RectF();
    private final RectF mCard = new RectF();
    private final View mCardView;
    private final int mMode;
    @Nullable
    private final Drawable mHero;
    private float mProgress;
    private float mPullX;
    private float mPullY;

    KidsToolTransitionView(Context context, View card, RectF cardRect, int mode, @Nullable Drawable hero) {
        super(context);
        setClickable(false);
        setFocusable(false);
        mCardView = card;
        mCard.set(cardRect);
        mMode = hero == null && mode == WEB ? HAMMER : mode;
        mHero = hero;
    }

    /**
     * @param web the web line only with the web hero's theme (KidsTheme)
     */
    static int randomMode(boolean web) {
        return new java.util.Random().nextInt(web ? 3 : 2);
    }

    void start(ViewGroup parent) {
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(DURATION_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(animation -> {
            mProgress = (float) animation.getAnimatedValue();
            updateCard();
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                mCardView.setTranslationX(0);
                mCardView.setTranslationY(0);
                parent.removeView(KidsToolTransitionView.this);
            }
        });
        animator.start();
    }

    private void updateCard() {
        float p = mProgress;
        switch (mMode) {
            case HAMMER:
                mCardView.setTranslationX(-dp(6) * hitStrength());
                break;
            case LOCK:
                mCardView.setTranslationY(p > 0.55f && p < 0.75f ? -dp(4) * (float) Math.sin((p - 0.55f) / 0.2f * Math.PI) : 0);
                break;
            case WEB:
                float pull = p < 0.45f ? 0 : p < 0.75f ? ease((p - 0.45f) / 0.3f) : 1 - ease((p - 0.75f) / 0.25f);
                mCardView.setTranslationX(mPullX * pull);
                mCardView.setTranslationY(mPullY * pull);
                break;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float alpha = mProgress < 0.1f ? mProgress / 0.1f : mProgress > 0.9f ? (1 - mProgress) / 0.1f : 1;
        mPaint.setAlpha(255);

        switch (mMode) {
            case HAMMER:
                drawHammer(canvas, alpha);
                break;
            case LOCK:
                drawLock(canvas, alpha);
                break;
            case WEB:
                drawWeb(canvas);
                break;
        }
    }

    // Hammer: hits at 1/6, 1/2 and 5/6 of the animation
    private float hammerAngle() {
        return 38 * Math.abs((float) Math.cos(3 * Math.PI * mProgress));
    }

    private float hitStrength() {
        return Math.max(0, 1 - hammerAngle() / 8);
    }

    private void drawHammer(Canvas canvas, float alpha) {
        float length = Math.max(dp(70), mCard.height() * 0.8f);
        float headW = length * 0.5f;
        float headH = length * 0.24f;
        boolean mirror = mCard.right + headW * 1.3f > getWidth();
        int save = canvas.save();
        if (mirror) {
            canvas.scale(-1, 1, mCard.centerX(), 0);
        }
        float px = mCard.right + headW * 0.75f;
        float py = mCard.top + mCard.height() * 0.3f + length;
        canvas.rotate(hammerAngle(), px, py);

        // Handle
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(withAlpha(0xFF8D5524, alpha));
        mRect.set(px - headH * 0.22f, py - length, px + headH * 0.22f, py);
        canvas.drawRoundRect(mRect, dp(4), dp(4), mPaint);
        // Head
        mPaint.setColor(withAlpha(0xFF78909C, alpha));
        mRect.set(px - headW * 0.75f, py - length - headH / 2, px + headW * 0.25f, py - length + headH / 2);
        canvas.drawRoundRect(mRect, dp(5), dp(5), mPaint);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(dp(2));
        mPaint.setColor(withAlpha(0xFF263238, alpha));
        canvas.drawRoundRect(mRect, dp(5), dp(5), mPaint);
        canvas.restoreToCount(save);

        // Impact lines
        float hit = hitStrength();
        if (hit > 0) {
            float x = mirror ? mCard.left : mCard.right;
            float y = mCard.top + mCard.height() * 0.3f;
            float dir = mirror ? -1 : 1;
            mPaint.setColor(withAlpha(0xFFFFD54F, hit * alpha));
            mPaint.setStrokeWidth(dp(4));
            for (int i = -1; i <= 1; i++) {
                canvas.drawLine(x + dir * dp(6), y + i * dp(14), x + dir * dp(24), y + i * dp(22), mPaint);
            }
        }
    }

    private void drawLock(Canvas canvas, float alpha) {
        float p = mProgress;
        float w = Math.max(dp(60), mCard.height() * 0.42f);
        float h = w * 0.8f;
        float cx = mCard.centerX();
        float cy = mCard.centerY() + h * 0.2f;
        float scale = p > 0.8f ? 1 + (p - 0.8f) : 1;
        int save = canvas.save();
        canvas.scale(scale, scale, cx, cy);

        // Shackle: lifts and swings open after the key turns
        float open = p < 0.6f ? 0 : Math.min(1, (p - 0.6f) / 0.15f);
        float shackleW = w * 0.62f;
        int s2 = canvas.save();
        canvas.translate(0, -open * h * 0.25f);
        canvas.rotate(-open * 25, cx - shackleW / 2, cy - h / 2);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(w * 0.13f);
        mPaint.setColor(withAlpha(0xFF90A4AE, alpha));
        mRect.set(cx - shackleW / 2, cy - h / 2 - shackleW * 0.85f, cx + shackleW / 2, cy - h / 2 + shackleW * 0.15f);
        canvas.drawArc(mRect, 180, 180, false, mPaint);
        canvas.drawLine(cx - shackleW / 2, cy - h / 2 - shackleW * 0.35f, cx - shackleW / 2, cy - h / 2 + dp(2), mPaint);
        canvas.drawLine(cx + shackleW / 2, cy - h / 2 - shackleW * 0.35f, cx + shackleW / 2, cy - h / 2 + dp(2), mPaint);
        canvas.restoreToCount(s2);

        // Body + keyhole
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(withAlpha(0xFFFFC107, alpha));
        mRect.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2);
        canvas.drawRoundRect(mRect, dp(8), dp(8), mPaint);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(dp(3));
        mPaint.setColor(withAlpha(0xFF5D4037, alpha));
        canvas.drawRoundRect(mRect, dp(8), dp(8), mPaint);
        mPaint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy - h * 0.08f, w * 0.08f, mPaint);
        mRect.set(cx - w * 0.04f, cy - h * 0.08f, cx + w * 0.04f, cy + h * 0.22f);
        canvas.drawRect(mRect, mPaint);

        // Key: slides in from the right to the keyhole, then turns (squashed = seen from the side)
        float keyLen = w * 0.9f;
        float slide = p < 0.4f ? 1 - ease(p / 0.4f) : 0;
        float turn = p < 0.4f ? 0 : Math.min(1, (p - 0.4f) / 0.2f);
        float tipX = cx + slide * (mCard.width() * 0.6f + keyLen);
        float keyY = cy - h * 0.02f;
        int s3 = canvas.save();
        canvas.scale(1, Math.max(0.15f, (float) Math.cos(turn * Math.PI / 2)), tipX, keyY);
        mPaint.setColor(withAlpha(0xFFFFB300, alpha));
        mRect.set(tipX, keyY - w * 0.05f, tipX + keyLen * 0.7f, keyY + w * 0.05f);
        canvas.drawRect(mRect, mPaint);
        mRect.set(tipX + w * 0.08f, keyY + w * 0.04f, tipX + w * 0.16f, keyY + w * 0.14f); // teeth
        canvas.drawRect(mRect, mPaint);
        mRect.set(tipX + w * 0.22f, keyY + w * 0.04f, tipX + w * 0.28f, keyY + w * 0.11f);
        canvas.drawRect(mRect, mPaint);
        canvas.drawCircle(tipX + keyLen * 0.82f, keyY, w * 0.2f, mPaint); // bow
        mPaint.setColor(withAlpha(0xFF5D4037, alpha));
        canvas.drawCircle(tipX + keyLen * 0.86f, keyY, w * 0.07f, mPaint);
        canvas.restoreToCount(s3);
        canvas.restoreToCount(save);
    }

    private void drawWeb(Canvas canvas) {
        if (mHero == null) {
            return;
        }

        float p = mProgress;
        int screenH = getHeight();
        int heroH = (int) (screenH * 0.36f); // always well over a quarter of the screen
        int heroW = mHero.getIntrinsicHeight() > 0 ? heroH * mHero.getIntrinsicWidth() / mHero.getIntrinsicHeight() : heroH;
        boolean onRight = mCard.centerX() < getWidth() / 2f; // the hero stands on the other side
        float in = p < 0.2f ? ease(p / 0.2f) : p > 0.85f ? 1 - ease((p - 0.85f) / 0.15f) : 1;
        int left = onRight ? (int) (getWidth() - heroW * in) : (int) (-heroW + heroW * in);
        int top = screenH - heroH;
        mHero.setBounds(left, top, left + heroW, top + heroH);
        mHero.draw(canvas);

        float handX = onRight ? left + heroW * 0.15f : left + heroW * 0.85f;
        float handY = top + heroH * 0.3f;
        mPullX = (handX - mCard.centerX()) * 0.2f;
        mPullY = (handY - mCard.centerY()) * 0.2f;
        mPullX = Math.max(-dp(60), Math.min(dp(60), mPullX));
        mPullY = Math.max(-dp(60), Math.min(dp(60), mPullY));

        if (p < 0.2f || p > 0.85f) {
            return;
        }

        float shoot = Math.min(1, (p - 0.2f) / 0.25f);
        float targetX = mCard.centerX() + mCardView.getTranslationX();
        float targetY = mCard.centerY() + mCardView.getTranslationY();
        float endX = handX + (targetX - handX) * shoot;
        float endY = handY + (targetY - handY) * shoot;
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        mPaint.setColor(0xFFFFFFFF);
        mPaint.setStrokeWidth(dp(4));
        canvas.drawLine(handX, handY, endX, endY, mPaint);

        if (shoot >= 1) { // web splat on the card
            mPaint.setStrokeWidth(dp(3));
            float r = Math.min(mCard.width(), mCard.height()) * 0.22f;
            canvas.drawCircle(endX, endY, r * 0.5f, mPaint);
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3;
                canvas.drawLine(endX, endY, endX + (float) Math.cos(a) * r, endY + (float) Math.sin(a) * r, mPaint);
            }
        }
    }

    private static float ease(float t) {
        t = Math.max(0, Math.min(1, t));
        return 1 - (1 - t) * (1 - t);
    }

    private static int withAlpha(int color, float alpha) {
        int a = (int) (((color >>> 24) & 0xFF) * Math.max(0, Math.min(1, alpha)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    static RectF rectIn(View view, View parent) {
        int[] v = new int[2];
        int[] p = new int[2];
        view.getLocationInWindow(v);
        parent.getLocationInWindow(p);
        Rect r = new Rect(v[0] - p[0], v[1] - p[1], v[0] - p[0] + view.getWidth(), v[1] - p[1] + view.getHeight());
        return new RectF(r);
    }
}
