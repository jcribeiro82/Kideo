package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;

/**
 * SmartTubeKids "Desafio antes do próximo vídeo": a short learning question before some videos start.<br/>
 * Frequency: every N videos, or only before autoplay/next videos. Never blocks: after 3 tries the answer is shown
 * and the video starts. Going back from the question cancels the video.
 */
public final class KidsQuiz {
    private static int sVideoCount;
    private static boolean sBypass;
    @Nullable
    private static Runnable sPending;

    private KidsQuiz() {
    }

    /**
     * @param autoplay true for autoplay / next / previous inside the player
     * @param onPass what to run after the question (usually starts the same video again)
     * @return true if a question is shown (the caller must not start the video now)
     */
    public static boolean intercept(@Nullable Context context, boolean autoplay, Runnable onPass) {
        if (sBypass) { // the video that follows a question
            sBypass = false;
            return false;
        }

        if (context == null) {
            return false;
        }

        KidsData data = KidsData.instance(context);

        if (!data.isKidsBuild() || !data.isFilterActive() || !data.isQuizEnabled()) {
            return false;
        }

        sVideoCount++; // 'Vídeos hoje' is counted on the first frame (KidsFun)

        int frequency = data.getQuizFrequency();
        boolean ask = frequency == KidsData.QUIZ_ONLY_AUTOPLAY ? autoplay : sVideoCount % Math.max(1, frequency) == 0;

        if (!ask) {
            return false;
        }

        sPending = onPass;
        Intent intent = new Intent(context, KidsQuizActivity.class);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }

        try {
            context.startActivity(intent);
        } catch (Exception e) { // not declared (non kids build) etc
            sPending = null;
            return false;
        }

        return true;
    }

    /**
     * Called by the question screen
     */
    static void onFinished(boolean passed) {
        Runnable pending = sPending;
        sPending = null;

        if (passed && pending != null) {
            sBypass = true;
            pending.run();
        }
    }
}
