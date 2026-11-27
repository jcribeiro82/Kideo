package com.liskovsoft.smartyoutubetv2.common.kids.fun;


import com.liskovsoft.smartyoutubetv2.common.kids.KidsStrings;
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
        updateCalmDim(activity);
        if (activity != null && sWavePending) {
            sWavePending = false;
            activity.getWindow().getDecorView().post(() -> showHeroWave(activity));
        }
    }

    public static void setPlayerActivity(@Nullable Activity activity) {
        sPlayer = new WeakReference<>(activity);
    }

    private static boolean sForeground;

    /**
     * Any kids screen in the foreground (set by the Home and the player on resume/pause)
     */
    public static void setForeground(boolean foreground) {
        sForeground = foreground;
    }

    public static boolean isForeground() {
        return sForeground;
    }

    /**
     * Speaks only when the app is on screen (a video that ends in the background closes quietly)
     */
    public static void sayIfForeground(Context context, String text, String key) {
        if (sForeground) {
            say(context, text, key);
        }
    }

    @Nullable
    private static ViewGroup contentOf(@Nullable Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return null;
        }
        View content = activity.findViewById(android.R.id.content);
        return content instanceof ViewGroup ? (ViewGroup) content : null;
    }

    // Bedtime routine

    private static final String CALM_DIM_TAG = "kids_calm_dim";

    /**
     * 30 min before bedtime: a soft dark veil over the Home (doesn't take touches); removed otherwise
     */
    public static void updateCalmDim(@Nullable Activity activity) {
        ViewGroup content = contentOf(activity);
        if (content == null) {
            return;
        }
        View veil = content.findViewWithTag(CALM_DIM_TAG);
        KidsData data = KidsData.instance(activity);
        // Only with bedtime switched on (off by default) and in the 30 min before it
        boolean calm = data.isBedtimeEnabled() && com.liskovsoft.smartyoutubetv2.common.kids.KidsScreenTime.isCalmTime(data);
        if (calm && veil == null) {
            com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("bedtime: calm veil on (bedtime %02d:%02d)",
                    data.getBedtimeStart() / 60, data.getBedtimeStart() % 60);
            veil = new View(activity);
            veil.setTag(CALM_DIM_TAG);
            veil.setBackgroundColor(0x55000814);
            veil.setClickable(false);
            veil.setFocusable(false);
            content.addView(veil, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } else if (!calm && veil != null) {
            com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf.log("bedtime: calm veil off");
            content.removeView(veil);
        }
    }

    /**
     * First Home of the calm time: the hero yawns and says only calm videos now
     */
    private static void showCalmHero(Activity activity) {
        ViewGroup content = contentOf(activity);
        if (content == null || content.getHeight() == 0) {
            return;
        }
        com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroView hero = new com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroView(activity);
        int height = (int) (content.getHeight() * 0.8f);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams((int) (height * 0.75f), height, Gravity.BOTTOM | Gravity.END);
        content.addView(hero, params);
        hero.play(com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroRig.YAWN);
        String text = KidsStrings.get(activity, R.string.kids_calm_time);
        say(activity, text, "calm_time");
        hero.postDelayed(() -> hero.play(com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroRig.WAVE_BYE), 3_600);
        hero.postDelayed(() -> content.removeView(hero), 6_500);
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
            int mode = KidsToolTransitionView.randomMode(com.liskovsoft.smartyoutubetv2.common.kids.KidsTheme.isWeb(card.getContext()));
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
    @Nullable
    public static Activity getHomeActivity() {
        Activity home = sHome.get();
        return home != null && !home.isFinishing() ? home : null;
    }

    public static void onHomeReady(Context context, boolean wave) {
        KidsData kidsData = KidsData.instance(context);
        if (com.liskovsoft.smartyoutubetv2.common.kids.KidsScreenTime.isCalmTime(kidsData) && kidsData.takeFirstToday("calm")) {
            Activity home = sHome.get();
            if (contentOf(home) != null) {
                updateCalmDim(home);
                showCalmHero(home);
                return; // no big wave at calm time
            }
        }
        if (!wave || !isAnimationsEnabled(context) || !kidsData.takeFirstToday("wave")) {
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
     * A video was really watched (30 s): "Vídeos hoje: N" (counted here, once per video) and confetti on the first one
     * of the day
     */
    public static void onVideoCounted(Context context, @Nullable String videoId) {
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
        if (content == null || content.getHeight() == 0) {
            return;
        }

        // The articulated hero, full body (~55% of the screen height), waving with his arm
        int height = (int) (content.getHeight() * 0.75f);
        int width = (int) (height * 0.75f);
        com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroView view = new com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroView(activity);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, height, Gravity.BOTTOM | Gravity.END);
        params.rightMargin = (int) (content.getWidth() * 0.04f);
        content.addView(view, params);
        view.play(com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroRig.WAVE_BYE);
        view.setTranslationY(height);

        // Up (0-12%), waving (12-88%), down (88-100%)
        ValueAnimator animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(3_200);
        animator.addUpdateListener(animation -> {
            float t = (float) animation.getAnimatedValue();
            if (t < 0.12f) {
                float k = t / 0.12f;
                view.setTranslationY(height * (1 - k) * (1 - k));
            } else if (t < 0.88f) {
                view.setTranslationY(0);
            } else {
                float k = (t - 0.88f) / 0.12f;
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
