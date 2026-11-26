package com.liskovsoft.smartyoutubetv2.common.kids.hero;

/**
 * SmartTubeKids: draws the ORIGINAL boy hero (brown hair, blue band mask with round eyes, yellow star, blue suit,
 * red cape, red gloves and boots) from solved {@link KidsHeroRig.Joints}, full body, standing on a ground line with a
 * shadow. Plain Java: the drawing goes through {@link Pen} (Android Canvas on the device, AWT in the snapshot test).
 * Also draws the action pictograms (a simple stick figure in the key pose + arrows), no text needed.
 */
public final class KidsHeroPainter {
    /**
     * Viewport (units) that always contains the whole figure: arms up, jumps, bends
     */
    public static final float VIEW_TOP = -132;
    public static final float VIEW_BOTTOM = 8;
    public static final float VIEW_HALF_W = 50;
    private static int SUIT = 0xFF1E5BC6;
    private static final int OUTLINE = 0xFF0B2A66;
    private static int RED = 0xFFD32F2F;
    private static final int RED_DARK = 0xFF8E1B1B;
    private static final int SKIN = 0xFFFFCC99;
    private static final int HAIR = 0xFF6D4C41;
    private static int MASK = 0xFF1565C0;
    private static int YELLOW = 0xFFFFD54F;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int INK = 0xFF1A1A1A;

    /**
     * Minimal drawing surface, in hero units
     */
    public interface Pen {
        void line(float x1, float y1, float x2, float y2, float width, int color); // round caps

        void circle(float cx, float cy, float r, int color);

        void ring(float cx, float cy, float r, float width, int color);

        void oval(float left, float top, float right, float bottom, int color);

        void poly(float[] xy, int color);

        void arc(float left, float top, float right, float bottom, float startDeg, float sweepDeg, float width, int color);
    }

    private KidsHeroPainter() {
    }

    /**
     * Hero pack palette: primary = suit and mask, secondary = cape, gloves and boots, accent = star.
     * null keeps the original colours.
     */
    public static void setPalette(@androidx.annotation.Nullable Integer primary, @androidx.annotation.Nullable Integer secondary,
                                  @androidx.annotation.Nullable Integer accent) {
        SUIT = primary != null ? primary : 0xFF1E5BC6;
        MASK = primary != null ? primary : 0xFF1565C0;
        RED = secondary != null ? secondary : 0xFFD32F2F;
        YELLOW = accent != null ? accent : 0xFFFFD54F;
    }

    public static void paint(KidsHeroRig.Joints j, Pen pen) {
        // Ground line and shadow (the shadow shrinks while jumping, so the jump reads clearly)
        pen.line(j.rootX - 46, 0.6f, j.rootX + 46, 0.6f, 1.2f, 0x66FFFFFF);
        float shadow = 1 - Math.min(0.6f, j.lift / 40f);
        pen.oval(j.rootX - 22 * shadow, -2.2f * shadow, j.rootX + 22 * shadow, 2.2f * shadow, 0x55000000);

        if (j.side) {
            paintSide(j, pen);
            return;
        }

        if (!j.isBack()) {
            cape(j, pen);
        }
        legs(j, pen);
        torso(j, pen);
        if (j.isBack()) {
            arms(j, pen);
            head(j, pen);
            cape(j, pen); // the cape covers the back
        } else {
            head(j, pen);
            arms(j, pen); // after the head: hands over the mouth, hands up beside the head, hands on the feet
        }
    }

    private static void cape(KidsHeroRig.Joints j, Pen pen) {
        float kneeY = Math.max(j.kneeL[1], j.kneeR[1]);
        float top = Math.min(j.shoulderL[1], j.shoulderR[1]);
        float bottom = Math.max(top + 8, kneeY + 6);
        float halfW = 19 * Math.abs(j.turnCos) + 4;
        float swing = j.capeSwing;
        float[] xy = {
                j.shoulderL[0] - 1, top - 1,
                j.shoulderR[0] + 1, top - 1,
                j.pelvis[0] + halfW + swing, bottom,
                j.pelvis[0] - halfW + swing, bottom};
        pen.poly(xy, RED);
        pen.line(xy[4], xy[5], xy[6], xy[7], 2, RED_DARK);
    }

