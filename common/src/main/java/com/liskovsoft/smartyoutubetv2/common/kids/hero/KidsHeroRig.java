package com.liskovsoft.smartyoutubetv2.common.kids.hero;

/**
 * SmartTubeKids hero skeleton (plain Java, no Android classes: it's unit tested and snapshot rendered on the JVM).<br/>
 * Units: the standing hero is 100 units tall; x to the right, y DOWN; (0, 0) = the ground under the feet.
 * Separate jointed limbs: shoulder/elbow/hand (2-bone IK to a hand target), hip/knee/ankle (IK to the foot),
 * a torso that can fold forward (seen from the front it shortens and then points down), head, cape.<br/>
 * Every action is a pure function of the time since it started ({@link #pose}), so the animation is one
 * cheap per-frame computation and always matches what the voice says.
 */
public final class KidsHeroRig {
    // Actions (exercises, reactions, gestures)
    public static final int IDLE = 0;
    public static final int STRETCH_UP = 1; // "Estica os braços para cima!"
    public static final int JUMP = 2; // repeated jumps
    public static final int TOUCH_TOES = 3; // "Toca com as mãos nos pés!"
    public static final int TURN = 4; // "Dá uma volta!"
    public static final int CLAP = 5; // "Bate palmas!"
    public static final int SHAKE_ARMS = 6; // "Abana os braços!"
    public static final int MARCH = 7; // "Marcha sem sair do lugar!"
    public static final int WAVE_BYE = 8;
    public static final int YAWN = 9;
    public static final int SHRUG = 10;
    public static final int POINT = 11;
    public static final int CHEER = 12;
    public static final int SHAKE_HEAD = 13;
    public static final int JUMP_ONCE = 14; // one jump (0.9 s), e.g. on "um", "dois", "três"
    public static final float JUMP_ONCE_SEC = 0.9f;
    public static final float CLAP_PERIOD_SEC = 0.7f;

    // Body (units)
    static final float HIP_Y = -46;
    static final float HIP_X = 6;
    static final float THIGH = 22;
    static final float SHIN = 21;
    static final float ANKLE_Y = -3;
    static final float FOOT_X = 7;
    static final float TORSO = 30;
    static final float SHOULDER_X = 11;
    static final float UPPER_ARM = 14;
    static final float FOREARM = 13;
    static final float HEAD_UP = 12;
    static final float HEAD_R = 12;
    static final float REST_HAND_X = 15;
    static final float REST_HAND_Y = -48;

    public static final int MOUTH_SMILE = 0;
    public static final int MOUTH_OPEN = 1;
    public static final int MOUTH_YAWN = 2;
    public static final int MOUTH_O = 3;

    /**
     * Pose parameters (before the joints are solved)
     */
    public static final class Pose {
        public float rootX;
        public float rootY; // negative = in the air
        public float sx = 1;
        public float sy = 1;
        public float crouch; // hips lower (knees bend)
        public float bendDeg; // torso fold: 0 = upright, 90 = towards the viewer, 125 = hands at the feet
        public float turn; // radians around the vertical axis
        public float liftL;
        public float liftR;
        public float handLX = -REST_HAND_X;
        public float handLY = REST_HAND_Y;
        public float handRX = REST_HAND_X;
        public float handRY = REST_HAND_Y;
        public float shoulderLift;
        public float headTilt; // degrees
        public float look; // -1..1, face features shift (head shake / looking aside)
        public int mouth = MOUTH_SMILE;
        public float eyesClosed;
        public float capeSwing;
        public boolean side; // side profile, facing right (forward fold: hands to the feet)
        public float hipShift; // side profile: hips move back while folding
    }

