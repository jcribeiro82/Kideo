package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Friendly cartoon hand(s) (the hero's red glove) showing N raised fingers: 0-5 on one hand, 6-10 on two hands.<br/>
 * Every finger is drawn separately, always in the same order starting from the thumb (thumb, index, middle, ring, little),
 * so any count can be composed. Lightweight: plain Canvas shapes, no bitmaps.
 */
public class KidsHandView extends View {
    private static final int GLOVE = 0xFFD32F2F;
    private static final int OUTLINE = 0xFFFFFFFF;
    private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private int mFingers;

    public KidsHandView(Context context, int fingers) {
        super(context);
        mFingers = Math.max(0, Math.min(10, fingers));
        mFill.setColor(GLOVE);
        mFill.setStyle(Paint.Style.FILL);
        mStroke.setColor(OUTLINE);
        mStroke.setStyle(Paint.Style.STROKE);
        mStroke.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setFingers(int fingers) {
        mFingers = Math.max(0, Math.min(10, fingers));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int hands = mFingers > 5 ? 2 : 1;
        float handWidth = getWidth() / (float) hands;

        for (int i = 0; i < hands; i++) {
            int fingers = hands == 1 ? mFingers : (i == 0 ? 5 : mFingers - 5);
            drawHand(canvas, i * handWidth, 0, handWidth, getHeight(), fingers);
        }
    }

    /**
     * Hand in a 100x120 design box, scaled to fit the given area
     */
    private void drawHand(Canvas canvas, float left, float top, float width, float height, int fingers) {
        float scale = Math.min(width / 100f, height / 120f);
        float dx = left + (width - 100 * scale) / 2;
        float dy = top + (height - 120 * scale) / 2;
        mStroke.setStrokeWidth(3 * scale);

        canvas.save();
        canvas.translate(dx, dy);
        canvas.scale(scale, scale);

        // Fingers (index, middle, ring, little): x, raised height
        float[][] fingerSpecs = {{30, 52}, {44, 58}, {58, 54}, {72, 44}};
        for (int f = 0; f < 4; f++) {
            boolean raised = fingers >= f + 2; // finger #1 is the thumb
            float x = fingerSpecs[f][0];
            float length = raised ? fingerSpecs[f][1] : 12;
            mRect.set(x, 64 - length, x + 12, 70);
            canvas.drawRoundRect(mRect, 6, 6, mFill);
            canvas.drawRoundRect(mRect, 6, 6, mStroke);
        }

        // Palm
        mRect.set(24, 58, 88, 112);
        canvas.drawRoundRect(mRect, 18, 18, mFill);
        canvas.drawRoundRect(mRect, 18, 18, mStroke);

        // Thumb (first finger): sticks out to the left when raised, folded over the palm otherwise
        canvas.save();
        if (fingers >= 1) {
            canvas.rotate(-40, 28, 80);
            mRect.set(4, 72, 34, 86);
        } else {
            mRect.set(30, 74, 58, 86);
        }
        canvas.drawRoundRect(mRect, 7, 7, mFill);
        canvas.drawRoundRect(mRect, 7, 7, mStroke);
        canvas.restore();

        // Cuff
        mRect.set(30, 106, 82, 118);
        mFill.setColor(OUTLINE);
        canvas.drawRoundRect(mRect, 4, 4, mFill);
        mFill.setColor(GLOVE);

        canvas.restore();
    }
}
