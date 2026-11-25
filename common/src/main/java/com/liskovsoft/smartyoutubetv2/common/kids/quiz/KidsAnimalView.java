package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * SmartTubeKids: simple animal faces drawn in code (no emoji font on Android 5) for "Qual é a vaca?" and
 * "Qual faz muuu?": cow, cat, dog, duck, sheep, pig.
 */
public class KidsAnimalView extends View {
    public static final int COW = 0;
    public static final int CAT = 1;
    public static final int DOG = 2;
    public static final int DUCK = 3;
    public static final int SHEEP = 4;
    public static final int PIG = 5;
    public static final int COUNT = 6;
    private static final int INK = 0xFF1A1A1A;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    private final RectF mRect = new RectF();
    private final int mAnimal;

    public KidsAnimalView(Context context, int animal) {
        super(context);
        mAnimal = animal;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float size = Math.min(getWidth(), getHeight()) * 0.9f;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float u = size / 20; // unit

        switch (mAnimal) {
            case COW:
                ellipse(canvas, cx - 7 * u, cy - 6 * u, 3 * u, 2 * u, 0xFFF5F5F5); // ears
                ellipse(canvas, cx + 7 * u, cy - 6 * u, 3 * u, 2 * u, 0xFFF5F5F5);
                tri(canvas, cx - 5 * u, cy - 7 * u, cx - 3.5f * u, cy - 10 * u, cx - 2.5f * u, cy - 6.5f * u, 0xFFBCAAA4); // horns
                tri(canvas, cx + 5 * u, cy - 7 * u, cx + 3.5f * u, cy - 10 * u, cx + 2.5f * u, cy - 6.5f * u, 0xFFBCAAA4);
                ellipse(canvas, cx, cy, 6.5f * u, 7.5f * u, 0xFFF5F5F5); // head
                ellipse(canvas, cx - 3 * u, cy - 3 * u, 2.2f * u, 1.8f * u, INK); // spots
                ellipse(canvas, cx + 3.5f * u, cy - 1 * u, 1.6f * u, 1.3f * u, INK);
                ellipse(canvas, cx, cy + 4.5f * u, 4.5f * u, 3 * u, 0xFFF8BBD0); // snout
                dot(canvas, cx - 1.6f * u, cy + 4.5f * u, 0.7f * u, INK);
                dot(canvas, cx + 1.6f * u, cy + 4.5f * u, 0.7f * u, INK);
                eyes(canvas, cx, cy - 1 * u, u);
                break;
            case CAT:
                tri(canvas, cx - 6.5f * u, cy - 2 * u, cx - 6 * u, cy - 10 * u, cx - 1.5f * u, cy - 6 * u, 0xFFFB8C00);
                tri(canvas, cx + 6.5f * u, cy - 2 * u, cx + 6 * u, cy - 10 * u, cx + 1.5f * u, cy - 6 * u, 0xFFFB8C00);
                ellipse(canvas, cx, cy, 7 * u, 6.5f * u, 0xFFFB8C00);
                eyes(canvas, cx, cy - 1.5f * u, u);
                tri(canvas, cx - 1 * u, cy + 1.5f * u, cx + 1 * u, cy + 1.5f * u, cx, cy + 2.7f * u, 0xFFF06292); // nose
                line(canvas, cx - 2 * u, cy + 2.5f * u, cx - 8 * u, cy + 1.5f * u, 0.4f * u); // whiskers
                line(canvas, cx - 2 * u, cy + 3.2f * u, cx - 8 * u, cy + 4 * u, 0.4f * u);
                line(canvas, cx + 2 * u, cy + 2.5f * u, cx + 8 * u, cy + 1.5f * u, 0.4f * u);
                line(canvas, cx + 2 * u, cy + 3.2f * u, cx + 8 * u, cy + 4 * u, 0.4f * u);
                break;
            case DOG:
                ellipse(canvas, cx - 6.5f * u, cy + 0.5f * u, 2.5f * u, 5.5f * u, 0xFF5D4037); // floppy ears
                ellipse(canvas, cx + 6.5f * u, cy + 0.5f * u, 2.5f * u, 5.5f * u, 0xFF5D4037);
                ellipse(canvas, cx, cy, 6 * u, 7 * u, 0xFFA1887F);
                ellipse(canvas, cx, cy + 3.5f * u, 3.5f * u, 2.8f * u, 0xFFD7CCC8);
                ellipse(canvas, cx, cy + 2.2f * u, 1.6f * u, 1.1f * u, INK); // nose
                eyes(canvas, cx, cy - 2 * u, u);
                ellipse(canvas, cx + 0.8f * u, cy + 5.6f * u, 1 * u, 1.4f * u, 0xFFF06292); // tongue
                break;
            case DUCK:
                ellipse(canvas, cx, cy - 1 * u, 6.5f * u, 6.5f * u, 0xFFFDD835);
                ellipse(canvas, cx, cy + 4 * u, 4.5f * u, 2 * u, 0xFFFB8C00); // beak
                line(canvas, cx - 4 * u, cy + 4 * u, cx + 4 * u, cy + 4 * u, 0.4f * u);
                eyes(canvas, cx, cy - 2.5f * u, u);
                tri(canvas, cx - 1 * u, cy - 7 * u, cx + 1.5f * u, cy - 10 * u, cx + 2 * u, cy - 6.5f * u, 0xFFFDD835); // tuft
                break;
            case SHEEP:
                for (int i = 0; i < 10; i++) { // wool
                    double a = Math.PI * 2 * i / 10;
                    dot(canvas, cx + (float) Math.cos(a) * 6.5f * u, cy - 1 * u + (float) Math.sin(a) * 6.5f * u, 3 * u, 0xFFF5F5F5);
                }
                ellipse(canvas, cx, cy + 1 * u, 4.3f * u, 5.5f * u, 0xFF424242); // face
                ellipse(canvas, cx - 5 * u, cy - 0.5f * u, 2 * u, 1.2f * u, 0xFF424242); // ears
                ellipse(canvas, cx + 5 * u, cy - 0.5f * u, 2 * u, 1.2f * u, 0xFF424242);
                eyes(canvas, cx, cy - 0.5f * u, u);
                break;
            case PIG:
            default:
                tri(canvas, cx - 6 * u, cy - 3 * u, cx - 6.5f * u, cy - 9 * u, cx - 2 * u, cy - 6 * u, 0xFFF48FB1);
                tri(canvas, cx + 6 * u, cy - 3 * u, cx + 6.5f * u, cy - 9 * u, cx + 2 * u, cy - 6 * u, 0xFFF48FB1);
                ellipse(canvas, cx, cy, 7 * u, 6.5f * u, 0xFFF8BBD0);
                ellipse(canvas, cx, cy + 2.5f * u, 3 * u, 2.2f * u, 0xFFF48FB1); // snout
                dot(canvas, cx - 1.1f * u, cy + 2.5f * u, 0.6f * u, 0xFF880E4F);
                dot(canvas, cx + 1.1f * u, cy + 2.5f * u, 0.6f * u, 0xFF880E4F);
                eyes(canvas, cx, cy - 2 * u, u);
                break;
        }
    }