    /**
     * Solved joints, in units (ground = 0), after squash/turn/jump
     */
    public static final class Joints {
        public final float[] pelvis = new float[2];
        public final float[] neck = new float[2];
        public final float[] head = new float[2];
        public final float[] shoulderL = new float[2];
        public final float[] shoulderR = new float[2];
        public final float[] elbowL = new float[2];
        public final float[] elbowR = new float[2];
        public final float[] handL = new float[2];
        public final float[] handR = new float[2];
        public final float[] hipL = new float[2];
        public final float[] hipR = new float[2];
        public final float[] kneeL = new float[2];
        public final float[] kneeR = new float[2];
        public final float[] ankleL = new float[2];
        public final float[] ankleR = new float[2];
        public float turnCos = 1; // < 0: seen from the back
        public float bendDeg;
        public float headTilt;
        public float look;
        public int mouth;
        public float eyesClosed;
        public float capeSwing;
        public float rootX;
        public float lift; // height of the jump (>= 0), for the shadow
        public boolean side; // side profile facing right
        public float bendRad; // side profile: torso angle from upright, forwards

        public boolean isBack() {
            return turnCos < 0;
        }

        /**
         * Seen from the top of the head (deep forward fold)
         */
        public boolean isHeadTop() {
            return bendDeg > 100;
        }
    }

    private KidsHeroRig() {
    }

    /**
     * @param t seconds since the action started
     * @param targetX POINT target (units), ignored by other actions
     */
    public static Pose pose(int action, float t, float targetX, float targetY) {
        Pose p = new Pose();
        p.capeSwing = 1.5f * (float) Math.sin(t * 2.2);

        switch (action) {
            case STRETCH_UP: {
                float k = smooth(t / 0.8f);
                setHands(p, lerp(REST_HAND_X, 17, k), lerp(REST_HAND_Y, -101, k)); // beside the head, not over the face
                p.sy = 1 + 0.04f * k + 0.015f * k * (float) Math.sin(2 * Math.PI * t / 1.6);
                p.rootY = -2 * k; // on tiptoe
                p.headTilt = 0;
                p.mouth = k > 0.5f ? MOUTH_OPEN : MOUTH_SMILE;
                break;
            }
            case JUMP:
                jump(p, t % 1.1f, false);
                break;
            case JUMP_ONCE:
                jump(p, Math.min(t, JUMP_ONCE_SEC), false);
                break;
            case CHEER:
                jump(p, t % 1.1f, true);
                break;
            case TOUCH_TOES: { // side profile: seen from the front a forward fold hides the legs
                float c = t % 3.2f;
                float k = c < 1f ? smooth(c) : c < 2.2f ? 1 : 1 - smooth(c - 2.2f);
                p.side = true;
                p.bendDeg = 125 * k;
                p.crouch = 2 * k;
                p.hipShift = -8 * k;
                // hands: hanging along the body -> on the toes
                p.handRX = lerp(2, 7, k);
                p.handRY = lerp(REST_HAND_Y, -4, k);
                p.handLX = p.handRX - 2;
                p.handLY = p.handRY;
                break;
            }
            case TURN: {
                float c = t % 2.8f;
                p.turn = c < 2f ? (float) (2 * Math.PI * smooth(c / 2f)) : 0;
                setHands(p, 20, -54);
                p.rootY = c < 2f ? -2 * (float) Math.abs(Math.sin(Math.PI * c / 0.5)) : 0;
                break;
            }
            case CLAP: {
                float u = (t % CLAP_PERIOD_SEC) / CLAP_PERIOD_SEC;
                float sep = 0.5f + 0.5f * (float) Math.cos(2 * Math.PI * u); // 1 apart, 0 together (u = 0.5)
                setHands(p, 3 + 21 * sep, -64);
                p.headTilt = 3 * (float) Math.sin(2 * Math.PI * u);
                p.mouth = sep < 0.2f ? MOUTH_OPEN : MOUTH_SMILE;
                break;
            }
            case SHAKE_ARMS: {
                float s = (float) Math.sin(2 * Math.PI * t / 0.5);
                setHands(p, 31, -66 + 16 * s);
                p.headTilt = 5 * s;
                p.rootX = 1.5f * s;
                break;
            }
            case MARCH: {
                float s = (float) Math.sin(2 * Math.PI * t / 1.0);
                p.liftL = 13 * Math.max(0, s);
                p.liftR = 13 * Math.max(0, -s);
                p.handLX = -17;
                p.handLY = -50 - 10 * s;
                p.handRX = 17;
                p.handRY = -50 + 10 * s;
                p.rootY = -(float) Math.abs(s);
                break;
            }
            case WAVE_BYE: {
                p.handRX = 25 + 5 * (float) Math.sin(2 * Math.PI * t / 0.6);
                p.handRY = -96;
                p.headTilt = -4;
                break;
            }
            case YAWN: {
                float c = t % 3.5f;
                float k = c < 0.8f ? smooth(c / 0.8f) : c < 2.6f ? 1 : 1 - smooth((c - 2.6f) / 0.9f);
                p.handLX = lerp(-REST_HAND_X, -1, k); // hand in front of the mouth
                p.handLY = lerp(REST_HAND_Y, -79, k);
                p.handRX = lerp(REST_HAND_X, 13, k); // and a big stretch
                p.handRY = lerp(REST_HAND_Y, -100, k);
                p.mouth = k > 0.3f ? MOUTH_YAWN : MOUTH_SMILE;
                p.eyesClosed = k;
                p.headTilt = -8 * k;
                break;
            }
            case SHRUG: {
                float k = 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * t / 2);
                p.shoulderLift = 4 * k;
                setHands(p, 18 + 12 * k, -56 - 4 * k);
                p.headTilt = 9 * k;
                p.mouth = MOUTH_O;
                break;
            }
            case POINT: {
                boolean right = targetX >= 0;
                float sx = right ? SHOULDER_X : -SHOULDER_X;
                float sy = HIP_Y - TORSO + 2;
                float dx = targetX - sx;
                float dy = targetY - sy;
                float d = (float) Math.max(1, Math.hypot(dx, dy));
                float reach = (UPPER_ARM + FOREARM) * 0.97f;
                float hx = sx + dx / d * reach;
                float hy = sy + dy / d * reach;
                if (right) {
                    p.handRX = hx;
                    p.handRY = hy;
                    p.handLX = -14; // other hand on the hip
                    p.handLY = -50;
                } else {
                    p.handLX = hx;
                    p.handLY = hy;
                    p.handRX = 14;
                    p.handRY = -50;
                }
                p.look = clamp(targetX / 40f, -1, 1);
                p.headTilt = right ? 4 : -4;
                break;
            }
            case SHAKE_HEAD: {
                float s = (float) Math.sin(2 * Math.PI * t / 0.45);
                p.look = s;
                p.headTilt = 6 * s;
                break;
            }
            case IDLE:
            default: {
                p.rootY = 0.6f * (float) Math.sin(2 * Math.PI * t / 2.2);
                p.handLY = REST_HAND_Y + 0.8f * (float) Math.sin(2 * Math.PI * t / 2.2);
                p.handRY = p.handLY;
                p.eyesClosed = (t % 3.7f) < 0.12f ? 1 : 0; // blink
                break;
            }
        }

