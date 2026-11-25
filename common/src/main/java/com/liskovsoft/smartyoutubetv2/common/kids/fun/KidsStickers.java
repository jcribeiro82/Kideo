package com.liskovsoft.smartyoutubetv2.common.kids.fun;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.quiz.KidsAnimalView;
import com.liskovsoft.smartyoutubetv2.common.kids.quiz.KidsShapeView;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;

/**
 * SmartTubeKids sticker album: one sticker per completed challenge, in a fixed order (no streaks, nothing to lose).
 * All 24 stickers are drawn in code: the quiz objects and shapes, the animals and a few extra pictures.
 */
public final class KidsStickers {
    public static final int COUNT = 24;
    private static final String KEY = "kids_stickers";
    // 0-5 objects (apple, star, balloon, fish, flower, car), 6-9 shapes, 10-15 animals, 16-23 extra pictures
    private static final int EXTRA_HEART = 16;
    private static final int EXTRA_SUN = 17;
    private static final int EXTRA_MOON = 18;
    private static final int EXTRA_RAINBOW = 19;
    private static final int EXTRA_ROCKET = 20;
    private static final int EXTRA_CROWN = 21;
    private static final int EXTRA_MASK = 22;
    private static final int EXTRA_ICE_CREAM = 23;
    private static final int[] FRAME_COLORS = {0xFFE53935, 0xFF1E88E5, 0xFFFDD835, 0xFF43A047, 0xFFFB8C00, 0xFF8E24AA};

    private KidsStickers() {
    }

    public static int getCount(Context context) {
        return Math.min(COUNT, AppPrefs.instance(context).getInt(KEY, 0));
    }

    /**
     * A challenge was completed: the next sticker
     * @return its index, or -1 when the album is already full
     */
    public static int earn(Context context) {
        KidsData data = KidsData.instance(context);
        if (!data.isKidsBuild()) {
            return -1;
        }
        int count = getCount(context);
        if (count >= COUNT) {
            return -1;
        }
        AppPrefs.instance(context).putInt(KEY, count + 1);
        return count;
    }

    public static void clear(Context context) {
        AppPrefs.instance(context).putInt(KEY, 0);
    }