    private void eyes(Canvas canvas, float cx, float cy, float u) {
        dot(canvas, cx - 2.5f * u, cy, 1.4f * u, 0xFFFFFFFF);
        dot(canvas, cx + 2.5f * u, cy, 1.4f * u, 0xFFFFFFFF);
        dot(canvas, cx - 2.3f * u, cy + 0.2f * u, 0.8f * u, INK);
        dot(canvas, cx + 2.7f * u, cy + 0.2f * u, 0.8f * u, INK);
    }

    private void ellipse(Canvas canvas, float cx, float cy, float rx, float ry, int color) {
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(color);
        mRect.set(cx - rx, cy - ry, cx + rx, cy + ry);
        canvas.drawOval(mRect, mPaint);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(Math.max(1.5f, rx / 12));
        mPaint.setColor(0x55000000);
        canvas.drawOval(mRect, mPaint);
    }

    private void dot(Canvas canvas, float cx, float cy, float r, int color) {
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(color);
        canvas.drawCircle(cx, cy, r, mPaint);
    }

    private void tri(Canvas canvas, float x1, float y1, float x2, float y2, float x3, float y3, int color) {
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(color);
        mPath.reset();
        mPath.moveTo(x1, y1);
        mPath.lineTo(x2, y2);
        mPath.lineTo(x3, y3);
        mPath.close();
        canvas.drawPath(mPath, mPaint);
    }

    private void line(Canvas canvas, float x1, float y1, float x2, float y2, float width) {
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(width);
        mPaint.setColor(INK);
        canvas.drawLine(x1, y1, x2, y2, mPaint);
    }
}
