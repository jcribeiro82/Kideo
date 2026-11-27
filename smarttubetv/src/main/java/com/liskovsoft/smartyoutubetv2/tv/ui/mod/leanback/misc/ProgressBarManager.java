package com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.misc;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ProgressBar;

import androidx.core.content.ContextCompat;
import androidx.leanback.app.BrowseFragment;
import androidx.leanback.app.VerticalGridFragment;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsManager;
import com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsBalloonLayer;
import com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsFun;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * Manager for showing/hiding progress bar widget. This class lets user specify an initial
 * delay after which the progress bar will be shown. This is currently being used in
 * {@link BrowseFragment} & {@link VerticalGridFragment} to show {@link ProgressBar}
 * while the data is being loaded.
 */
public final class ProgressBarManager {
    // Default delay for progress bar widget.
    private static final long SHOW_DELAY_MS = 500;
    private static final long HIDE_DELAY_MS = 50;
    private long mHideTimeMs;
    
    ViewGroup rootView;
    View mProgressBarView;
    boolean mEnableProgressBar = true;
    boolean mUserProvidedProgressBar;
    boolean mIsShowing;
    private int mPosition = Gravity.CENTER;

    private final Runnable showRunnable = new Runnable() {
        @Override
        public void run() {
            if (!mEnableProgressBar || (!mUserProvidedProgressBar && rootView == null)) {
                return;
            }

            if (mIsShowing) {
                if (mProgressBarView == null) {
                    mProgressBarView = createProgressBar(rootView, mPosition, false);
                } else if (mUserProvidedProgressBar) {
                    mProgressBarView.setVisibility(View.VISIBLE);
                }
            }
        }
    };

    private final Runnable hideRunnable = new Runnable() {
        @Override
        public void run() {
            if (mUserProvidedProgressBar) {
                mProgressBarView.setVisibility(View.INVISIBLE);
            } else if (mProgressBarView != null) {
                rootView.removeView(mProgressBarView);
                mProgressBarView = null;
            }
        }
    };

    private static View createProgressBar(ViewGroup rootView, int position, boolean player) {
        if (KidsManager.isKidsUiEnabled()) { // SmartTubeKids: big animated hero loader with a caption
            View loaderView = new KidsLoaderView(rootView.getContext());
            FrameLayout.LayoutParams loaderParams = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT);
            loaderParams.gravity = position;

            // Balloons to pop while waiting (full screen); off with "Animações divertidas" (then the hero stays centred)
            View balloons = KidsFun.createBalloonLayer(rootView.getContext());
            if (!(balloons instanceof KidsBalloonLayer)) {
                rootView.addView(loaderView, loaderParams);
                return loaderView;
            }

            // The swinging hero moves to the bottom-left corner, hanging from a web line from the top-left corner;
            // the balloons use the rest of the screen and the hero bounces when one pops
            KidsBalloonLayer layer = (KidsBalloonLayer) balloons;
            float density = rootView.getResources().getDisplayMetrics().density;
            int screenW = rootView.getResources().getDisplayMetrics().widthPixels;
            loaderParams.gravity = Gravity.BOTTOM | Gravity.START;
            loaderParams.leftMargin = (int) (16 * density);
            loaderParams.bottomMargin = (int) (8 * density);
            layer.setAvoidLeft(Math.min(screenW / 3, (int) (250 * density)));
            layer.setWebAnchor(loaderView);
            layer.setConsumeTouches(player);
            layer.setOnPopListener(() -> loaderView.animate().scaleX(1.12f).scaleY(1.12f).setDuration(120)
                    .withEndAction(() -> loaderView.animate().scaleX(1f).scaleY(1f).setDuration(160).start()).start());

            FrameLayout container = new FrameLayout(rootView.getContext());
            container.addView(balloons, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            container.addView(loaderView, loaderParams);
            rootView.addView(container, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            return container;
        }

        ProgressBar progressBarView = new ProgressBar(
                rootView.getContext(), null, android.R.attr.progressBarStyleLarge);
        progressBarView.setIndeterminate(true);
        progressBarView.setIndeterminateDrawable(
                ContextCompat.getDrawable(rootView.getContext(), R.drawable.progress_large_holo));

        FrameLayout.LayoutParams progressBarParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        progressBarParams.gravity = position;
        rootView.addView(progressBarView, progressBarParams);

        return progressBarView;
    }

    /**
     * Sets the root view on which the progress bar will be attached. This class assumes the
     * root view to be {@link FrameLayout} in order to position the progress bar widget
     * in the center of the screen.
     *
     * @param rootView view that will contain the progress bar.
     */
    public void setRootView(ViewGroup rootView) {
        this.rootView = rootView;
    }

    /**
     * Displays the progress bar.
     */
    public void show() {
        if (mEnableProgressBar) {
            mIsShowing = true;
            Utils.removeCallbacks(hideRunnable);
            Utils.postDelayed(showRunnable, System.currentTimeMillis() - mHideTimeMs > HIDE_DELAY_MS ? SHOW_DELAY_MS : 0);
        }
    }

    /**
     * Hides the progress bar.
     */
    public void hide() {
        mHideTimeMs = System.currentTimeMillis();
        mIsShowing = false;
        Utils.removeCallbacks(showRunnable);
        Utils.postDelayed(hideRunnable, HIDE_DELAY_MS);
    }

    public boolean isShowing() {
        return mIsShowing;
    }

    /**
     * Sets a custom view to be shown in place of the default {@link ProgressBar}. This
     * view must have a parent. Once set, we maintain the visibility property of this view.
     *
     * @param progressBarView custom view that will be shown to indicate progress.
     */
    public void setProgressBarView(View progressBarView) {
        if (progressBarView.getParent() == null) {
            throw new IllegalArgumentException("Must have a parent");
        }

        this.mProgressBarView = progressBarView;
        this.mProgressBarView.setVisibility(View.INVISIBLE);
        mUserProvidedProgressBar = true;
    }

    /**
     * Disables progress bar.
     */
    public void disableProgressBar() {
        mEnableProgressBar = false;
    }

    /**
     * Enables progress bar.
     */
    public void enableProgressBar() {
        mEnableProgressBar = true;
    }

    public void setPosition(int position) {
        mPosition = position;
    }

    @androidx.annotation.Nullable
    public static View setup(androidx.leanback.app.ProgressBarManager manager, ViewGroup rootView) {
        if (rootView != null) {
            View view = createProgressBar(rootView, Gravity.CENTER, true);
            manager.setProgressBarView(view);
            return view;
        }
        return null;
    }
}
