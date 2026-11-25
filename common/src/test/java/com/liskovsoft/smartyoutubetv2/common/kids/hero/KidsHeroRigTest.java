package com.liskovsoft.smartyoutubetv2.common.kids.hero;

import org.junit.Test;

import static org.junit.Assert.assertTrue;

/**
 * Checks the exercise poses (hands up, hands on the feet, feet off the ground...).
 * Snapshots of the real painter: tools/hero_snapshots/HeroSnapshots.java (plain JDK, AWT).
 */
public class KidsHeroRigTest {
    private static final int[] ACTIONS = {KidsHeroRig.IDLE, KidsHeroRig.STRETCH_UP, KidsHeroRig.JUMP, KidsHeroRig.TOUCH_TOES,
            KidsHeroRig.TURN, KidsHeroRig.CLAP, KidsHeroRig.SHAKE_ARMS, KidsHeroRig.MARCH, KidsHeroRig.WAVE_BYE,
            KidsHeroRig.YAWN, KidsHeroRig.SHRUG, KidsHeroRig.POINT, KidsHeroRig.CHEER, KidsHeroRig.SHAKE_HEAD};
    private static final String[] NAMES = {"idle", "stretch_up", "jump", "touch_toes", "turn", "clap", "shake_arms",
            "march", "wave_bye", "yawn", "shrug", "point", "cheer", "shake_head"};

    private static KidsHeroRig.Joints at(int action, float t) {
        return KidsHeroRig.solve(KidsHeroRig.pose(action, t, 40, -90));
    }

    @Test
    public void stretchUpRaisesBothHandsAboveTheHead() {
        KidsHeroRig.Joints j = at(KidsHeroRig.STRETCH_UP, 2);
        assertTrue(j.handL[1] < j.head[1] - 5);
        assertTrue(j.handR[1] < j.head[1] - 5);
    }

    @Test
    public void touchToesBringsTheHandsToTheFeet() {
        KidsHeroRig.Joints j = at(KidsHeroRig.TOUCH_TOES, 1.5f);
        assertTrue("left hand y " + j.handL[1] + " ankle " + j.ankleL[1], Math.abs(j.handL[1] - j.ankleL[1]) < 8);
        assertTrue(Math.abs(j.handR[1] - j.ankleR[1]) < 8);
        assertTrue(Math.abs(j.handL[0] - j.ankleL[0]) < 9);
        assertTrue(Math.abs(j.handR[0] - j.ankleR[0]) < 9);
        assertTrue(j.side); // side profile: the legs stay visible
    }

    @Test
    public void jumpLiftsTheFeetOffTheGround() {
        KidsHeroRig.Joints j = at(KidsHeroRig.JUMP, 0.4f);
        assertTrue(j.ankleL[1] < -15 && j.ankleR[1] < -15);
        assertTrue(j.lift > 15);
    }

    @Test
    public void clapBringsTheHandsTogether() {
        KidsHeroRig.Joints j = at(KidsHeroRig.CLAP, KidsHeroRig.CLAP_PERIOD_SEC / 2);
        assertTrue(Math.hypot(j.handL[0] - j.handR[0], j.handL[1] - j.handR[1]) < 9);
        assertTrue(KidsHeroRig.clapCount(0.36f) == 1 && KidsHeroRig.clapCount(0.1f) == 0);
    }

    @Test
    public void turnShowsTheBack() {
        assertTrue(at(KidsHeroRig.TURN, 1).isBack());
        assertTrue(!at(KidsHeroRig.TURN, 2.5f).isBack());
    }

    @Test
    public void everyPoseFitsTheViewport() {
        for (int action : ACTIONS) {
            for (float t = 0; t < 4; t += 0.05f) {
                KidsHeroRig.Joints j = at(action, t);
                float[][] points = {j.head, j.handL, j.handR, j.ankleL, j.ankleR, j.elbowL, j.elbowR, j.kneeL, j.kneeR};
                for (float[] p : points) {
                    float margin = p == j.head ? KidsHeroRig.HEAD_R + 1.5f : 6; // head radius, glove/boot size
                    assertTrue("action " + action + " t " + t, p[0] - margin > -KidsHeroPainter.VIEW_HALF_W
                            && p[0] + margin < KidsHeroPainter.VIEW_HALF_W);
                    assertTrue("action " + action + " t " + t + " y " + p[1],
                            p[1] - margin > KidsHeroPainter.VIEW_TOP && p[1] < KidsHeroPainter.VIEW_BOTTOM);
                }
            }
        }
    }
}
