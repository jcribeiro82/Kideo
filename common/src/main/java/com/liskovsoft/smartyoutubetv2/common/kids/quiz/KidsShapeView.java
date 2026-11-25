package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * SmartTubeKids: simple drawn objects for the questions (Android 5 devices may lack a colour emoji font).<br/>
 * Draws N copies of one object in rows of up to 5: apple, star, balloon, fish, flower, car, or a plain shape.
 */
public class KidsShapeView extends View {
    public static final int APPLE = 0;
    public static final int STAR = 1;
    public static final int BALLOON = 2;
    public static final int FISH = 3;
    public static final int FLOWER = 4;
    public static final int CAR = 5;
    public static final int SHAPE_CIRCLE = 10;
    public static final int SHAPE_SQUARE = 11;
    public static final int SHAPE_TRIANGLE = 12;
    public static final int SHAPE_STAR = 13;
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final RectF mRect = new RectF();
    private final int mType;
    private final int mCount;
    private int mHighlight = -1;
    private float mScale = 1;
    private boolean mSilhouette;

    /**
     * Only the shadow (black), for "Qual é a sombra?"
     */
    public KidsShapeView setSilhouette(boolean silhouette) {
        mSilhouette = silhouette;
        android.graphics.ColorFilter filter = silhouette ?
                new android.graphics.PorterDuffColorFilter(0xFF212121, android.graphics.PorterDuff.Mode.SRC_IN) : null;
        mFill.setColorFilter(filter);
        mStroke.setColorFilter(filter);
        invalidate();
        return this;
    }

    /**
     * Object size (1 = full), for "Qual é o maior?"
     */
    public KidsShapeView setObjectScale(float scale) {
        mScale = scale;
        invalidate();
        return this;
    }

    public KidsShapeView(Context context, int type, int count) {
        super(context);
        mType = type;
        mCount = Math.max(1, count);
        mStroke.setStyle(Paint.Style.STROKE);
        mStroke.setColor(0xFF1A237E);
        mStroke.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int columns = Math.min(5, mCount);
        int rows = (mCount + 4) / 5;
        float cell = Math.min(getWidth() / (float) columns, getHeight() / (float) rows);
        float size = cell * 0.8f * mScale;
        float left = (getWidth() - columns * cell) / 2;
        float top = (getHeight() - rows * cell) / 2;
        mStroke.setStrokeWidth(Math.max(2, size / 30));

        for (int i = 0; i < mCount; i++) {
            float cx = left + (i % 5) * cell + cell / 2;
            float cy = top + (i / 5) * cell + cell / 2;
            if (i == mHighlight) { // the object the hero is counting now
                mFill.setColor(0xFFFFD54F);
                canvas.drawCircle(cx, cy, cell * 0.5f, mFill);
            }
            drawObject(canvas, cx, cy, size / 2);
        }
    }

    /**
     * Highlights one object (-1 = none), used while the hero counts
     */
    public void setHighlight(int index) {
        mHighlight = index;
        invalidate();
    }

    /**
     * Centre of object i, in this view's coordinates
     */
    public float[] getObjectCenter(int i) {
        int columns = Math.min(5, mCount);
        int rows = (mCount + 4) / 5;
        float cell = Math.min(getWidth() / (float) columns, getHeight() / (float) rows);
        float left = (getWidth() - columns * cell) / 2;
        float top = (getHeight() - rows * cell) / 2;
        return new float[] {left + (i % 5) * cell + cell / 2, top + (i / 5) * cell + cell / 2};
    }

