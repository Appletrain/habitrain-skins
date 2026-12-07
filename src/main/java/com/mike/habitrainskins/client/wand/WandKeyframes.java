package com.mike.habitrainskins.client.wand;

/**
 * Hand-authored staff poses. Times are game ticks; arm and body angles are radians
 * for a right arm (mirrored at use); wrist angles are degrees in the staff's local
 * axes. Each key inherits every channel it does not set from the key before it.
 *
 * <p>Wrist pitch is not wrapped: a twirl is written as a real 360-degree change so
 * the interpolation spins the staff instead of snapping.</p>
 */
final class WandKeyframes {
    static final int ARM_X = 0, ARM_Y = 1, ARM_Z = 2, WRIST_PITCH = 3, WRIST_ROLL = 4,
            SUPPORT_X = 5, SUPPORT_Y = 6, SUPPORT_Z = 7, SUPPORT_WEIGHT = 8,
            SHOULDER_Y = 9, SHOULDER_Z = 10, BODY_YAW = 11, BODY_PITCH = 12,
            CAMERA_PITCH = 13, CAMERA_YAW = 14, CHANNELS = 15;

    /** One sampled pose. Camera channels are only authored on first-person tracks. */
    record Frame(float[] values) {
        float get(int channel) { return values[channel]; }

        static Frame blend(Frame a, Frame b, float t) {
            float[] out = new float[CHANNELS];
            for (int c = 0; c < CHANNELS; c++) {
                float from = a.values[c], to = b.values[c];
                // Transitions take the short way round; twirls are only authored inside a track.
                if (c == WRIST_PITCH || c == WRIST_ROLL) from = to + wrapDegrees(from - to);
                out[c] = from + (to - from) * t;
            }
            return new Frame(out);
        }

        Frame add(int channel, float delta) {
            float[] out = values.clone();
            out[channel] += delta;
            return new Frame(out);
        }

        @Override public boolean equals(Object other) {
            return other instanceof Frame frame && java.util.Arrays.equals(values, frame.values);
        }

        @Override public int hashCode() { return java.util.Arrays.hashCode(values); }

        @Override public String toString() { return java.util.Arrays.toString(values); }
    }

    record Key(float tick, float[] values) { }

    /** Two views of the same moment: the world model and the camera-framed arm. */
    record Track(Key[] third, Key[] first) {
        float length() { return third[third.length - 1].tick; }
    }

    // ---- Guard ------------------------------------------------------------------
    // Staff held upright at shoulder height; the crystal sits beside the head.
    private static final float[] GUARD_THIRD = values(-1.85f, 0, -.10f, -20, 0);
    // First person keeps the crystal in the right third of the screen.
    private static final float[] GUARD_FIRST = values(-1.02f, 0, -.12f, 15, 0);
    static final Frame GUARD_THIRD_FRAME = new Frame(GUARD_THIRD.clone());
    static final Frame GUARD_FIRST_FRAME = new Frame(GUARD_FIRST.clone());

    // ---- Draw: back-swing, whip up with a full twirl, overshoot and settle -------
    static final Track DRAW = new Track(
            from(null).at(0).arm(.15f, 0, .12f).wrist(-440, 0)
                    .at(2.5f).arm(.45f, .10f, .22f).wrist(-455, 0)
                    .at(6).arm(-1.55f, -.05f, -.05f).wrist(-250, 0).body(.05f, 0)
                    .at(8.5f).arm(-2.05f, 0, -.12f).wrist(-12, 0).shoulder(-.4f, 0).body(.08f, -.03f)
                    .at(11.5f).arm(-1.78f, 0, -.09f).wrist(-26, 0).shoulder(.15f, 0).body(-.02f, .01f)
                    .at(16).guardThird().build(),
            // The camera twirl rolls in the screen plane, so the staff stays in view while it spins.
            from(null).at(0).arm(0, 0, .10f).wrist(-75, 0)
                    .at(2.5f).arm(.20f, .05f, .15f).wrist(-85, 0)
                    .at(6).arm(-1.00f, -.05f, -.05f).wrist(5, -200)
                    .at(8.5f).arm(-1.22f, 0, -.14f).wrist(24, -372).shoulder(-.5f, 0).camera(-.5f, 0)
                    .at(11.5f).arm(-.98f, 0, -.11f).wrist(11, -357).shoulder(.2f, 0).camera(.15f, 0)
                    .at(16).guardFirst().wrist(15, -360).build());