    public static void openAlbum(Context context) {
        Intent intent = new Intent(context, KidsAlbumActivity.class);
        if (!(context instanceof android.app.Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        try {
            context.startActivity(intent);
        } catch (Exception e) {
            // not declared (non kids build)
        }
    }

    /**
     * A sticker: a round white badge with a coloured border and the picture; a locked one is a faint grey disc
     */
    public static View create(Context context, int index, boolean earned) {
        FrameLayout frame = new FrameLayout(context);
        GradientDrawable badge = new GradientDrawable();
        badge.setShape(GradientDrawable.OVAL);
        float density = context.getResources().getDisplayMetrics().density;
        if (earned) {
            badge.setColor(0xFFFFFFFF);
            badge.setStroke((int) (5 * density), FRAME_COLORS[index % FRAME_COLORS.length]);
        } else {
            badge.setColor(0x33FFFFFF);
            badge.setStroke((int) (3 * density), 0x55FFFFFF);
        }
        frame.setBackground(badge);
        if (!earned) {
            return frame;
        }

        View picture;
        if (index < 6) {
            picture = new KidsShapeView(context, index, 1);
        } else if (index < 10) {
            picture = new KidsShapeView(context, KidsShapeView.SHAPE_CIRCLE + (index - 6), 1);
        } else if (index < 16) {
            picture = new KidsAnimalView(context, index - 10);
        } else {
            picture = new ExtraView(context, index);
        }
        int pad = (int) (10 * density);
        frame.setPadding(pad, pad, pad, pad);
        frame.addView(picture, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        return frame;
    }

    /**
     * The extra sticker pictures (heart, sun, moon, rainbow, rocket, crown, mask, ice cream)
     */
    private static final class ExtraView extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mPath = new Path();
        private final RectF mRect = new RectF();
        private final int mType;

        ExtraView(Context context, int type) {
            super(context);
            mType = type;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float s = Math.min(getWidth(), getHeight());
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float u = s / 20;
            mPaint.setStyle(Paint.Style.FILL);

            switch (mType) {
                case EXTRA_HEART: {
                    float w = 16 * u;
                    float left = cx - w / 2;
                    float top = cy - w * 0.42f;
                    mPath.reset();
                    mPath.moveTo(cx, top + w * 0.25f);
                    mPath.cubicTo(cx, top, left, top, left, top + w * 0.3f);
                    mPath.cubicTo(left, top + w * 0.55f, cx - w * 0.1f, top + w * 0.7f, cx, top + w * 0.88f);
                    mPath.cubicTo(cx + w * 0.1f, top + w * 0.7f, left + w, top + w * 0.55f, left + w, top + w * 0.3f);
                    mPath.cubicTo(left + w, top, cx, top, cx, top + w * 0.25f);
                    fill(0xFFE53935);
                    canvas.drawPath(mPath, mPaint);
                    break;
                }
                case EXTRA_SUN:
                    fill(0xFFFFB300);
                    mPaint.setStrokeWidth(1.3f * u);
                    for (int i = 0; i < 12; i++) {
                        double a = Math.PI * 2 * i / 12;
                        mPaint.setStyle(Paint.Style.STROKE);
                        canvas.drawLine(cx + (float) Math.cos(a) * 6 * u, cy + (float) Math.sin(a) * 6 * u,
                                cx + (float) Math.cos(a) * 9 * u, cy + (float) Math.sin(a) * 9 * u, mPaint);
                    }
                    fill(0xFFFDD835);
                    canvas.drawCircle(cx, cy, 5.5f * u, mPaint);
                    break;
                case EXTRA_MOON:
                    fill(0xFFFFE082);
                    canvas.drawCircle(cx, cy, 7 * u, mPaint);
                    fill(0xFFFFFFFF);
                    canvas.drawCircle(cx + 3.5f * u, cy - 2 * u, 6 * u, mPaint);
                    break;
                case EXTRA_RAINBOW: {
                    int[] colors = {0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF1E88E5, 0xFF8E24AA};
                    mPaint.setStyle(Paint.Style.STROKE);
                    mPaint.setStrokeWidth(1.4f * u);
                    for (int i = 0; i < colors.length; i++) {
                        mPaint.setColor(colors[i]);
                        float r = (9 - i * 1.4f) * u;
                        mRect.set(cx - r, cy + 3 * u - r, cx + r, cy + 3 * u + r);
                        canvas.drawArc(mRect, 180, 180, false, mPaint);
                    }
                    break;
                }
                case EXTRA_ROCKET:
                    fill(0xFFB0BEC5);
                    mRect.set(cx - 3 * u, cy - 6 * u, cx + 3 * u, cy + 5 * u);
                    canvas.drawRoundRect(mRect, 3 * u, 3 * u, mPaint);
                    fill(0xFFE53935);
                    tri(canvas, cx - 3 * u, cy - 4 * u, cx + 3 * u, cy - 4 * u, cx, cy - 9 * u);
                    tri(canvas, cx - 3 * u, cy + 1 * u, cx - 6 * u, cy + 6 * u, cx - 3 * u, cy + 5 * u);
                    tri(canvas, cx + 3 * u, cy + 1 * u, cx + 6 * u, cy + 6 * u, cx + 3 * u, cy + 5 * u);
                    fill(0xFF1E88E5);
                    canvas.drawCircle(cx, cy - 1.5f * u, 1.6f * u, mPaint);
                    fill(0xFFFB8C00);
                    tri(canvas, cx - 2 * u, cy + 5 * u, cx + 2 * u, cy + 5 * u, cx, cy + 9 * u);
                    break;
                case EXTRA_CROWN:
                    fill(0xFFFFC107);
                    mPath.reset();
                    mPath.moveTo(cx - 7 * u, cy + 4 * u);
                    mPath.lineTo(cx - 7 * u, cy - 4 * u);
                    mPath.lineTo(cx - 3.5f * u, cy);
                    mPath.lineTo(cx, cy - 6 * u);
                    mPath.lineTo(cx + 3.5f * u, cy);
                    mPath.lineTo(cx + 7 * u, cy - 4 * u);
                    mPath.lineTo(cx + 7 * u, cy + 4 * u);
                    mPath.close();
                    canvas.drawPath(mPath, mPaint);
                    fill(0xFFE53935);
                    canvas.drawCircle(cx, cy + 1.5f * u, 1.3f * u, mPaint);
                    break;
                case EXTRA_MASK: // the hero's blue band mask with round eyes
                    fill(0xFF1565C0);
                    mRect.set(cx - 8 * u, cy - 3 * u, cx + 8 * u, cy + 3 * u);
                    canvas.drawRoundRect(mRect, 3 * u, 3 * u, mPaint);
                    fill(0xFFFFFFFF);
                    canvas.drawCircle(cx - 3.5f * u, cy, 2.3f * u, mPaint);
                    canvas.drawCircle(cx + 3.5f * u, cy, 2.3f * u, mPaint);
                    fill(0xFF1A1A1A);
                    canvas.drawCircle(cx - 3.5f * u, cy, 1 * u, mPaint);
                    canvas.drawCircle(cx + 3.5f * u, cy, 1 * u, mPaint);
                    fill(0xFFFDD835);
                    canvas.drawCircle(cx, cy + 6.5f * u, 1.5f * u, mPaint);
                    break;
                case EXTRA_ICE_CREAM:
                default:
                    fill(0xFFD7A86E);
                    tri(canvas, cx - 4 * u, cy, cx + 4 * u, cy, cx, cy + 9 * u);
                    fill(0xFFF48FB1);
                    canvas.drawCircle(cx, cy - 2 * u, 4.5f * u, mPaint);
                    fill(0xFFFFFFFF);
                    canvas.drawCircle(cx - 1.5f * u, cy - 3.5f * u, 1 * u, mPaint);
                    fill(0xFFE53935);
                    canvas.drawCircle(cx, cy - 7 * u, 1.3f * u, mPaint);
                    break;
            }
        }

        private void fill(int color) {
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(color);
        }

        private void tri(Canvas canvas, float x1, float y1, float x2, float y2, float x3, float y3) {
            mPath.reset();
            mPath.moveTo(x1, y1);
            mPath.lineTo(x2, y2);
            mPath.lineTo(x3, y3);
            mPath.close();
            canvas.drawPath(mPath, mPaint);
        }
    }
}
