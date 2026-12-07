package com.mike.habitrainskins.client.claw;

/**
 * Hand-authored poses from the three 30 fps reference clips, reshaped for weight.
 * Times are game ticks (video seconds * 20), positions are model pixels, arm and
 * body rotations are radians, and wrist rotations are degrees in the item model's
 * local axes. The rising cut and its recovery have separate paths. During the high
 * cut the concave cutting edge faces up and the tip hooks up-left (mirrored for the
 * left hand); the handle stays in the fist. Only draw/inspection use the ring.
 *
 * <p>Weight comes from contrast rather than speed: a coiled load with a brief tense
 * hold, a strike that starts slowly and snaps (the wrist lags the forearm, then
 * whips through), an overshoot that stops hard and rebounds, a hang, a drop that
 * accelerates under the blade's weight and a guard catch that sinks and settles.</p>
 */
final class ClawKeyframes {
    record Arm(float x, float y, float z, float rx, float ry, float rz) { }
    /** Third-person torso twist/lean and the empty arm's counter-swing, authored for a right hand. */
    record Body(float yaw, float pitch, float freeArm) { }
    record Frame(Arm knife, Arm support, float wristZ, float wristX, float wristY, Body body) {
        static Frame blend(Frame a, Frame b, float t) {
            return new Frame(blendArm(a.knife, b.knife, t), blendArm(a.support, b.support, t),
                    lerp(a.wristZ, b.wristZ, t), lerp(a.wristX, b.wristX, t), lerp(a.wristY, b.wristY, t),
                    new Body(lerp(a.body.yaw, b.body.yaw, t), lerp(a.body.pitch, b.body.pitch, t),
                            lerp(a.body.freeArm, b.body.freeArm, t)));
        }

        private static Arm blendArm(Arm a, Arm b, float t) {
            return new Arm(lerp(a.x, b.x, t), lerp(a.y, b.y, t), lerp(a.z, b.z, t),
                    lerp(a.rx, b.rx, t), lerp(a.ry, b.ry, t), lerp(a.rz, b.rz, t));
        }
    }

    private record Key(float tick, float[] values) { }

    /** The strike leaves the tense hold here; a charged release starts at this point. */
    static final float STRIKE_START = 3.3f;
    /** The overshoot where the blade stops hard: the camera kick peaks here. */
    static final float IMPACT = 5;

