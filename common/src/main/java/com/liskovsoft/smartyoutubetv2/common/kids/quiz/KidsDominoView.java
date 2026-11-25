package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Domino tile (white, rounded, black pips) using the standard 0-6 pip layouts, so the child learns to recognise them.<br/>
 * Shows one half (top only) or the whole tile (two halves). Plain Canvas shapes.
 */
public class KidsDominoView extends View {
    // Standard layouts on a 3x3 grid (column, row)
    private static final int[][][] LAYOUTS = {
            {},
            {{1, 1}},
            {{0, 0}, {2, 2}},
            {{0, 0}, {1, 1}, {2, 2}},
            {{0, 0}, {2, 0}, {0, 2}, {2, 2}},
            {{0, 0}, {2, 0}, {1, 1}, {0, 2}, {2, 2}},
            {{0, 0}, {0, 1}, {0, 2}, {2, 0}, {2, 1}, {2, 2}}
    };
    private final Paint mTile = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mPip = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final int mTop;
    private final int mBottom;

    /**
     * @param top pips on the top half (0-6)
     * @param bottom pips on the bottom half (0-6) or -1 for a single half
     */
    public KidsDominoView(Context context, int top, int bottom) {
        super(context);
        mTop = Math.max(0, Math.min(6, top));
        mBottom = bottom < 0 ? -1 : Math.min(6, bottom);
        mTile.setColor(0xFFFFFFFF);
        mBorder.setColor(0xFF1A237E);
        mBorder.setStyle(Paint.Style.STROKE);
        mPip.setColor(0xFF000000);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        boolean single = mBottom < 0;
        // Design box: 60 x 60 (half) or 60 x 120 (tile)
        float boxH = single ? 60 : 120;
        float scale = Math.min(getWidth() / 64f, getHeight() / (boxH + 4));
        float dx = (getWidth() - 60 * scale) / 2;
        float dy = (getHeight() - boxH * scale) / 2;

        canvas.save();
        canvas.translate(dx, dy);
        canvas.scale(scale, scale);

        mRect.set(0, 0, 60, boxH);
        canvas.drawRoundRect(mRect, 8, 8, mTile);
        mBorder.setStrokeWidth(2.5f);
        canvas.drawRoundRect(mRect, 8, 8, mBorder);

        drawHalf(canvas, 0, mTop);

        if (!single) {
            mBorder.setStrokeWidth(2f);
            canvas.drawLine(6, 60, 54, 60, mBorder);
            drawHalf(canvas, 60, mBottom);
        }

        canvas.restore();
    }

    private void drawHalf(Canvas canvas, float top, int pips) {
        for (int[] pos : LAYOUTS[pips]) {
            float cx = 14 + pos[0] * 16;
            float cy = top + 14 + pos[1] * 16;
            canvas.drawCircle(cx, cy, 5.5f, mPip);
        }
    }
}