    // ---- Charge (indexed by ticks held): gather low, then cock the staff overhead --
    static final int CHARGE_READY = 6;
    static final Track CHARGE = new Track(
            from(GUARD_THIRD).at(0)
                    .at(1.5f).arm(-1.55f, 0, -.06f).wrist(-2, 0).shoulder(.5f, 0)
                    .support(-.9f, -.1f, .05f, .4f).body(.03f, .02f)
                    .at(4.5f).arm(-3.25f, .05f, -.12f).wrist(-30, 0).shoulder(-.5f, .8f)
                    .support(-1.55f, -.18f, 0, 1).body(-.18f, -.05f)
                    .at(CHARGE_READY).arm(-3.30f, .05f, -.12f).wrist(-28, 0).build(),
            from(GUARD_FIRST).at(0)
                    .at(1.5f).arm(-.85f, 0, -.08f).wrist(25, 0).shoulder(.5f, 0)
                    .support(-.6f, -.2f, .1f, .4f).camera(.3f, 0)
                    .at(4.5f).arm(-1.28f, -.08f, -.20f).wrist(20, 0).shoulder(-.3f, -.5f)
                    .support(-1.25f, -.35f, .15f, 1).camera(-.8f, 0)
                    .at(CHARGE_READY).arm(-1.32f, -.08f, -.20f).wrist(18, 0).camera(-.7f, 0).build());

    // ---- Smash: whip down, stop hard on the impact, rebound, recover -------------
    static final float SMASH_IMPACT = 2;
    static final Track SMASH = new Track(
            from(CHARGE.third[CHARGE.third.length - 1].values).at(0)
                    .at(1).arm(-2.20f, -.05f, -.10f).wrist(-60, 0).body(-.05f, .03f).shoulder(0, 0)
                    .at(SMASH_IMPACT).arm(-.60f, -.18f, -.05f).wrist(-85, 0).shoulder(.8f, -1.8f)
                    .support(.45f, .10f, .15f, 1).body(.16f, .20f)
                    .at(2.7f).arm(-.50f, -.20f, -.05f).wrist(-95, 0).body(.18f, .23f)
                    .at(4.2f).arm(-.72f, -.16f, -.05f).wrist(-78, 0).shoulder(.5f, -1.2f).body(.13f, .15f)
                    .at(7).arm(-.88f, -.10f, -.06f).wrist(-65, 0).shoulder(.25f, -.6f)
                    .support(.15f, .05f, .08f, .6f).body(.06f, .07f)
                    .at(15).guardThird().build(),
            from(CHARGE.first[CHARGE.first.length - 1].values).at(0)
                    .at(1).arm(-1.20f, -.10f, -.15f).wrist(20, 0).camera(-.2f, 0)
                    // Staff tips toward the target on impact, so the crystal lands mid-low on screen.
                    .at(SMASH_IMPACT).arm(-.80f, -.42f, -.05f).wrist(-40, 0).shoulder(1, -2)
                    .support(-.3f, 0, .2f, .8f).camera(2.4f, -.8f)
                    .at(2.7f).arm(-.74f, -.46f, -.05f).wrist(-48, 0).camera(2.8f, -1)
                    .at(4.2f).arm(-.84f, -.40f, -.06f).wrist(-34, 0).shoulder(.6f, -1.2f).camera(1.2f, -.5f)
                    .at(7).arm(-.80f, -.25f, -.08f).wrist(-22, 0).shoulder(.3f, -.5f)
                    .support(-.2f, 0, .15f, .3f).camera(.3f, -.1f)
                    .at(15).guardFirst().build());

    // ---- Ordinary swing: a short horizontal sweep -------------------------------
    static final Track SWEEP = new Track(
            from(GUARD_THIRD).at(0)
                    .at(1.5f).arm(-1.55f, .75f, .15f).wrist(-40, 55).body(-.14f, 0)
                    .at(3).arm(-1.35f, -.90f, -.10f).wrist(-55, -70).shoulder(0, -1.2f).body(.20f, .05f)
                    .at(3.8f).arm(-1.32f, -1.00f, -.10f).wrist(-58, -78).body(.22f, .06f)
                    .at(6).arm(-1.40f, -.80f, -.10f).wrist(-50, -60).shoulder(0, -.6f).body(.12f, .03f)
                    .at(11).guardThird().build(),
            from(GUARD_FIRST).at(0)
                    // On camera the wrist carries the sweep; a crossing arm would cover the view.
                    .at(1.5f).arm(-1.10f, .35f, .10f).wrist(0, 45).camera(0, .6f)
                    .at(3).arm(-1.15f, -.45f, -.10f).wrist(-15, -65).shoulder(0, -1).camera(.5f, -1.8f)
                    .at(3.8f).arm(-1.15f, -.50f, -.10f).wrist(-18, -72).camera(.4f, -2)
                    .at(6).arm(-1.10f, -.35f, -.10f).wrist(-8, -45).shoulder(0, -.5f).camera(.15f, -.6f)
                    .at(11).guardFirst().build());