    private void drawObject(Canvas canvas, float cx, float cy, float r) {
        switch (mType) {
            case APPLE:
                mFill.setColor(0xFFE53935);
                canvas.drawCircle(cx, cy + r * 0.1f, r * 0.85f, mFill);
                mFill.setColor(0xFF43A047);
                mRect.set(cx, cy - r, cx + r * 0.5f, cy - r * 0.6f);
                canvas.drawOval(mRect, mFill);
                mFill.setColor(0xFF6D4C41);
                canvas.drawRect(cx - r * 0.06f, cy - r, cx + r * 0.06f, cy - r * 0.6f, mFill);
                break;
            case STAR:
            case SHAPE_STAR:
                mFill.setColor(mType == STAR ? 0xFFFDD835 : 0xFF8E24AA);
                star(cx, cy, r);
                canvas.drawPath(mPath, mFill);
                canvas.drawPath(mPath, mStroke);
                break;
            case BALLOON:
                mFill.setColor(0xFF1E88E5);
                mRect.set(cx - r * 0.65f, cy - r, cx + r * 0.65f, cy + r * 0.55f);
                canvas.drawOval(mRect, mFill);
                canvas.drawLine(cx, cy + r * 0.55f, cx, cy + r, mStroke);
                break;
            case FISH:
                mFill.setColor(0xFFFB8C00);
                mRect.set(cx - r * 0.8f, cy - r * 0.45f, cx + r * 0.4f, cy + r * 0.45f);
                canvas.drawOval(mRect, mFill);
                mPath.reset();
                mPath.moveTo(cx + r * 0.3f, cy);
                mPath.lineTo(cx + r, cy - r * 0.45f);
                mPath.lineTo(cx + r, cy + r * 0.45f);
                mPath.close();
                canvas.drawPath(mPath, mFill);
                mFill.setColor(0xFF000000);
                canvas.drawCircle(cx - r * 0.45f, cy - r * 0.1f, r * 0.08f, mFill);
                break;
            case FLOWER:
                mFill.setColor(0xFFEC407A);
                for (int p = 0; p < 6; p++) {
                    double angle = Math.PI * 2 * p / 6;
                    canvas.drawCircle(cx + (float) Math.cos(angle) * r * 0.5f, cy + (float) Math.sin(angle) * r * 0.5f, r * 0.38f, mFill);
                }
                mFill.setColor(0xFFFDD835);
                canvas.drawCircle(cx, cy, r * 0.32f, mFill);
                break;
            case CAR:
                mFill.setColor(0xFFE53935);
                mRect.set(cx - r, cy - r * 0.2f, cx + r, cy + r * 0.4f);
                canvas.drawRoundRect(mRect, r * 0.15f, r * 0.15f, mFill);
                mRect.set(cx - r * 0.55f, cy - r * 0.6f, cx + r * 0.45f, cy - r * 0.1f);
                canvas.drawRoundRect(mRect, r * 0.15f, r * 0.15f, mFill);
                mFill.setColor(0xFF212121);
                canvas.drawCircle(cx - r * 0.55f, cy + r * 0.45f, r * 0.22f, mFill);
                canvas.drawCircle(cx + r * 0.55f, cy + r * 0.45f, r * 0.22f, mFill);
                break;
            case SHAPE_CIRCLE:
                mFill.setColor(0xFF1E88E5);
                canvas.drawCircle(cx, cy, r * 0.9f, mFill);
                canvas.drawCircle(cx, cy, r * 0.9f, mStroke);
                break;
            case SHAPE_SQUARE:
                mFill.setColor(0xFF43A047);
                mRect.set(cx - r * 0.8f, cy - r * 0.8f, cx + r * 0.8f, cy + r * 0.8f);
                canvas.drawRect(mRect, mFill);
                canvas.drawRect(mRect, mStroke);
                break;
            case SHAPE_TRIANGLE:
            default:
                mFill.setColor(0xFFFB8C00);
                mPath.reset();
                mPath.moveTo(cx, cy - r * 0.9f);
                mPath.lineTo(cx + r * 0.95f, cy + r * 0.75f);
                mPath.lineTo(cx - r * 0.95f, cy + r * 0.75f);
                mPath.close();
                canvas.drawPath(mPath, mFill);
                canvas.drawPath(mPath, mStroke);
                break;
        }
    }

    private void star(float cx, float cy, float r) {
        mPath.reset();
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2 + Math.PI * i / 5;
            float radius = i % 2 == 0 ? r : r * 0.45f;
            float x = cx + (float) Math.cos(angle) * radius;
            float y = cy + (float) Math.sin(angle) * radius;
            if (i == 0) {
                mPath.moveTo(x, y);
            } else {
                mPath.lineTo(x, y);
            }
        }
        mPath.close();
    }
}
