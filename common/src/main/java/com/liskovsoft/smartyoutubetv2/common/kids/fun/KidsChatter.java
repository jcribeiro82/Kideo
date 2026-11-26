package com.liskovsoft.smartyoutubetv2.common.kids.fun;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsManager;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf;
import com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroRig;
import com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroView;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsScript;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsVoice;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * SmartTubeKids: the hero talks more, but never annoyingly.
 * <ul>
 *     <li><b>Greeting</b> (first Home of the app start): 2-4 short sentences chosen by time of day, weekend and first
 *     time today vs. coming back; each sentence is its own clip and starts its own movement (wave -> point at the rows
 *     -> cheer).</li>
 *     <li><b>Chatter</b> on the Home only (never during a video): coming back after a video, idle for 45 s, a new
 *     sticker, fun facts and encouragement. At most once per few minutes (parent level), never the same line twice in
 *     a day.</li>
 *     <li>The hero slides in from the bottom corner (full body, ~30% of the screen), acts while speaking, slides away.</li>
 * </ul>
 * Parent level "O herói fala": Só o essencial (no chatter, short greeting) / Pouco / Normal / Muito.
 */
public final class KidsChatter {
    public static final int LEVEL_ESSENTIAL = 0;
    public static final int LEVEL_LITTLE = 1;
    public static final int LEVEL_NORMAL = 2;
    public static final int LEVEL_LOTS = 3;
    private static final long IDLE_MS = 45_000;
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static final Random sRandom = new Random();
    @Nullable
    private static java.lang.ref.WeakReference<Activity> sHome;
    @Nullable
    private static KidsVoice sVoice;
    @Nullable
    private static KidsScript sScript;
    @Nullable
    private static View sHeroView;
    private static long sLastChatterMs = -1;
    private static boolean sPendingSticker;
    private static boolean sGreetingDone;
    private static boolean sFromVideo;

    /**
     * The player was on screen (the next Home is a "coming back from a video")
     */
    public static void onPlayerShown() {
        sFromVideo = true;
    }

    public static boolean consumeFromVideo() {
        boolean fromVideo = sFromVideo;
        sFromVideo = false;
        return fromVideo;
    }
    private static final Runnable sIdle = () -> chatter(Moment.IDLE);

    private enum Moment { AFTER_VIDEO, IDLE, STICKER }

    /**
     * One sentence: clip key, text (for the Android voice fallback, {name}/{hero}), movement when it starts
     */
    private static final class Line {
        final String key;
        final String text;
        final int action;

        Line(String key, String text, int action) {
            this.key = key;
            this.text = text;
            this.action = action;
        }
    }

    private static final int WAVE = KidsHeroRig.WAVE_BYE;
    private static final int POINT = KidsHeroRig.POINT;
    private static final int CHEER = KidsHeroRig.CHEER;
    private static final int SHRUG = KidsHeroRig.SHRUG;

    // Greeting pieces (tools/voice/phrases.txt, keys g_*)
    private static final Line G_MORNING = new Line("g_bomdia", "Bom dia, {name}!", WAVE);
    private static final Line G_AFTERNOON = new Line("g_boatarde", "Boa tarde, {name}!", WAVE);
    private static final Line G_EVENING = new Line("g_boanoite", "Boa noite, {name}!", WAVE);
    private static final Line G_HELLO = new Line("g_ola", "Olá, {name}!", WAVE);
    private static final Line G_I_AM = new Line("g_eu_sou", "Eu sou o {hero}!", WAVE);
    private static final Line G_BACK = new Line("g_voltaste", "Voltaste, {name}! Que bom!", WAVE);
    private static final Line G_GLAD = new Line("g_que_bom", "Que bom ver-te!", WAVE);
    private static final Line[] G_MIDDLE = {
            new Line("g_hoje_vamos", "Hoje vamos ver vídeos, contar e saltar!", POINT),
            new Line("g_escolhe", "Escolhe um vídeo e vamos lá!", POINT),
            new Line("g_tantos_videos", "Olha quantos vídeos para ti!", POINT)};
    private static final Line G_EVENING_MIDDLE = new Line("g_calminho", "Vamos ver um vídeo calminho?", POINT);
    private static final Line G_WEEKEND = new Line("g_fim_semana", "É fim de semana! Iupi!", CHEER);
    private static final Line[] G_END = {
            new Line("g_pronto", "Estás pronto, {name}?", CHEER),
            new Line("g_vamos_la", "Vamos lá!", CHEER)};

