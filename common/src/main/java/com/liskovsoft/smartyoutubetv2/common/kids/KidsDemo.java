package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;

import androidx.annotation.Nullable;

/**
 * SmartTubeKids screenshots (debuggable builds only): opens one screen with demo data, nothing is saved.
 * <pre>
 * adb shell am start -n io.github.jcribeiro82.kideo/com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity \
 *     --es kids_demo &lt;screen&gt; [--ei kids_demo_exercise 0..5] [--es kids_demo_name Name] [--es kids_demo_hero Hero]
 * </pre>
 * Screens: home, pausa (break; kids_demo_exercise picks the exercise), desafio-&lt;category&gt; (count, fingers, domino,
 * numbers, more, letters, colours, shapes, animals, shadows, sizes), album, adeus (daily limit), adeus-noite (bedtime),
 * bloqueado (blocked video), pais (parent settings), loading (the hero loader + balloons, no video).
 * First-run dialogs are not shown while a demo runs.
 * The demo names live in memory only (the real names are untouched).
 */
public final class KidsDemo {
    public static final String EXTRA = "kids_demo";
    private static boolean sActive;
    @Nullable
    private static String sChildName;
    @Nullable
    private static String sHeroName;
    @Nullable
    private static String sQuizCategory;
    private static int sExercise = -1;
    @Nullable
    private static Boolean sBedtime;

    /**
     * Handled from the splash intent chain
     * @return true if it was a demo intent
     */
    public static boolean handle(Context context, @Nullable Intent intent) {
        String screen = intent != null ? intent.getStringExtra(EXTRA) : null;
        boolean debuggable = (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (screen == null || !debuggable || !KidsManager.isKidsUiEnabled()) {
            return false;
        }
        sActive = true;
        sChildName = intent.getStringExtra("kids_demo_name");
        sHeroName = intent.getStringExtra("kids_demo_hero");
        sExercise = intent.getIntExtra("kids_demo_exercise", -1);
        sQuizCategory = null;
        sBedtime = null;
        KidsPerf.log("demo: %s", screen);
        Context app = context.getApplicationContext();
        if (screen.startsWith("desafio-")) {
            sQuizCategory = screen.substring("desafio-".length());
            com.liskovsoft.smartyoutubetv2.common.kids.quiz.KidsQuiz.showDemo(context);
        } else if ("pausa".equals(screen)) {
            start(context, KidsTimeActivity.MODE_BREAK);
        } else if ("adeus".equals(screen) || "adeus-noite".equals(screen)) {
            sBedtime = "adeus-noite".equals(screen);
            start(context, KidsTimeActivity.MODE_LIMIT);
        } else if ("bloqueado".equals(screen)) {
            start(context, KidsTimeActivity.MODE_BLOCKED);
        } else if ("album".equals(screen)) {
            com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsStickers.openAlbum(context);
        } else if ("loading".equals(screen)) {
            com.liskovsoft.smartyoutubetv2.common.utils.Utils.postDelayed(() -> {
                com.liskovsoft.smartyoutubetv2.common.app.views.BrowseView view =
                        com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter.instance(app).getView();
                if (view != null) {
                    view.showProgressBar(true); // stays until the next Home load
                }
            }, 3_000);
            return false; // the Home opens below
        } else if ("pais".equals(screen)) {
            com.liskovsoft.smartyoutubetv2.common.utils.Utils.postDelayed(() ->
                    com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.KidsSettingsPresenter.instance(app).showForDemo(), 2_500);
            return false; // the Home opens below
        } else { // home
            return false;
        }
        return true;
    }

    private static void start(Context context, int mode) {
        Intent intent = new Intent(context, KidsTimeActivity.class);
        intent.putExtra(KidsTimeActivity.EXTRA_MODE, mode);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    public static boolean isActive() {
        return sActive;
    }

    @Nullable
    public static String childName() {
        return sActive ? sChildName : null;
    }

    @Nullable
    public static String heroName() {
        return sActive ? sHeroName : null;
    }

    @Nullable
    public static String quizCategory() {
        return sActive ? sQuizCategory : null;
    }

    public static int exercise() {
        return sActive ? sExercise : -1;
    }

    @Nullable
    public static Boolean bedtime() {
        return sActive ? sBedtime : null;
    }
}
