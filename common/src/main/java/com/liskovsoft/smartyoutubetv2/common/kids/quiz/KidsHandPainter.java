package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

/**
 * Counting hands for the fingers challenge, in plain Java (drawn by {@link KidsHandView} on Android and by
 * tools/hero_snapshots/FingerSheet.java on a desktop, same code).<br/>
 * A friendly cartoon open hand, palm facing the child: white glove with a dark outline and a soft shadow. The five
 * fingers are separate rounded fingers with gaps, always in the same order from the left: thumb, index, middle, ring,
 * little. Raised fingers are long; lowered ones are folded down onto the palm (short, with a knuckle bump). 6-10: two
 * hands side by side (the left one shows 5).
 */
public final class KidsHandPainter {
    public static final int GLOVE = 0xFFFFFFFF;
    public static final int OUTLINE = 0xFF263238;
    public static final int CREASE = 0xFFB0BEC5;
    public static final int SHADOW = 0x33000000;
    public static final int CUFF = 0xFF1E5BC6;
    /** Design box of one hand */
    public static final float BOX_W = 100;
    public static final float BOX_H = 130;
    private static final float LINE = 2.8f; // outline width (design units)

    public interface Pen {
        /** Round-capped thick line */
        void capsule(float x1, float y1, float x2, float y2, float width, int color);

        void roundRect(float left, float top, float right, float bottom, float radius, int color);
    }

    private KidsHandPainter() {
    }

    /**
     * Draws N fingers (0-10) centred in the area (width x height, origin top-left)
     */
    public static void paint(Pen pen, float width, float height, int fingers, Transform transform) {
        fingers = Math.max(0, Math.min(10, fingers));
        int hands = fingers > 5 ? 2 : 1;
        float gap = 0.12f; // between two hands, in hand widths
        float totalW = BOX_W * (hands + (hands - 1) * gap);
        float scale = Math.min(width / totalW, height / BOX_H);
        float left = (width - totalW * scale) / 2;
        float top = (height - BOX_H * scale) / 2;
        for (int i = 0; i < hands; i++) {
            int count = hands == 1 ? fingers : (i == 0 ? 5 : fingers - 5);
            transform.set(left + i * BOX_W * (1 + gap) * scale, top, scale);
            paintHand(transform.wrap(pen), count);
        }
    }

    /**
     * Maps design units to pixels
     */
    public static final class Transform {
        float dx;
        float dy;
        float s;

        void set(float dx, float dy, float s) {
            this.dx = dx;
            this.dy = dy;
            this.s = s;
        }

        Pen wrap(Pen pen) {
            return new Pen() {
                @Override
                public void capsule(float x1, float y1, float x2, float y2, float width, int color) {
                    pen.capsule(dx + x1 * s, dy + y1 * s, dx + x2 * s, dy + y2 * s, width * s, color);
                }

                @Override
                public void roundRect(float l, float t, float r, float b, float radius, int color) {
                    pen.roundRect(dx + l * s, dy + t * s, dx + r * s, dy + b * s, radius * s, color);
                }
            };
        }
    }

    // Fingers left to right after the thumb: base x, top y when raised, width, tip x (fanned out: real gaps)
    private static final float[][] FINGERS = {{38, 13, 10, 29}, {52, 5, 10.5f, 51}, {66, 11, 10, 72}, {79, 27, 9, 90}};
    private static final float PALM_L = 29;
    private static final float PALM_R = 90;
    private static final float PALM_T = 52;
    private static final float PALM_B = 106;
    private static final float FINGER_BASE = 60;

    private static void paintHand(Pen pen, int count) {
        boolean thumb = count >= 1;
        boolean[] raised = new boolean[4];
        for (int f = 0; f < 4; f++) {
            raised[f] = count >= f + 2;
        }

        // 1. Soft shadow: the silhouette, offset and translucent
        silhouette(pen, thumb, raised, 0, SHADOW, 4.5f, 5);
        // 2. Outline of the hand silhouette (palm, cuff, raised fingers, raised thumb), then its white fill
        silhouette(pen, thumb, raised, LINE * 2, OUTLINE, 0, 0);
        silhouette(pen, thumb, raised, 0, GLOVE, 0, 0);
        // Glove details: three short lines on the back of the hand would face away, so only the cuff band
        pen.roundRect(37, 112, 83, 122, 4, CUFF);

        // 3. Lowered fingers: folded down on the palm, each a separate short finger with its own outline (knuckle bump
        //    at the top), so a missing finger is obvious
        for (int f = 0; f < 4; f++) {
            if (!raised[f]) {
                float x = FINGERS[f][0];
                float w = FINGERS[f][2];
                pen.capsule(x, PALM_T + 2, x, PALM_T + 16, w + LINE * 2, OUTLINE);
                pen.capsule(x, PALM_T + 2, x, PALM_T + 16, w, GLOVE);
                pen.capsule(x - w * 0.28f, PALM_T + 12, x + w * 0.28f, PALM_T + 12, 1.6f, CREASE); // fold line
            }
        }
        // Folded thumb: across the palm, under the folded fingers
        if (!thumb) {
            pen.capsule(38, 92, 58, 76, 13 + LINE * 2, OUTLINE);
            pen.capsule(38, 92, 58, 76, 13, GLOVE);
        }

        // 4. Palm lines (light), so it reads as the inside of the hand
        pen.capsule(42, 86, 70, 80, 1.6f, CREASE);
        pen.capsule(48, 96, 74, 90, 1.6f, CREASE);
        // Finger joints on raised fingers
        for (int f = 0; f < 4; f++) {
            if (raised[f]) {
                float baseX = FINGERS[f][0];
                float top = FINGERS[f][1];
                float w = FINGERS[f][2];
                float tipX = FINGERS[f][3];
                float t = 0.45f; // joint, from the tip
                float x = tipX + (baseX - tipX) * t;
                float joint = top + (FINGER_BASE + 8 - top) * t;
                pen.capsule(x - w * 0.25f, joint, x + w * 0.25f, joint, 1.4f, CREASE);
            }
        }
    }

    /**
     * The hand's outer shape (grown by 'grow' for the outline pass)
     */
    private static void silhouette(Pen pen, boolean thumb, boolean[] raised, float grow, int color, float ox, float oy) {
        float g = grow / 2;
        // Cuff
        pen.roundRect(35 - g + ox, 100 - g + oy, 85 + g + ox, 124 + g + oy, 6 + g, color);
        // Palm
        pen.roundRect(PALM_L - g + ox, PALM_T - g + oy, PALM_R + g + ox, PALM_B + g + oy, 18 + g, color);
        // Raised fingers: from inside the palm up to their tips
        for (int f = 0; f < 4; f++) {
            if (raised[f]) {
                float top = FINGERS[f][1] + FINGERS[f][2] / 2;
                pen.capsule(FINGERS[f][3] + ox, top + oy, FINGERS[f][0] + ox, FINGER_BASE + 8 + oy, FINGERS[f][2] + grow, color);
            }
        }
        // Raised thumb: out to the left side, clearly apart from the index finger
        if (thumb) {
            pen.capsule(34 + ox, 94 + oy, 10 + ox, 62 + oy, 14 + grow, color);
        }
    }
}