    private static void legs(KidsHeroRig.Joints j, Pen pen) {
        leg(j.hipL, j.kneeL, j.ankleL, -1, pen);
        leg(j.hipR, j.kneeR, j.ankleR, 1, pen);
    }

    private static void leg(float[] hip, float[] knee, float[] ankle, int side, Pen pen) {
        pen.line(hip[0], hip[1], knee[0], knee[1], 10.5f, OUTLINE);
        pen.line(knee[0], knee[1], ankle[0], ankle[1], 10.5f, OUTLINE);
        pen.line(hip[0], hip[1], knee[0], knee[1], 8.5f, SUIT);
        pen.line(knee[0], knee[1], ankle[0], ankle[1], 8.5f, SUIT);
        // Boot: lower shin + foot
        float bx = ankle[0] + (knee[0] - ankle[0]) * 0.38f;
        float by = ankle[1] + (knee[1] - ankle[1]) * 0.38f;
        pen.line(ankle[0], ankle[1], bx, by, 9.5f, RED);
        pen.oval(ankle[0] - 5 + side * 2.5f, ankle[1] - 1.5f, ankle[0] + 5 + side * 2.5f, ankle[1] + 3.2f, RED);
    }

    private static void torso(KidsHeroRig.Joints j, Pen pen) {
        float w = Math.abs(j.turnCos);
        float[] body = {
                j.shoulderL[0] - 2 * w, j.shoulderL[1] - 1,
                j.shoulderR[0] + 2 * w, j.shoulderR[1] - 1,
                j.hipR[0] + 3 * w, j.hipR[1] + 2,
                j.hipL[0] - 3 * w, j.hipL[1] + 2};
        float[] outline = {
                body[0] - 1.2f, body[1] - 1.2f, body[2] + 1.2f, body[3] - 1.2f,
                body[4] + 1.2f, body[5] + 1.2f, body[6] - 1.2f, body[7] + 1.2f};
        pen.poly(outline, OUTLINE);
        pen.poly(body, SUIT);
        // Belt
        pen.line(j.hipL[0] - 2 * w, j.pelvis[1] - 1, j.hipR[0] + 2 * w, j.pelvis[1] - 1, 3, RED);
        // Star on the chest (front only, torso upright enough to see it)
        if (!j.isBack() && j.bendDeg < 70) {
            float cx = j.neck[0] + (j.pelvis[0] - j.neck[0]) * 0.38f;
            float cy = j.neck[1] + (j.pelvis[1] - j.neck[1]) * 0.38f;
            float r = 5.5f * Math.max(0.35f, (float) Math.cos(Math.toRadians(j.bendDeg)));
            pen.poly(star(cx, cy, r * w, r), YELLOW);
        }
    }

    private static void arms(KidsHeroRig.Joints j, Pen pen) {
        arm(j.shoulderL, j.elbowL, j.handL, pen);
        arm(j.shoulderR, j.elbowR, j.handR, pen);
    }

    private static void arm(float[] shoulder, float[] elbow, float[] hand, Pen pen) {
        pen.line(shoulder[0], shoulder[1], elbow[0], elbow[1], 9.5f, OUTLINE);
        pen.line(elbow[0], elbow[1], hand[0], hand[1], 9.5f, OUTLINE);
        pen.line(shoulder[0], shoulder[1], elbow[0], elbow[1], 7.5f, SUIT);
        pen.line(elbow[0], elbow[1], hand[0], hand[1], 7.5f, SUIT);
        pen.circle(hand[0], hand[1], 5.3f, OUTLINE); // glove
        pen.circle(hand[0], hand[1], 4.3f, RED);
    }