        return p;
    }

    /**
     * Number of claps since the start (a clap = hands together), for the clap sound
     */
    public static int clapCount(float t) {
        return (int) Math.floor(t / CLAP_PERIOD_SEC + 0.5f);
    }

    private static void jump(Pose p, float t, boolean cheer) {
        if (t < 0.2f) { // crouch
            float s = smooth(t / 0.2f);
            p.crouch = 7 * s;
            p.sy = 1 - 0.06f * s;
            p.sx = 1 + 0.05f * s;
            if (cheer) {
                setHands(p, 22, -96);
            } else {
                setHands(p, lerp(REST_HAND_X, 20, s), lerp(REST_HAND_Y, -42, s));
            }
        } else if (t < 0.6f) { // in the air
            float u = (t - 0.2f) / 0.4f;
            p.rootY = -22 * (float) Math.sin(Math.PI * u);
            p.crouch = 7 * Math.max(0, 1 - u * 4);
            p.sy = 1.05f;
            p.sx = 0.97f;
            p.liftL = p.liftR = 4 * (float) Math.sin(Math.PI * u);
            setHands(p, 22, -96);
            p.mouth = MOUTH_OPEN;
        } else if (t < 0.75f) { // landing
            float u = (t - 0.6f) / 0.15f;
            p.crouch = 6 * (1 - u);
            p.sy = 1 - 0.05f * (1 - u);
            p.sx = 1 + 0.04f * (1 - u);
            if (cheer) {
                setHands(p, 22, -96);
            } else {
                setHands(p, lerp(22, REST_HAND_X, u), lerp(-96, REST_HAND_Y, u));
            }
        } else if (cheer) {
            setHands(p, 22, -96);
            p.mouth = MOUTH_OPEN;
        }
        p.capeSwing = -p.rootY * 0.25f;
    }

    /**
     * Solves the joints for a pose
     */
    public static Joints solve(Pose p) {
        if (p.side) {
            return solveSide(p);
        }
        Joints j = new Joints();
        float bend = (float) Math.toRadians(p.bendDeg);
        float cosB = (float) Math.cos(bend);

        // Hips and legs (feet on the ground, or lifted)
        float pelvisY = HIP_Y + p.crouch;
        set(j.pelvis, 0, pelvisY);
        set(j.hipL, -HIP_X, pelvisY);
        set(j.hipR, HIP_X, pelvisY);
        set(j.ankleL, -FOOT_X, ANKLE_Y - p.liftL);
        set(j.ankleR, FOOT_X, ANKLE_Y - p.liftR);
        ik(j.hipL, j.ankleL, THIGH, SHIN, -1, j.kneeL);
        ik(j.hipR, j.ankleR, THIGH, SHIN, 1, j.kneeR);

        // Torso (folds forward), shoulders, head
        set(j.neck, 0, pelvisY - TORSO * cosB);
        float shoulderY = j.neck[1] + 2 * cosB - p.shoulderLift;
        set(j.shoulderL, -SHOULDER_X, shoulderY);
        set(j.shoulderR, SHOULDER_X, shoulderY);
        set(j.head, 0, j.neck[1] - HEAD_UP * cosB);

        // Arms to the hand targets
        set(j.handL, p.handLX, p.handLY);
        set(j.handR, p.handRX, p.handRY);
        reach(j.shoulderL, j.handL);
        reach(j.shoulderR, j.handR);
        ik(j.shoulderL, j.handL, UPPER_ARM, FOREARM, -1, j.elbowL);
        ik(j.shoulderR, j.handR, UPPER_ARM, FOREARM, 1, j.elbowR);

        // Squash/stretch around the feet, turn, jump
        float turnCos = (float) Math.cos(p.turn);
        if (Math.abs(turnCos) < 0.08f) {
            turnCos = turnCos < 0 ? -0.08f : 0.08f;
        }
        float[][] all = {j.pelvis, j.neck, j.head, j.shoulderL, j.shoulderR, j.elbowL, j.elbowR, j.handL, j.handR,
                j.hipL, j.hipR, j.kneeL, j.kneeR, j.ankleL, j.ankleR};
        for (float[] point : all) {
            point[0] = p.rootX + point[0] * p.sx * turnCos;
            point[1] = p.rootY + point[1] * p.sy;
        }

        j.turnCos = turnCos;
        j.bendDeg = p.bendDeg;
        j.headTilt = p.headTilt;
        j.look = p.look * Math.signum(turnCos);
        j.mouth = p.mouth;
        j.eyesClosed = p.eyesClosed;
        j.capeSwing = p.capeSwing;
        j.rootX = p.rootX;
        j.lift = Math.max(0, -p.rootY);
        return j;
    }

    /**
     * Side profile facing right: legs under the hips, the torso folds forwards around the hips
     */
    private static Joints solveSide(Pose p) {
        Joints j = new Joints();
        float b = (float) Math.toRadians(p.bendDeg);
        float dirX = (float) Math.sin(b);
        float dirY = (float) -Math.cos(b);
        float pelvisY = HIP_Y + p.crouch;
        set(j.pelvis, p.hipShift, pelvisY);
        set(j.hipL, p.hipShift - 1.5f, pelvisY);
        set(j.hipR, p.hipShift + 1.5f, pelvisY);
        set(j.ankleL, -2, ANKLE_Y);
        set(j.ankleR, 1, ANKLE_Y);
        ik(j.hipL, j.ankleL, THIGH, SHIN, 1, j.kneeL); // knees bend forwards (towards +x)
        ik(j.hipR, j.ankleR, THIGH, SHIN, 1, j.kneeR);
        set(j.neck, p.hipShift + dirX * TORSO, pelvisY + dirY * TORSO);
        set(j.shoulderL, j.neck[0] - dirX * 2, j.neck[1] - dirY * 2);
        set(j.shoulderR, j.neck[0] - dirX * 2, j.neck[1] - dirY * 2);
        set(j.head, j.neck[0] + dirX * HEAD_UP, j.neck[1] + dirY * HEAD_UP);
        set(j.handL, p.handLX, p.handLY);
        set(j.handR, p.handRX, p.handRY);
        reach(j.shoulderL, j.handL);
        reach(j.shoulderR, j.handR);
        ik(j.shoulderL, j.handL, UPPER_ARM, FOREARM, -1, j.elbowL); // elbows towards the back
        ik(j.shoulderR, j.handR, UPPER_ARM, FOREARM, -1, j.elbowR);
        float[][] all = {j.pelvis, j.neck, j.head, j.shoulderL, j.shoulderR, j.elbowL, j.elbowR, j.handL, j.handR,
                j.hipL, j.hipR, j.kneeL, j.kneeR, j.ankleL, j.ankleR};
        for (float[] point : all) {
            point[0] += p.rootX;
            point[1] += p.rootY;
        }
        j.side = true;
        j.bendRad = b;
        j.bendDeg = 0; // the side drawing shows the face, not the top of the head
        j.headTilt = p.headTilt;
        j.mouth = p.mouth;
        j.eyesClosed = p.eyesClosed;
        j.capeSwing = p.capeSwing;
        j.rootX = p.rootX;
        j.lift = Math.max(0, -p.rootY);
        return j;
    }

    /**
     * Pulls an unreachable hand target back to the arm's length
     */
    private static void reach(float[] shoulder, float[] hand) {
        float dx = hand[0] - shoulder[0];
        float dy = hand[1] - shoulder[1];
        float d = (float) Math.hypot(dx, dy);
        float max = UPPER_ARM + FOREARM - 0.05f;
        if (d > max) {
            hand[0] = shoulder[0] + dx / d * max;
            hand[1] = shoulder[1] + dy / d * max;
        }
    }

    /**
     * 2-bone IK: the middle joint bends outwards (side = -1 left, 1 right)
     */
    static void ik(float[] a, float[] b, float l1, float l2, int side, float[] out) {
        float dx = b[0] - a[0];
        float dy = b[1] - a[1];
        float d = (float) Math.hypot(dx, dy);
        d = Math.max(Math.abs(l1 - l2) + 0.01f, Math.min(l1 + l2 - 0.01f, Math.max(d, 0.01f)));
        float len = (float) Math.max(0.0001, Math.hypot(dx, dy));
        float ux = dx / len;
        float uy = dy / len;
        float along = (l1 * l1 - l2 * l2 + d * d) / (2 * d);
        float h = (float) Math.sqrt(Math.max(0, l1 * l1 - along * along));
        float px = a[0] + ux * along;
        float py = a[1] + uy * along;
        float nx = -uy;
        float ny = ux;
        float x1 = px + nx * h;
        float y1 = py + ny * h;
        float x2 = px - nx * h;
        float y2 = py - ny * h;
        boolean first = side < 0 ? x1 <= x2 : x1 >= x2; // the more outward one
        out[0] = first ? x1 : x2;
        out[1] = first ? y1 : y2;
    }

    private static void setHands(Pose p, float x, float y) {
        p.handLX = -x;
        p.handLY = y;
        p.handRX = x;
        p.handRY = y;
    }

    private static void set(float[] point, float x, float y) {
        point[0] = x;
        point[1] = y;
    }

    static float smooth(float t) {
        t = clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static float lerp(float a, float b, float k) {
        return a + (b - a) * k;
    }

    static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
