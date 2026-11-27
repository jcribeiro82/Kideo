package com.liskovsoft.smartyoutubetv2.tv.ui.mod.leanback.misc;

import android.content.Context;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.tv.R;

/**
 * SmartTubeKids loader: the animated hero (swinging on a web line), big and centered, with a short caption.<br/>
 * The animation runs only while the view is visible and attached (cheap on old devices).
 */
final class KidsLoaderView extends LinearLayout {
    private final ImageView mImage;

    KidsLoaderView(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setClickable(false);
        setFocusable(false);

        float density = context.getResources().getDisplayMetrics().density;

        mImage = new ImageView(context);
        // The hero pack's image (gently rocking), else the built-in animated hero on its web line
        android.graphics.Bitmap packHero = com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.heroImage(context, "hero",
                (int) (210 * context.getResources().getDisplayMetrics().density));
        if (packHero != null) {
            mImage.setImageBitmap(packHero);
            android.animation.ObjectAnimator rock = android.animation.ObjectAnimator.ofFloat(mImage, "rotation", -8f, 8f);
            rock.setDuration(900);
            rock.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            rock.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            mImage.setTag(rock);
        } else {
            int loader = com.liskovsoft.smartyoutubetv2.common.kids.KidsTheme.loaderRes(context); // web line or rocking
            mImage.setImageDrawable(ContextCompat.getDrawable(context, loader != 0 ? loader : R.drawable.progress_large_holo));
        }
        mImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        addView(mImage, new LayoutParams((int) (210 * density), (int) (210 * density)));

        TextView caption = new TextView(context);
        caption.setText(R.string.kids_loading);
        caption.setTextColor(0xFFFFFFFF);
        caption.setTextSize(20);
        caption.setTypeface(caption.getTypeface(), android.graphics.Typeface.BOLD);
        caption.setShadowLayer(3, 0, 2, 0x99000000);
        caption.setGravity(Gravity.CENTER);
        addView(caption, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        setAnimationRunning(false);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateAnimation();
    }

    private void updateAnimation() {
        setAnimationRunning(isShown());
    }

    private void setAnimationRunning(boolean running) {
        if (mImage != null && mImage.getTag() instanceof android.animation.ValueAnimator) { // hero pack image
            android.animation.ValueAnimator rock = (android.animation.ValueAnimator) mImage.getTag();
            if (running && !rock.isStarted()) {
                rock.start();
            } else if (!running && rock.isStarted()) {
                rock.cancel();
            }
            return;
        }
        Drawable drawable = mImage != null ? mImage.getDrawable() : null;

        if (!(drawable instanceof Animatable)) {
            return;
        }

        Animatable animatable = (Animatable) drawable;

        if (running && !animatable.isRunning()) {
            animatable.start();
        } else if (!running && animatable.isRunning()) {
            animatable.stop();
        }
    }
}