    private static void head(KidsHeroRig.Joints j, Pen pen) {
        float cx = j.head[0];
        float cy = j.head[1];
        float r = KidsHeroRig.HEAD_R;

        if (!j.isHeadTop()) { // neck
            pen.line(j.neck[0], j.neck[1], cx, cy, 6, SKIN);
        }

        pen.circle(cx, cy, r + 1.2f, OUTLINE);

        if (j.isBack() || j.isHeadTop()) { // back or top of the head: hair, and the mask knot
            pen.circle(cx, cy, r, HAIR);
            pen.line(cx - r, cy + (j.isHeadTop() ? 4 : -1), cx + r, cy + (j.isHeadTop() ? 4 : -1), 5, MASK);
            return;
        }

        pen.circle(cx, cy, r, SKIN);

        double tilt = Math.toRadians(j.headTilt);
        float look = j.look * 3;

        // Hair: top of the head + fringe
        float[] hair = new float[2 * 12];
        for (int i = 0; i < 9; i++) {
            double a = Math.PI + Math.PI * i / 8; // 180..360 degrees = the top half
            float[] q = rot(cx + (float) Math.cos(a) * (r + 0.8f), cy + (float) Math.sin(a) * (r + 0.8f), cx, cy, tilt);
            hair[2 * i] = q[0];
            hair[2 * i + 1] = q[1];
        }
        float[] f1 = rot(cx + 6 + look, cy - 5, cx, cy, tilt);
        float[] f2 = rot(cx + look, cy - 3, cx, cy, tilt);
        float[] f3 = rot(cx - 7 + look, cy - 5, cx, cy, tilt);
        hair[18] = f1[0];
        hair[19] = f1[1];
        hair[20] = f2[0];
        hair[21] = f2[1];
        hair[22] = f3[0];
        hair[23] = f3[1];
        pen.poly(hair, HAIR);

        // Blue band mask across the eyes, tails on the side
        float[] m1 = rot(cx - r - 0.5f, cy - 2.5f, cx, cy, tilt);
        float[] m2 = rot(cx + r + 0.5f, cy - 2.5f, cx, cy, tilt);
        pen.line(m1[0], m1[1], m2[0], m2[1], 7, MASK);
        float[] t0 = rot(cx + r, cy - 2.5f, cx, cy, tilt);
        float[] t1 = rot(cx + r + 6, cy - 6, cx, cy, tilt);
        float[] t2 = rot(cx + r + 5, cy + 2, cx, cy, tilt);
        pen.line(t0[0], t0[1], t1[0], t1[1], 2.5f, MASK);
        pen.line(t0[0], t0[1], t2[0], t2[1], 2.5f, MASK);

        // Round eyes (closed = a line)
        for (int side = -1; side <= 1; side += 2) {
            float[] e = rot(cx + side * 4.8f + look, cy - 2.5f, cx, cy, tilt);
            if (j.eyesClosed > 0.6f) {
                pen.line(e[0] - 2.6f, e[1], e[0] + 2.6f, e[1], 1.3f, INK);
            } else {
                pen.circle(e[0], e[1], 3.3f, WHITE);
                pen.ring(e[0], e[1], 3.3f, 0.7f, INK);
                pen.circle(e[0] + look * 0.4f, e[1] + 0.2f, 1.5f, INK);
            }
        }

        // Mouth
        float[] m = rot(cx + look * 0.8f, cy + 6, cx, cy, tilt);
        switch (j.mouth) {
            case KidsHeroRig.MOUTH_OPEN:
                pen.oval(m[0] - 3, m[1] - 2, m[0] + 3, m[1] + 2.5f, 0xFF7B1F1F);
                break;
            case KidsHeroRig.MOUTH_YAWN:
                pen.oval(m[0] - 3.5f, m[1] - 3.5f, m[0] + 3.5f, m[1] + 4, 0xFF7B1F1F);
                break;
            case KidsHeroRig.MOUTH_O:
                pen.oval(m[0] - 1.5f, m[1] - 1.5f, m[0] + 1.5f, m[1] + 1.5f, 0xFF7B1F1F);
                break;
            default:
                pen.arc(m[0] - 3.5f, m[1] - 4, m[0] + 3.5f, m[1] + 1.5f, 20, 140, 1.3f, INK);
                break;
        }
    }

