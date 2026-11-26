package com.liskovsoft.smartyoutubetv2.common.kids.fun;


import com.liskovsoft.smartyoutubetv2.common.kids.KidsStrings;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsFavorites;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsManager;

/**
 * SmartTubeKids heart button (drawn in code): red and filled for a favourite, white outline otherwise.<br/>
 * Used on the video cards and in the player. Not focusable, so the D-pad navigation stays as it was.
 */
public final class KidsHeartView extends android.view.View {
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mPath = new Path();
    @Nullable
    private Video mVideo;
    private boolean mFavorite;
    private int mLastSize;

    public KidsHeartView(Context context) {
        super(context);
        setFocusable(false);
        setContentDescription(KidsStrings.get(context, R.string.kids_favorites_row));
        setOnClickListener(v -> toggle());
    }

    public void setVideo(@Nullable Video video) {
        mVideo = video;
        boolean favorite = video != null && KidsFavorites.isFavorite(getContext(), video.videoId);
        if (favorite != mFavorite) {
            mFavorite = favorite;
            invalidate();
        }
    }

    private void toggle() {
        if (mVideo == null) {
            return;
        }

        mFavorite = KidsFavorites.toggle(getContext(), mVideo);
        invalidate();

        if (mFavorite) {
            String text = KidsStrings.get(getContext(), R.string.kids_favorite_added);
            MessageHelpers.showMessage(getContext(), text);
            KidsFun.say(getContext(), KidsManager.withName(getContext(), text), "fav_added");
            if (KidsFun.isAnimationsEnabled(getContext())) {
                animate().scaleX(1.35f).scaleY(1.35f).setDuration(120)
                        .withEndAction(() -> animate().scaleX(1f).scaleY(1f).setDuration(160).start()).start();
            }
        } else {
            MessageHelpers.showMessage(getContext(), R.string.kids_favorite_removed);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int size = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;

        // Round backdrop, so the heart is visible on any thumbnail
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(0x88000000);
        canvas.drawCircle(cx, cy, size / 2f, mPaint);

        if (size != mLastSize) {
            mLastSize = size;
            float s = size * 0.56f; // heart width
            float left = cx - s / 2;
            float top = cy - s * 0.42f;
            mPath.reset();
            mPath.moveTo(cx, top + s * 0.25f);
            mPath.cubicTo(cx, top, left, top, left, top + s * 0.3f);
            mPath.cubicTo(left, top + s * 0.55f, cx - s * 0.1f, top + s * 0.7f, cx, top + s * 0.88f);
            mPath.cubicTo(cx + s * 0.1f, top + s * 0.7f, left + s, top + s * 0.55f, left + s, top + s * 0.3f);
            mPath.cubicTo(left + s, top, cx, top, cx, top + s * 0.25f);
            mPath.close();
        }

        if (mFavorite) {
            mPaint.setColor(0xFFE53935);
            canvas.drawPath(mPath, mPaint);
        }
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(Math.max(2, size * 0.06f));
        mPaint.setColor(0xFFFFFFFF);
        canvas.drawPath(mPath, mPaint);
    }
}