    // ---- Confirmed kill: lift, twirl once, raise the crystal, return ------------
    static final Track FLOURISH = new Track(
            from(GUARD_THIRD).at(0).arm(-.88f, -.10f, -.06f).wrist(-65, 0)
                    .at(2).arm(-1.35f, 0, -.10f).wrist(-75, 0)
                    .at(6).arm(-1.70f, 0, -.10f).wrist(-435, 0)
                    .at(8).arm(-2.80f, 0, -.08f).wrist(-428, 0).shoulder(-.4f, 0)
                    .at(9).arm(-2.90f, 0, -.08f).wrist(-440, 0)
                    .at(11).arm(-2.80f, 0, -.08f).wrist(-434, 0)
                    .at(16).arm(-2.80f, 0, -.08f).wrist(-436, 0)
                    .at(24).guardThird().wrist(-380, 0).build(),
            // The camera twirl rolls in the screen plane so the crystal never swings into the lens.
            from(GUARD_FIRST).at(0).arm(-.80f, -.25f, -.08f).wrist(-22, 0)
                    .at(2).arm(-1.00f, 0, -.10f).wrist(10, 0)
                    .at(6).arm(-1.10f, 0, -.10f).wrist(10, -360)
                    .at(8).arm(-1.30f, .05f, -.15f).wrist(8, -360).shoulder(-.4f, 0)
                    .at(9).arm(-1.34f, .05f, -.15f).wrist(4, -362).camera(-.4f, 0)
                    .at(11).arm(-1.30f, .05f, -.15f).wrist(7, -360).camera(0, 0)
                    .at(16).arm(-1.30f, .05f, -.15f).wrist(6, -360)
                    .at(24).guardFirst().wrist(15, -360).build());

    static Frame sample(Key[] keys, float time) {
        if (time <= keys[0].tick) return new Frame(keys[0].values.clone());
        for (int i = 0; i < keys.length - 1; i++) {
            Key a = keys[i], b = keys[i + 1];
            if (time > b.tick) continue;
            float duration = b.tick - a.tick, t = (time - a.tick) / duration;
            float[] result = new float[CHANNELS];
            for (int c = 0; c < CHANNELS; c++) {
                if (a.values[c] == b.values[c]) {
                    result[c] = a.values[c];
                    continue;
                }
                // Monotone cubic Hermite: continuous velocity, no overshoot between keys.
                float m0 = tangent(keys, i, c) * duration, m1 = tangent(keys, i + 1, c) * duration;
                result[c] = (2*t*t*t - 3*t*t + 1) * a.values[c] + (t*t*t - 2*t*t + t) * m0
                        + (-2*t*t*t + 3*t*t) * b.values[c] + (t*t*t - t*t) * m1;
            }
            return new Frame(result);
        }
        return new Frame(keys[keys.length - 1].values.clone());
    }

    private static float tangent(Key[] keys, int i, int c) {
        if (i == 0 || i == keys.length - 1) return 0;
        float before = (keys[i].values[c] - keys[i-1].values[c]) / (keys[i].tick - keys[i-1].tick);
        float after = (keys[i+1].values[c] - keys[i].values[c]) / (keys[i+1].tick - keys[i].tick);
        return before * after <= 0 ? 0 : 2 * before * after / (before + after);
    }

    static float wrapDegrees(float degrees) {
        float wrapped = degrees % 360;
        if (wrapped >= 180) wrapped -= 360;
        if (wrapped < -180) wrapped += 360;
        return wrapped;
    }

    private static float[] values(float armX, float armY, float armZ, float pitch, float roll) {
        float[] v = new float[CHANNELS];
        v[ARM_X] = armX; v[ARM_Y] = armY; v[ARM_Z] = armZ;
        v[WRIST_PITCH] = pitch; v[WRIST_ROLL] = roll;
        return v;
    }

    private static Builder from(float[] start) { return new Builder(start == null ? new float[CHANNELS] : start); }

    /** Keys inherit the previous key, so a track only states what moves. */
    private static final class Builder {
        private final java.util.List<Key> keys = new java.util.ArrayList<>();
        private float[] current;
        private float tick = -1;

        Builder(float[] start) { current = start.clone(); }

        Builder at(float time) {
            flush();
            tick = time;
            current = current.clone();
            return this;
        }

        Builder arm(float x, float y, float z) { return set(ARM_X, x).set(ARM_Y, y).set(ARM_Z, z); }
        Builder wrist(float pitch, float roll) { return set(WRIST_PITCH, pitch).set(WRIST_ROLL, roll); }
        Builder support(float x, float y, float z, float weight) {
            return set(SUPPORT_X, x).set(SUPPORT_Y, y).set(SUPPORT_Z, z).set(SUPPORT_WEIGHT, weight);
        }
        Builder shoulder(float y, float z) { return set(SHOULDER_Y, y).set(SHOULDER_Z, z); }
        Builder body(float yaw, float pitch) { return set(BODY_YAW, yaw).set(BODY_PITCH, pitch); }
        Builder camera(float pitch, float yaw) { return set(CAMERA_PITCH, pitch).set(CAMERA_YAW, yaw); }
        Builder guardThird() { current = GUARD_THIRD.clone(); return this; }
        Builder guardFirst() { current = GUARD_FIRST.clone(); return this; }

        private Builder set(int channel, float value) { current[channel] = value; return this; }

        private void flush() { if (tick >= 0) keys.add(new Key(tick, current)); }

        Key[] build() {
            flush();
            tick = -1;
            return keys.toArray(Key[]::new);
        }
    }

    private WandKeyframes() { }
}