    /**
     * Side profile, facing right (forward fold): the legs stay visible, the hands reach the toes
     */
    private static void paintSide(KidsHeroRig.Joints j, Pen pen) {
        float dirX = (float) Math.sin(j.bendRad); // along the torso, towards the head
        float dirY = (float) -Math.cos(j.bendRad);
        float faceX = -dirY; // the face looks along the torso direction turned 90 degrees (right when upright)
        float faceY = dirX;
        float backX = -faceX;
        float backY = -faceY;

        // Cape: along the back, hanging down
        float[] cape = {
                j.neck[0] + backX * 4, j.neck[1] + backY * 4,
                j.neck[0] + backX * 9, j.neck[1] + backY * 9,
                j.pelvis[0] + backX * 10 - 3, j.pelvis[1] + backY * 10 + 16,
                j.pelvis[0] + backX * 3, j.pelvis[1] + backY * 3};
        pen.poly(cape, RED);

        // Back arm and leg, the body, then the front leg and arm
        arm(j.shoulderL, j.elbowL, j.handL, pen);
        leg(j.hipL, j.kneeL, j.ankleL, 1, pen);
        pen.line(j.pelvis[0], j.pelvis[1], j.neck[0], j.neck[1], 19, OUTLINE);
        pen.line(j.pelvis[0], j.pelvis[1], j.neck[0], j.neck[1], 16.5f, SUIT);
        pen.circle(j.pelvis[0], j.pelvis[1], 3, RED); // belt buckle
        leg(j.hipR, j.kneeR, j.ankleR, 1, pen);

        // Head in profile
        float cx = j.head[0];
        float cy = j.head[1];
        float r = KidsHeroRig.HEAD_R;
        pen.line(j.neck[0], j.neck[1], cx, cy, 6, SKIN);
        pen.circle(cx, cy, r + 1.2f, OUTLINE);
        pen.circle(cx, cy, r, SKIN);
        float[] hair = new float[2 * 13];
        double away = Math.atan2(backY + dirY * 0.6, backX + dirX * 0.6); // the back and the top of the head
        for (int i = 0; i <= 12; i++) {
            double a = away - Math.PI * 0.6 + Math.PI * 1.2 * i / 12;
            hair[2 * i] = cx + (float) Math.cos(a) * (r + 0.8f);
            hair[2 * i + 1] = cy + (float) Math.sin(a) * (r + 0.8f);
        }
        pen.poly(hair, HAIR);
        float bandX = cx + dirX * 2.5f;
        float bandY = cy + dirY * 2.5f;
        pen.line(bandX - faceX * 6, bandY - faceY * 6, bandX + faceX * 12.5f, bandY + faceY * 12.5f, 7, MASK);
        pen.line(bandX + backX * 11, bandY + backY * 11, bandX + backX * 16 + dirX * 4, bandY + backY * 16 + dirY * 4, 2.5f, MASK);
        float ex = cx + faceX * 6.5f + dirX * 2.5f;
        float ey = cy + faceY * 6.5f + dirY * 2.5f;
        pen.circle(ex, ey, 3.1f, WHITE);
        pen.ring(ex, ey, 3.1f, 0.7f, INK);
        pen.circle(ex + faceX * 1.2f, ey + faceY * 1.2f, 1.4f, INK);
        float mx = cx + faceX * 8 - dirX * 5;
        float my = cy + faceY * 8 - dirY * 5;
        pen.line(mx - faceX * 2, my - faceY * 2, mx + faceX * 1.5f, my + faceY * 1.5f, 1.3f, INK);

        arm(j.shoulderR, j.elbowR, j.handR, pen);
    }

