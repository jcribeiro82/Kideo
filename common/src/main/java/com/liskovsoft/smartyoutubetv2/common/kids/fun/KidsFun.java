package com.liskovsoft.smartyoutubetv2.common.kids.fun;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsVoice;

import java.lang.ref.WeakReference;

/**
 * SmartTubeKids small surprises and playful effects. Parent toggle: "Animações divertidas" (all of them);
 * sounds: "Sons". Everything is decorative: added on top of the current screen, never takes touches (except the
 * balloons), never delays loading or playback.
 * <ul>
 *     <li>Balloons to pop while waiting ({@link #createBalloonLayer}).</li>
 *     <li>"Ferramentas" on the pressed card ({@link #onCardClicked}).</li>
 *     <li>The hero waves (big) on the first Home of the day, with the greeting voice ({@link #onHomeReady}).</li>
 *     <li>Confetti on the first video of the day and a "Vídeos hoje: N" sticker ({@link #onFirstFrame}).</li>
 * </ul>
 */
public final class KidsFun {
    private static WeakReference<Activity> sHome = new WeakReference<>(null);
    private static WeakReference<Activity> sPlayer = new WeakReference<>(null);
    private static boolean sWavePending;
    @Nullable
    private static String sLastFrameVideoId;
    @Nullable
    private static KidsVoice sVoice;

    private KidsFun() {
    }

    public static boolean isAnimationsEnabled(@Nullable Context context) {
        if (context == null) {
            return false;
        }
        KidsData data = KidsData.instance(context);
        return data.isKidsBuild() && data.isFunAnimationsEnabled();
    }

    /**
     * Spoken phrase from the hero voice pack (falls back to text-to-speech or silence)
     */
    public static void say(Context context, String text, String key) {
        if (sVoice == null) {
            sVoice = new KidsVoice(context);
        }
        sVoice.say(text, key);
    }

    // Screens

    public static void setHomeActivity(@Nullable Activity activity) {
        sHome = new WeakReference<>(activity);
        if (activity != null && sWavePending) {
            sWavePending = false;
            activity.getWindow().getDecorView().post(() -> showHeroWave(activity));
        }
    }

    public static void setPlayerActivity(@Nullable Activity activity) {
        sPlayer = new WeakReference<>(activity);
    }