    // Right knife arm; support values are also authored as a right arm and mirrored at use.
    //                  shoulder X/Y/Z     arm X/Y/Z      wrist Z/X/Y    support reach/lift
    private static final Key IDLE_KEY = key(0, -5.8f, 4.3f, -8, -1.75f, -.32f, -.22f, -10, 0, 0, 0, 0);
    static final Frame IDLE = frame(IDLE_KEY.values);
    private static final Key[] DRAW = {
            key(0, -7, 9, -3, -.60f, -.10f, -.10f, -25, 0, 0, -1, 2),
            key(3, -7, 7, -5, -.90f, -.20f, -.15f, -35, 0, 0, -1, 2),
            key(5, -7, 1, -7, -1.65f, -.20f, -.20f, 35, -8, 12, -.6f, 1),
            key(7, -5, 1, -8, -1.70f, -.40f, -.20f, 75, -12, 15, -.3f, .5f),
            key(10, -5, 2, -8, -1.55f, -.35f, -.22f, 45, -8, 8, 0, 0),
            key(12, -6.4f, 1.8f, -7.2f, -1.52f, -.12f, -.18f, 10, -5, 5, .5f, -.5f),
            key(15, -5.8f, 3.6f, -8, -1.62f, -.30f, -.20f, -2, 0, 0, .3f, -.2f),
            // The caught handle sinks the fist below the guard, then it springs back up.
            key(17.5f, -5.7f, 4.9f, -8.1f, -1.80f, -.33f, -.22f, -17, 1, -1, .2f, .1f),
            at(21, IDLE_KEY), at(ClawTimeline.DRAW_TICKS, IDLE_KEY)
    };
    /** Fully coiled guard: shared by the attack's tense hold and a held charge. */
    private static final Key LOAD_KEY = body(key(STRIKE_START, -9.9f, 9.2f, -6.2f, -1.02f, -.05f, -.17f,
            -58, -14, 16, -2, 7), -.29f, .14f, -.34f);
    static final Frame LOAD = frame(LOAD_KEY.values);
    /** A held charge coils only part-way so the blade stays in view; release finishes the load. */
    private static final float CHARGE_LOAD = .35f;
    private static final Key[] ATTACK = {
            at(0, IDLE_KEY),
            // Anticipation: both hands withdraw, the wrist cocks back against the cut
            // and the torso twists away from it, ending in a short, tense hold.
            body(key(.8f, -6.2f, 5, -7.8f, -1.62f, -.30f, -.20f, -16, -2, 2, -.5f, 1.5f), -.05f, .03f, -.08f),
            body(key(2.4f, -9.6f, 8.8f, -6.3f, -1.06f, -.06f, -.16f, -52, -12, 14, -2, 7), -.26f, .12f, -.30f),
            LOAD_KEY,
            // Strike: the forearm leads while the wrist is still cocked, then the wrist
            // whips through and the whole arm overshoots the high pose.
            body(key(3.9f, -10.1f, 7.9f, -6.4f, -1.28f, -.10f, -.02f, 20, 4, -30, -2, 7), -.12f, .06f, -.05f),
            body(key(4.5f, -11.8f, 2.6f, -6.6f, -2.10f, -.22f, .30f, 118, 14, -115, -2, 7), .12f, -.06f, .40f),
            body(key(IMPACT, -12.3f, -2.95f, -6.7f, -3.02f, -.27f, .40f, 156, 6, -92, -2, 7.5f), .20f, -.13f, .62f),
            // Hard stop: a small rebound, then settle into the reference high pose.
            body(key(5.8f, -11.7f, -2.4f, -6.8f, -2.80f, -.24f, .37f, 144, 7.4f, -97, -2, 7), .16f, -.09f, .50f),
            body(key(6.6f, -11.8f, -2.7f, -6.8f, -2.88f, -.25f, .38f, 147.18f, 7.16f, -94.32f, -2, 7),
                    .17f, -.10f, .52f),
            // Hang above the upper right. Match the tip AND the cutting edge, not just the
            // blade centre relative to the fist.
            body(key(9.4f, -11.5f, -2.6f, -7.1f, -2.84f, -.24f, .38f, 145.5f, 7.3f, -101, -1.8f, 6),
                    .14f, -.08f, .44f),
            // The blade's weight takes over: a slow start, accelerating down the right
            // edge, then sweeping inward near the waist.
            body(key(11.2f, -11.8f, -1.7f, -7.3f, -2.67f, -.20f, .38f, 140.48f, 7.79f, -103.86f, -1, 3.5f),
                    .10f, -.04f, .30f),
            body(key(13.6f, -11.6f, .8f, -7.4f, -2.38f, -.18f, .34f, 135.73f, 10.75f, -98.52f, .1f, .5f),
                    .03f, .03f, .08f),
            body(key(15.8f, -9.6f, 2.5f, -7.7f, -2.00f, -.18f, .17f, 80, 10, -15, .6f, -.5f), -.02f, .05f, -.04f),
            // Guard catch: sink a little past the guard, then a small bounce back.
            body(key(17.6f, -5.9f, 5, -8.1f, -1.62f, -.31f, -.16f, -16, -1, 1, .3f, -.3f), -.03f, .04f, -.06f),
            body(key(19.4f, -5.7f, 4.1f, -8, -1.77f, -.32f, -.22f, -8, 0, 0, 0, 0), 0, .01f, 0),
            at(22, IDLE_KEY), at(ClawTimeline.INSPECT_START, IDLE_KEY),
            // Inspection clip: lower, extend the ring finger, roll, catch, show the blade face.
            clearSupport(key(ClawTimeline.INSPECT_START + 3, -6.2f, 5, -7, -1.20f, -.24f, -.18f,
                    -25, -5, 0, -.5f, 2.2f), -6.4f),
            clearSupport(key(ClawTimeline.INSPECT_START + 6, -5.6f, .5f, -8, -1.68f, -.34f, -.22f,
                    65, 12, -8, -.6f, 3.0f), -6.2f),
            clearSupport(key(ClawTimeline.INSPECT_START + 11, -5.2f, .5f, -7.5f, -1.60f, -.32f, -.22f,
                    30, 18, -14, -.6f, 4.0f), -6.0f),
            clearSupport(key(ClawTimeline.INSPECT_HOLD_START, -5.6f, 3.7f, -8, -1.90f, -.40f, -.25f,
                    -175, 18, -18, -.6f, 4.0f), -6.0f),
            clearSupport(key(ClawTimeline.INSPECT_HOLD_END, -5.6f, 3.7f, -8, -1.90f, -.40f, -.25f,
                    -175, 18, -18, -.6f, 4.0f), -6.0f),
            at(ClawTimeline.ATTACK_TICKS, IDLE_KEY)
    };

    static Frame sample(float draw, float attack, float charge) { return sample(draw, attack, charge, 0); }