    /**
     * Pictogram: white stick figure in the action's key pose + arrows that show the movement
     */
    public static void paintPictogram(int action, Pen pen) {
        KidsHeroRig.Joints j = KidsHeroRig.solve(KidsHeroRig.pose(action, keyTime(action), 30, -60));
        int c = WHITE;
        float w = 4.5f;
        pen.line(-40, 0.6f, 40, 0.6f, 2, 0x88FFFFFF);
        pen.line(j.hipL[0], j.hipL[1], j.kneeL[0], j.kneeL[1], w, c);
        pen.line(j.kneeL[0], j.kneeL[1], j.ankleL[0], j.ankleL[1], w, c);
        pen.line(j.hipR[0], j.hipR[1], j.kneeR[0], j.kneeR[1], w, c);
        pen.line(j.kneeR[0], j.kneeR[1], j.ankleR[0], j.ankleR[1], w, c);
        pen.line(j.pelvis[0], j.pelvis[1], j.neck[0], j.neck[1], w + 1, c);
        pen.line(j.hipL[0], j.hipL[1], j.hipR[0], j.hipR[1], w, c);
        pen.line(j.shoulderL[0], j.shoulderL[1], j.shoulderR[0], j.shoulderR[1], w, c);
        pen.circle(j.head[0], j.head[1], 9, c);
        pen.line(j.shoulderL[0], j.shoulderL[1], j.elbowL[0], j.elbowL[1], w, c);
        pen.line(j.elbowL[0], j.elbowL[1], j.handL[0], j.handL[1], w, c);
        pen.line(j.shoulderR[0], j.shoulderR[1], j.elbowR[0], j.elbowR[1], w, c);
        pen.line(j.elbowR[0], j.elbowR[1], j.handR[0], j.handR[1], w, c);
        pen.circle(j.handL[0], j.handL[1], 3.2f, YELLOW);
        pen.circle(j.handR[0], j.handR[1], 3.2f, YELLOW);

        int a = YELLOW;
        switch (action) {
            case KidsHeroRig.STRETCH_UP:
                arrow(pen, j.handL[0], j.handL[1] - 6, j.handL[0], j.handL[1] - 22, a);
                arrow(pen, j.handR[0], j.handR[1] - 6, j.handR[0], j.handR[1] - 22, a);
                break;
            case KidsHeroRig.JUMP:
            case KidsHeroRig.JUMP_ONCE:
                arrow(pen, -32, -8, -32, -42, a);
                arrow(pen, 32, -8, 32, -42, a);
                break;
            case KidsHeroRig.TOUCH_TOES:
                arrow(pen, 28, -80, 28, -16, a);
                break;
            case KidsHeroRig.TURN:
                pen.arc(-30, -122, 30, -102, 200, 300, 3.5f, a);
                arrow(pen, -24, -106, -30, -112, a);
                break;
            case KidsHeroRig.CLAP:
                for (int i = 0; i < 8; i++) {
                    double ang = Math.PI * 2 * i / 8;
                    float x = j.handR[0] - 3;
                    float y = j.handR[1];
                    pen.line(x + (float) Math.cos(ang) * 9, y + (float) Math.sin(ang) * 9,
                            x + (float) Math.cos(ang) * 15, y + (float) Math.sin(ang) * 15, 2.5f, a);
                }
                break;
            case KidsHeroRig.SHAKE_ARMS:
                arrow(pen, -44, -64, -44, -88, a);
                arrow(pen, -44, -70, -44, -46, a);
                arrow(pen, 44, -64, 44, -88, a);
                arrow(pen, 44, -70, 44, -46, a);
                break;
            case KidsHeroRig.MARCH:
                arrow(pen, j.ankleL[0] - 10, -4, j.ankleL[0] - 10, -26, a);
                arrow(pen, j.ankleR[0] + 10, -26, j.ankleR[0] + 10, -4, a);
                break;
            default:
                break;
        }
    }

    /**
     * The clearest moment of each action (used for the pictogram)
     */
    public static float keyTime(int action) {
        switch (action) {
            case KidsHeroRig.STRETCH_UP:
                return 2;
            case KidsHeroRig.JUMP:
            case KidsHeroRig.JUMP_ONCE:
            case KidsHeroRig.CHEER:
                return 0.4f;
            case KidsHeroRig.TOUCH_TOES:
                return 1.5f;
            case KidsHeroRig.TURN:
                return 2.2f; // facing front (the arrow shows the turn)
            case KidsHeroRig.CLAP:
                return KidsHeroRig.CLAP_PERIOD_SEC / 2;
            case KidsHeroRig.SHAKE_ARMS:
                return 0.125f;
            case KidsHeroRig.MARCH:
                return 0.25f;
            default:
                return 0;
        }
    }

    private static void arrow(Pen pen, float x1, float y1, float x2, float y2, int color) {
        pen.line(x1, y1, x2, y2, 3.5f, color);
        double ang = Math.atan2(y2 - y1, x2 - x1);
        for (int s = -1; s <= 1; s += 2) {
            double h = ang + Math.PI + s * 0.55;
            pen.line(x2, y2, x2 + (float) Math.cos(h) * 7, y2 + (float) Math.sin(h) * 7, 3.5f, color);
        }
    }

    private static float[] star(float cx, float cy, float rx, float ry) {
        float[] xy = new float[20];
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2 + Math.PI * i / 5;
            float k = i % 2 == 0 ? 1 : 0.45f;
            xy[2 * i] = cx + (float) Math.cos(a) * rx * k;
            xy[2 * i + 1] = cy + (float) Math.sin(a) * ry * k;
        }
        return xy;
    }

    private static float[] rot(float x, float y, float cx, float cy, double angle) {
        if (angle == 0) {
            return new float[] {x, y};
        }
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        float dx = x - cx;
        float dy = y - cy;
        return new float[] {cx + (float) (dx * c - dy * s), cy + (float) (dx * s + dy * c)};
    }
}