    @Nullable
    private static ViewGroup contentOf(@Nullable Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return null;
        }
        View content = activity.findViewById(android.R.id.content);
        return content instanceof ViewGroup ? (ViewGroup) content : null;
    }

    // 1. Balloons while waiting

    /**
     * @return the balloon layer for a loader, or null when the animations are off
     */
    @Nullable
    public static View createBalloonLayer(Context context) {
        return isAnimationsEnabled(context) ? new KidsBalloonLayer(context) : null;
    }

    // 2. Tools on the pressed card

    /**
     * Starts the short card effect. Call it right before starting the video: they run in parallel.
     */
    public static void onCardClicked(@Nullable View card) {
        if (card == null || !isAnimationsEnabled(card.getContext()) || !(card.getContext() instanceof Activity)) {
            return;
        }

        ViewGroup content = contentOf((Activity) card.getContext());
        if (content == null || card.getWidth() == 0) {
            return;
        }

        try {
            RectF rect = KidsToolTransitionView.rectIn(card, content);
            int mode = KidsToolTransitionView.randomMode();
            KidsToolTransitionView view = new KidsToolTransitionView(card.getContext(), card, rect, mode, heroDrawable(card.getContext()));
            content.addView(view, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            view.start(content);
        } catch (Exception e) {
            // decorative only
        }
    }

    // 3. Small surprises

    /**
     * Home rows are on screen (called with the greeting voice): the hero waves, first time of the day only
     */
    public static void onHomeReady(Context context) {
        if (!isAnimationsEnabled(context) || !KidsData.instance(context).takeFirstToday("wave")) {
            return;
        }

        Activity home = sHome.get();
        if (contentOf(home) != null) {
            showHeroWave(home);
        } else {
            sWavePending = true; // shown when the Home screen comes back
        }
    }

    /**
     * First frame of a video: "Vídeos hoje: N" (counted here, once per video) and confetti on the first one of the day
     */
    public static void onFirstFrame(Context context, @Nullable String videoId) {
        if (context == null || videoId == null || videoId.equals(sLastFrameVideoId)) {
            return;
        }
        sLastFrameVideoId = videoId;

        KidsData data = KidsData.instance(context);
        if (!data.isKidsBuild()) {
            return;
        }

        int count = data.incVideosToday();

        if (!isAnimationsEnabled(context)) {
            return;
        }

        Activity player = sPlayer.get();
        ViewGroup content = contentOf(player);
        if (content == null) {
            return;
        }

        showSticker(content, context.getString(R.string.kids_videos_today, count));

        if (data.takeFirstToday("confetti")) {
            KidsConfettiView confetti = new KidsConfettiView(player);
            content.addView(confetti, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            confetti.start(content);
            KidsSfx.play(context, KidsSfx.CONFETTI);
        }
    }

    private static void showHeroWave(Activity activity) {
        ViewGroup content = contentOf(activity);
        Drawable hero = heroDrawable(activity);
        if (content == null || hero == null || content.getHeight() == 0) {
            return;
        }

        int height = (int) (content.getHeight() * 0.5f); // big: half of the screen height
        int width = hero.getIntrinsicHeight() > 0 ? height * hero.getIntrinsicWidth() / hero.getIntrinsicHeight() : height;
        ImageView view = new ImageView(activity);
        view.setImageDrawable(hero);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setClickable(false);
        view.setFocusable(false);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, height, Gravity.BOTTOM | Gravity.END);
        params.rightMargin = (int) (content.getWidth() * 0.06f);
        content.addView(view, params);
        view.setPivotX(width / 2f);
        view.setPivotY(height);
        view.setTranslationY(height);

        // Up (0-15%), four waves (15-85%), down (85-100%)
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(2_800);
        animator.addUpdateListener(animation -> {
            float t = (float) animation.getAnimatedValue();
            if (t < 0.15f) {
                float k = t / 0.15f;
                view.setTranslationY(height * (1 - k) * (1 - k));
                view.setRotation(0);
            } else if (t < 0.85f) {
                view.setTranslationY(0);
                view.setRotation(10 * (float) Math.sin((t - 0.15f) / 0.7f * 4 * 2 * Math.PI));
            } else {
                float k = (t - 0.85f) / 0.15f;
                view.setRotation(0);
                view.setTranslationY(height * k * k);
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                content.removeView(view);
            }
        });
        animator.start();
    }

    private static void showSticker(ViewGroup content, String text) {
        Context context = content.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        TextView sticker = new TextView(context);
        sticker.setText(text);
        sticker.setTextSize(22);
        sticker.setTypeface(com.liskovsoft.smartyoutubetv2.common.kids.KidsFonts.bold(context));
        sticker.setTextColor(0xFF0D3C8C);
        sticker.setPadding((int) (18 * density), (int) (6 * density), (int) (18 * density), (int) (6 * density));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xFFFFD54F);
        background.setCornerRadius(22 * density);
        background.setStroke((int) (3 * density), 0xFFFFFFFF);
        sticker.setBackground(background);
        sticker.setRotation(-4);
        sticker.setClickable(false);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        params.topMargin = (int) (20 * density);
        content.addView(sticker, params);
        sticker.setScaleX(0);
        sticker.setScaleY(0);
        sticker.animate().scaleX(1).scaleY(1).setDuration(250).setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> sticker.animate().alpha(0).setStartDelay(2_500).setDuration(400)
                        .withEndAction(() -> content.removeView(sticker)).start()).start();
    }

    @Nullable
    private static Drawable heroDrawable(Context context) {
        int id = context.getResources().getIdentifier("kids_hero", "drawable", context.getPackageName());
        return id != 0 ? ContextCompat.getDrawable(context, id) : null;
    }
}
