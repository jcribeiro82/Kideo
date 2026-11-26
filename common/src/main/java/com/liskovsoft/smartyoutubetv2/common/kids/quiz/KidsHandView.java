package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Friendly cartoon hand(s) showing N raised fingers: 0-5 on one hand, 6-10 on two hands (see {@link KidsHandPainter},
 * the same drawing is rendered on a desktop by tools/hero_snapshots/FingerSheet.java). Plain Canvas shapes.
 */
public class KidsHandView extends View {
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final KidsHandPainter.Transform mTransform = new KidsHandPainter.Transform();
    private int mFingers;
    private Canvas mCanvas;
    private final KidsHandPainter.Pen mPen = new KidsHandPainter.Pen() {
        @Override
        public void capsule(float x1, float y1, float x2, float y2, float width, int color) {
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeCap(Paint.Cap.ROUND);
            mPaint.setStrokeWidth(width);
            mPaint.setColor(color);
            mCanvas.drawLine(x1, y1, x2, y2, mPaint);
        }

        @Override
        public void roundRect(float left, float top, float right, float bottom, float radius, int color) {
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(color);
            mRect.set(left, top, right, bottom);
            mCanvas.drawRoundRect(mRect, radius, radius, mPaint);
        }
    };

    public KidsHandView(Context context, int fingers) {
        super(context);
        mFingers = Math.max(0, Math.min(10, fingers));
    }

    public void setFingers(int fingers) {
        mFingers = Math.max(0, Math.min(10, fingers));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float pad = Math.min(getWidth(), getHeight()) * 0.04f;
        mCanvas = canvas;
        canvas.save();
        canvas.translate(pad, pad);
        KidsHandPainter.paint(mPen, getWidth() - 2 * pad, getHeight() - 2 * pad, mFingers, mTransform);
        canvas.restore();
        mCanvas = null;
    }
}