    /**
     * Charge pulls the guard into the attack's coiled load, so a release strikes straight
     * from it. {@code tremor} moves the held arm only vertically once the charge is full.
     */
    static Frame sample(float draw, float attack, float charge, float tremor) {
        Frame f = attack >= 0 ? sample(ATTACK, attack) : draw >= 0 ? sample(DRAW, draw) : IDLE;
        f = override(f, attack >= 0 ? "attack" : draw >= 0 ? "draw" : "idle",
                Math.max(0, attack >= 0 ? attack : draw));
        // Charge affects the guard only. Release must not drag the rapid cut backward.
        if (attack >= 0 || (charge <= 0 && tremor == 0)) return f;
        f = Frame.blend(f, LOAD, CHARGE_LOAD * charge);
        Arm a = f.knife;
        return override(new Frame(new Arm(a.x, a.y + .18f * tremor, a.z, a.rx, a.ry, a.rz),
                f.support, f.wristZ, f.wristX, f.wristY, f.body), "charge", charge * ClawTimeline.CHARGE_TICKS);
    }

    private static Frame override(Frame f, String track, float tick) {
        if (!com.mike.habitrainskins.client.motion.MotionProfiles.hasTrack("emerald_claw", track)) {
            return f;
        }
        float[] values = {f.knife.x, f.knife.y, f.knife.z, f.knife.rx, f.knife.ry, f.knife.rz,
                f.support.x, f.support.y, f.support.z, f.support.rx, f.support.ry, f.support.rz,
                f.wristZ, f.wristX, f.wristY, f.body.yaw, f.body.pitch, f.body.freeArm};
        float[] result = com.mike.habitrainskins.client.motion.MotionProfiles.sample("emerald_claw", track, tick, values);
        return result == values ? f : frame(result);
    }

    private static Key key(float t, float x, float y, float z, float rx, float ry, float rz,
            float wz, float wx, float wy, float supportReach, float supportDrop) {
        return new Key(t, new float[]{x, y, z, rx, ry, rz,
                -6.5f, 4.7f + supportDrop, -8 - supportReach, -1.65f - .06f * supportReach, -.32f, -.18f,
                wz, wx, wy, 0, 0, 0});
    }

    /** Torso twist (+ unwinds toward the cut), lean (+ forward) and free-arm swing (+ backward). */
    private static Key body(Key key, float yaw, float pitch, float freeArm) {
        float[] values = key.values.clone();
        values[15] = yaw;
        values[16] = pitch;
        values[17] = freeArm;
        return new Key(key.tick, values);
    }

    private static Key at(float t, Key source) { return new Key(t, source.values); }

    /** Lower the free hand below the inspected tip, with only a small sideways move. */
    private static Key clearSupport(Key key, float x) {
        float[] values = key.values.clone();
        values[6] = x;
        return new Key(key.tick, values);
    }

    private static Frame frame(float[] a) {
        return new Frame(new Arm(a[0], a[1], a[2], a[3], a[4], a[5]),
                new Arm(a[6], a[7], a[8], a[9], a[10], a[11]), a[12], a[13], a[14],
                new Body(a[15], a[16], a[17]));
    }

    /** Monotone cubic interpolation: continuous velocity without overshooting the camera bounds. */
    private static Frame sample(Key[] keys, float time) {
        if (time <= keys[0].tick) return frame(keys[0].values);
        for (int i = 0; i < keys.length - 1; i++) {
            Key a = keys[i], b = keys[i + 1];
            if (time > b.tick) continue;
            float duration = b.tick - a.tick, t = (time - a.tick) / duration;
            float[] result = new float[a.values.length];
            for (int c = 0; c < result.length; c++) {
                if (a.values[c] == b.values[c]) {
                    result[c] = a.values[c];
                    continue;
                }
                float m0 = tangent(keys, i, c) * duration, m1 = tangent(keys, i + 1, c) * duration;
                result[c] = (2*t*t*t - 3*t*t + 1) * a.values[c] + (t*t*t - 2*t*t + t) * m0
                        + (-2*t*t*t + 3*t*t) * b.values[c] + (t*t*t - t*t) * m1;
            }
            return frame(result);
        }
        return frame(keys[keys.length - 1].values);
    }

    private static float tangent(Key[] keys, int i, int c) {
        if (i == 0 || i == keys.length - 1) return 0;
        float before = (keys[i].values[c] - keys[i-1].values[c]) / (keys[i].tick - keys[i-1].tick);
        float after = (keys[i+1].values[c] - keys[i].values[c]) / (keys[i+1].tick - keys[i].tick);
        return before * after <= 0 ? 0 : 2 * before * after / (before + after);
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private ClawKeyframes() { }
}