    // Chatter (keys c_*)
    private static final Line[] AFTER_VIDEO = {
            new Line("c_gostaste", "Gostaste? Eu também!", CHEER),
            new Line("c_preferido", "Esse é dos meus preferidos!", CHEER),
            new Line("c_que_giro", "Que giro! Queres ver outro?", POINT),
            new Line("c_bem_visto", "Bem visto, {name}!", CHEER),
            new Line("c_mais_um", "Mais um? Escolhe tu!", POINT),
            new Line("c_adorei", "Adorei esse vídeo!", CHEER)};
    private static final Line[] IDLE = {
            new Line("c_escolhe_video", "Escolhe um vídeo, {name}!", POINT),
            new Line("c_a_espera", "Estou à espera! Qual vai ser?", SHRUG),
            new Line("c_toca_num", "Toca num vídeo para começar!", POINT),
            new Line("c_olha_linhas", "Olha quantos vídeos! Escolhe um!", POINT),
            new Line("c_facto_ovelha", "Sabias que as ovelhas dizem mé?", SHRUG),
            new Line("c_facto_vaca", "Sabias que as vacas dizem muuu?", SHRUG),
            new Line("c_facto_sol", "Sabias que o Sol é uma estrela?", SHRUG),
            new Line("c_facto_polvo", "Sabias que o polvo tem oito braços?", SHRUG),
            new Line("c_facto_girafa", "Sabias que a girafa tem um pescoço muito comprido?", SHRUG),
            new Line("c_facto_abelhas", "Sabias que as abelhas fazem mel?", SHRUG),
            new Line("c_facto_arco_iris", "Sabias que o arco-íris tem sete cores?", SHRUG),
            new Line("c_facto_gatos", "Sabias que os gatos dormem muitas horas?", SHRUG),
            new Line("c_es_fixe", "És mesmo fixe, {name}!", CHEER),
            new Line("c_dia_fantastico", "Hoje está a ser um dia fantástico!", CHEER),
            new Line("c_saltar_juntos", "Depois vamos saltar juntos!", CHEER),
            new Line("c_gosto_brincar", "Gosto muito de brincar contigo!", WAVE),
            new Line("c_super", "Tu és super, {name}!", CHEER)};
    private static final Line[] STICKER = {
            new Line("c_autocolante", "Ganhaste um autocolante! Vai ver o teu álbum!", POINT),
            new Line("c_album_bonito", "O teu álbum está a ficar tão bonito!", CHEER)};

    private KidsChatter() {
    }

    public static int getLevel(Context context) {
        return KidsData.instance(context).getHeroTalkLevel();
    }

    /**
     * @return false if the short classic greeting should be used ("Só o essencial")
     */
    public static boolean greet(Activity home) {
        Context context = home.getApplicationContext();
        if (getLevel(context) == LEVEL_ESSENTIAL || sGreetingDone) {
            return false;
        }
        sGreetingDone = true;
        sHome = new java.lang.ref.WeakReference<>(home);

        KidsData data = KidsData.instance(context);
        boolean firstToday = data.takeFirstToday("greeting");
        Calendar now = Calendar.getInstance();
        int hour = now.get(Calendar.HOUR_OF_DAY);
        int weekday = now.get(Calendar.DAY_OF_WEEK);
        boolean weekend = weekday == Calendar.SATURDAY || weekday == Calendar.SUNDAY;
        boolean evening = hour >= 20 || hour < 6;

        List<Line> lines = new ArrayList<>();
        if (firstToday) {
            lines.add(hour >= 6 && hour < 12 ? G_MORNING : hour >= 12 && hour < 20 ? G_AFTERNOON : G_EVENING);
            lines.add(sRandom.nextBoolean() ? G_I_AM : G_GLAD);
            lines.add(evening ? G_EVENING_MIDDLE : G_MIDDLE[sRandom.nextInt(G_MIDDLE.length)]);
            lines.add(weekend && !evening ? G_WEEKEND : G_END[sRandom.nextInt(G_END.length)]);
        } else {
            lines.add(sRandom.nextBoolean() ? G_BACK : G_HELLO);
            lines.add(evening ? G_EVENING_MIDDLE : G_MIDDLE[sRandom.nextInt(G_MIDDLE.length)]);
            lines.add(G_END[1]);
        }
        KidsSectionIcons.quietFor(12_000); // the row names wait for the greeting
        perform(home, lines, 0.42f);
        return true;
    }

    /**
     * The Home is on screen again
     * @param fromVideo coming back from the player
     */
    public static void onHomeResumed(Activity home, boolean fromVideo) {
        sHome = new java.lang.ref.WeakReference<>(home);
        onUserActivity();
        if (sPendingSticker) {
            sPendingSticker = false;
            sHandler.postDelayed(() -> chatter(Moment.STICKER), 1_500);
        } else if (fromVideo) {
            sHandler.postDelayed(() -> chatter(Moment.AFTER_VIDEO), 2_800); // after "Escolhe outro vídeo!"
        }
    }

