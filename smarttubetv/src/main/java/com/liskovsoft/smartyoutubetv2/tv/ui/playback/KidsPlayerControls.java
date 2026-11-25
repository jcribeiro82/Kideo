package com.liskovsoft.smartyoutubetv2.tv.ui.playback;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsManager;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * SmartTubeKids player exits for small children (touch):<br/>
 * 1) a big round "back" button (top-left), shown for a few seconds on any tap;<br/>
 * 2) swipe down on the video (vertical fling, at least 25% of the screen height) closes the player.<br/>
 * The system Back button keeps working as before. Only active in the kids build.
 */
final class KidsPlayerControls {
    private static final long HIDE_DELAY_MS = 3_000;
    private static final float SWIPE_MIN_SCREEN_FRACTION = 0.25f;
    private final Activity mActivity;
    private final ImageView mBackButton;
    private final GestureDetector mGestureDetector;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mHideBackButton;
    private boolean mIsClosing;

    private KidsPlayerControls(Activity activity) {
        mActivity = activity;

        int size = (int) (64 * activity.getResources().getDisplayMetrics().density);
        int margin = (int) (16 * activity.getResources().getDisplayMetrics().density);

        mBackButton = new ImageView(activity);
        mBackButton.setImageResource(R.drawable.kids_back_button);
        mBackButton.setContentDescription(activity.getString(R.string.kids_back));
        mBackButton.setFocusable(false); // don't interfere with D-pad navigation
        mBackButton.setVisibility(View.GONE);
        mBackButton.setOnClickListener(v -> close());

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.START);
        params.setMargins(margin, margin, margin, margin);
        ((ViewGroup) activity.findViewById(android.R.id.content)).addView(mBackButton, params);

        mHideBackButton = () -> mBackButton.setVisibility(View.GONE);

        mGestureDetector = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || e2 == null) {
                    return false;
                }

                float dy = e2.getY() - e1.getY();
                float dx = e2.getX() - e1.getX();
                int height = mActivity.getWindow().getDecorView().getHeight();

                // Only a clearly vertical downward fling (horizontal seek gestures are left alone)
                if (velocityY > 0 && dy > height * SWIPE_MIN_SCREEN_FRACTION && Math.abs(dy) > 2 * Math.abs(dx)) {
                    close();
                    return true;
                }

                return false;
            }
        });
    }

    @Nullable
    static KidsPlayerControls attachIfNeeded(Activity activity) {
        return KidsManager.isKidsUiEnabled() ? new KidsPlayerControls(activity) : null;
    }

    /**
     * @return true when the event closed the player (consumed)
     */
    boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            mBackButton.setVisibility(View.VISIBLE);
            mHandler.removeCallbacks(mHideBackButton);
            mHandler.postDelayed(mHideBackButton, HIDE_DELAY_MS);
        }

        return mGestureDetector.onTouchEvent(event) && mIsClosing;
    }

    private void close() {
        if (mIsClosing) {
            return;
        }

        mIsClosing = true;
        mHandler.removeCallbacks(mHideBackButton);
        mActivity.finish(); // same path as the Back button
        mHandler.postDelayed(() -> mIsClosing = false, 1_000);
    }
}