    public static void onHomePaused() {
        sHandler.removeCallbacks(sIdle);
        stop();
        sHome = null;
    }

    /**
     * The child did something on the Home (moved to a row, tapped): the idle timer starts again
     */
    public static void onUserActivity() {
        sHandler.removeCallbacks(sIdle);
        sHandler.postDelayed(sIdle, IDLE_MS);
    }

    /**
     * A sticker was earned (in the challenge screen): mentioned on the next Home
     */
    public static void onStickerEarned() {
        sPendingSticker = true;
    }

    private static void chatter(Moment moment) {
        Activity home = sHome != null ? sHome.get() : null;
        if (home == null || home.isFinishing() || sHeroView != null) {
            return;
        }
        Context context = home.getApplicationContext();
        KidsData data = KidsData.instance(context);
        int level = data.getHeroTalkLevel();
        if (level == LEVEL_ESSENTIAL || !data.isSpeechEnabled() || !data.isKidsBuild()) {
            return;
        }
        long gap = level == LEVEL_LITTLE ? 12 * 60_000L : level == LEVEL_LOTS ? 3 * 60_000L : 6 * 60_000L;
        long now = SystemClock.elapsedRealtime();
        if (sLastChatterMs >= 0 && now - sLastChatterMs < gap && moment != Moment.STICKER) {
            return;
        }
        Line[] pool = moment == Moment.AFTER_VIDEO ? AFTER_VIDEO : moment == Moment.STICKER ? STICKER : IDLE;
        Line line = pickUnused(data, pool);
        if (line == null) {
            return;
        }
        sLastChatterMs = now;
        KidsPerf.log("hero chatter: %s (%s)", line.key, moment);
        List<Line> lines = new ArrayList<>();
        lines.add(line);
        perform(home, lines, 0.30f);
    }

    /**
     * A line not said yet today (the used keys are kept per day)
     */
    @Nullable
    private static Line pickUnused(KidsData data, Line[] pool) {
        List<Line> candidates = new ArrayList<>();
        for (Line line : pool) {
            if (!data.isChatterUsedToday(line.key)) {
                candidates.add(line);
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }
        Collections.shuffle(candidates, sRandom);
        Line line = candidates.get(0);
        data.markChatterUsedToday(line.key);
        return line;
    }

    /**
     * The hero slides in from the bottom-right corner, says the lines (each with its movement) and slides away
     */
    private static void perform(Activity activity, List<Line> lines, float figureFraction) {
        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof ViewGroup) || content.getHeight() == 0) {
            return;
        }
        ViewGroup root = (ViewGroup) content;
        stop();

        // The view is a bit taller than the figure (the figure is ~73% of the view height)
        int height = (int) (root.getHeight() * figureFraction / 0.73f);
        int width = (int) (height * 0.75f);
        KidsHeroView hero = new KidsHeroView(activity);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, height, Gravity.BOTTOM | Gravity.END);
        params.rightMargin = (int) (root.getWidth() * 0.02f);
        root.addView(hero, params);
        hero.setTranslationY(height);
        hero.animate().translationY(0).setDuration(350).start();
        sHeroView = hero;

        if (sVoice == null) {
            sVoice = new KidsVoice(activity);
        }
        KidsScript script = new KidsScript(sVoice, hero);
        script.pause(350);
        for (Line line : lines) {
            String text = KidsManager.withName(activity, line.text);
            script.say(text, line.key, () -> {
                if (line.action == POINT) {
                    pointAtRows(hero, root);
                } else {
                    hero.play(line.action);
                }
            }, 900);
        }
        script.onFinished(() -> hide(hero, root));
        sScript = script;
        script.start();
    }

    private static void pointAtRows(KidsHeroView hero, ViewGroup root) {
        // the rows are to the left of the hero, around the middle of the screen
        hero.pointAt(root, root.getWidth() * 0.35f, root.getHeight() * 0.45f);
    }

    private static void hide(View hero, ViewGroup root) {
        hero.animate().translationY(hero.getHeight()).setDuration(350).withEndAction(() -> {
            root.removeView(hero);
            if (sHeroView == hero) {
                sHeroView = null;
            }
        }).start();
    }

    private static void stop() {
        if (sScript != null) {
            sScript.cancel();
            sScript = null;
        }
        if (sHeroView != null && sHeroView.getParent() instanceof ViewGroup) {
            ((ViewGroup) sHeroView.getParent()).removeView(sHeroView);
        }
        sHeroView = null;
    }
}
