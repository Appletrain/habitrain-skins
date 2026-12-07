package com.mike.habitrainskins.client.claw;

/**
 * Tick-based draw, upward cut, ring catch and held blade inspection.
 *
 * <p>An ordinary swing plays the whole cut including its anticipation. A charged
 * release already <i>is</i> the anticipation (the charge coils the guard into the
 * same load), so it enters the cut at the strike instead of dipping a second time.</p>
 */
public final class ClawTimeline {
    public static final int CHARGE_TICKS = 8;
    public static final int MIN_CHARGE_TICKS = 3;
    public static final int DRAW_TICKS = 27;
    public static final int CUT_PEAK = 6;
    /** Attack age set on a charged release; the first rendered frame is already in the tense hold. */
    public static final int RELEASE_AGE = 4;
    /** Ticks at full charge before the held blade starts to tremble. */
    private static final float TREMOR_DELAY = 3;
    public static final int INSPECT_START = 28;
    public static final int INSPECT_HOLD_START = INSPECT_START + 16;
    public static final int INSPECT_HOLD_END = INSPECT_HOLD_START + 84;
    public static final int ATTACK_TICKS = INSPECT_HOLD_END + 14;
    /** Ignore the server swing that immediately follows a charged release. */
    private static final int ECHO_TICKS = 6;

    private float equip, previousEquip, charge, previousCharge;
    private int drawAge;
    private int attackAge = ATTACK_TICKS + 1;
    private int sinceRelease = ECHO_TICKS + 1;
    private boolean wasUsing, wasSwinging;
    private int useTicks, previousSwingTime, fullTicks;
    private Pose transitionFrom;
    private CameraMotion transitionFromCamera;
    private int transitionAge;
    private float transitionDuration;
    private float cachedPartial = Float.NaN;
    private int cachedRevision = -1;
    private Pose cachedPose;

    public void tick(boolean using, boolean swinging, int swingTime) {
        tick(using, swinging, swingTime, false);
    }

    /** Keep an accepted local charge through the upstream knife's automatic use restart. */
    public void tick(boolean using, boolean swinging, int swingTime, boolean useHeld) {
        using |= useHeld && wasUsing;
        Pose before = pose(1);
        CameraMotion beforeCamera = cameraMotion(1);
        cachedPartial = Float.NaN;
        previousEquip = equip;
        previousCharge = charge;
        equip = Math.min(1, equip + 1f / 5);
        charge = Math.max(0, Math.min(1, charge + (using ? 1f / CHARGE_TICKS : -1f / 6)));
        if (drawAge <= DRAW_TICKS) drawAge++;
        if (attackAge <= ATTACK_TICKS) attackAge++;
        if (sinceRelease <= ECHO_TICKS) sinceRelease++;
        fullTicks = using && charge >= 1 ? fullTicks + 1 : 0;
        if (transitionFrom != null && ++transitionAge > transitionDuration + 1) {
            transitionFrom = null;
            transitionFromCamera = null;
        }

        boolean released = wasUsing && !using && useTicks >= MIN_CHARGE_TICKS;
        boolean swingStarted = swinging && (!wasSwinging || swingTime < previousSwingTime);
        if (released || (swingStarted && !using && sinceRelease > ECHO_TICKS && attackAge >= ECHO_TICKS)) {
            // A new cut can interrupt the draw or any part of the inspection.
            transition(before, beforeCamera, released ? 1.5f : 2);
            drawAge = DRAW_TICKS + 1;
            attackAge = released ? RELEASE_AGE : 0;
            if (released) sinceRelease = 0;
        } else if (using && !wasUsing && attackAge >= ECHO_TICKS && attackAge <= ATTACK_TICKS) {
            transition(before, beforeCamera, 4);
            attackAge = ATTACK_TICKS + 1;
        }
        useTicks = using ? useTicks + 1 : 0;
        wasUsing = using;
        wasSwinging = swinging;
        previousSwingTime = swingTime;
    }

    private void transition(Pose from, CameraMotion camera, float duration) {
        transitionFrom = from;
        transitionFromCamera = camera;
        transitionAge = 0;
        transitionDuration = duration;
    }

    /**
     * The view sinks slightly with the load, is yanked up-right with the strike and peaks
     * on the hard stop, then swings back once past centre before settling.
     */
    public CameraMotion cameraMotion(float partial) {
        float age = attackAge > ATTACK_TICKS ? -1 :
                Math.max(0, attackAge - 1 + Math.max(0, Math.min(1, partial)));
        CameraMotion target = age < 0 ? CameraMotion.ZERO : kick(age);
        if (transitionFromCamera == null) return target;
        float blend = smooth((transitionAge - 1 + Math.max(0, Math.min(1, partial)))
                / transitionDuration);
        return CameraMotion.blend(transitionFromCamera, target, blend);
    }

    private static CameraMotion kick(float age) {
        float load = window(age, .8f, ClawKeyframes.STRIKE_START, 4.2f);
        float impulse;
        if (age < ClawKeyframes.IMPACT) {
            // Accelerating like the arm, so the kick lands on the stop, not the button.
            float t = Math.max(0, (age - ClawKeyframes.STRIKE_START)
                    / (ClawKeyframes.IMPACT - ClawKeyframes.STRIKE_START));
            impulse = t * t;
        } else {
            // One damped swing: back past centre around the drop, then fade to rest.
            float after = age - ClawKeyframes.IMPACT;
            impulse = (float) (Math.exp(-after / 3.2) * Math.cos(after * Math.PI / 8.5))
                    * (1 - smooth((after - 7) / 6));
        }
        return new CameraMotion(-.15f * load + 1.1f * impulse, .35f * load - 1.7f * impulse);
    }

    public Pose pose(float partial) {
        float p = Math.max(0, Math.min(1, partial));
        int rev = com.mike.habitrainskins.client.motion.MotionProfiles.revision();
        if (cachedPose != null && p == cachedPartial && rev == cachedRevision) {
            return cachedPose;
        }
        float draw = drawAge > DRAW_TICKS ? -1 : Math.max(0, drawAge - 1 + p);
        float age = attackAge > ATTACK_TICKS ? -1 : Math.max(0, attackAge - 1 + p);

        // Reference draw: hand rises from the lower right, rolls the knife on its ring,
        // catches the handle and settles into the low reverse guard.
        float drawLift = draw < 0 ? 0 : window(draw, 2, 7, 21);
        float drawRoll = draw < 0 ? 0 : smooth((draw - 5) / 6);
        float drawRing = draw < 0 ? 0 : plateau(draw, 3, 5, 11, 15);

        // Coiled load and tense hold, snapping rising cut, hang, then a weighted recovery.
        float windup = age < 0 ? 0 : window(age, .8f, ClawKeyframes.STRIKE_START, 4.5f);
        float slash = age < 0 ? 0 : plateau(age, ClawKeyframes.STRIKE_START, ClawKeyframes.IMPACT, 10, 19.3f);
        float recoil = age < 0 ? 0 : window(age, 11.2f, 15.8f, 22);

        // Inspection begins from the recovered cut. A single ring roll exposes the
        // blade face; the hand then holds it steadily in front of the player.
        float inspectAge = age - INSPECT_START;
        float inspectLift = age < 0 ? 0 : window(inspectAge, 0, 6, 16);
        float inspectRoll = age < 0 ? 0 : smooth((inspectAge - 5) / 7);
        float inspectRing = age < 0 ? 0 : plateau(inspectAge, 2, 5, 12, 16);
        float inspectHold = age < 0 ? 0 : plateau(age, INSPECT_START + 12, INSPECT_HOLD_START,
                INSPECT_HOLD_END, ATTACK_TICKS);

        float currentCharge = smooth(lerp(previousCharge, charge, p));
        // A gentle half-second vertical cycle, eased in and kept at a fixed amplitude.
        float held = fullTicks <= 0 ? 0 : fullTicks - 1 + p;
        float strain = smooth((held - TREMOR_DELAY) / 6);
        float tremor = strain * (float) Math.sin((held - TREMOR_DELAY) * Math.PI * 2 / 10);
        Pose target = new Pose(smooth(lerp(previousEquip, equip, p)),
                currentCharge, drawLift, drawRoll, drawRing,
                windup, slash, recoil, inspectLift, inspectRoll, inspectRing, inspectHold,
                ClawKeyframes.sample(draw, age, currentCharge, tremor));
        Pose resolved;
        if (transitionFrom == null) {
            resolved = target;
        } else {
            float blend = smooth((transitionAge - 1 + p) / transitionDuration);
            resolved = Pose.blend(transitionFrom, target, blend);
        }
        cachedPartial = p;
        cachedRevision = rev;
        cachedPose = resolved;
        return resolved;
    }

    private static float window(float age, float start, float peak, float end) {
        return smooth((age - start) / (peak - start)) * (1 - smooth((age - peak) / (end - peak)));
    }

    private static float plateau(float age, float riseStart, float riseEnd,
            float fallStart, float fallEnd) {
        return smooth((age - riseStart) / (riseEnd - riseStart))
                * (1 - smooth((age - fallStart) / (fallEnd - fallStart)));
    }

    public static float smooth(float value) {
        float t = Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static float lerpTurn(float a, float b, float t) {
        float delta = b - a;
        delta -= (float) Math.floor(delta + .5f);
        return a + delta * t;
    }

    /** Offsets in degrees. Yaw is mirrored for a claw held in the left hand. */
    public record CameraMotion(float yaw, float pitch) {
        public static final CameraMotion ZERO = new CameraMotion(0, 0);

        private static CameraMotion blend(CameraMotion a, CameraMotion b, float t) {
            return new CameraMotion(lerp(a.yaw, b.yaw, t), lerp(a.pitch, b.pitch, t));
        }
    }

    /** Rolls are full rotations; ringGrip seats the hollow ring on the palm during inspection. */
    public record Pose(float equip, float charge, float drawLift, float drawRoll, float drawRing,
                       float windup, float slash, float recoil, float inspectLift,
                       float inspectRoll, float inspectRing, float inspectHold, ClawKeyframes.Frame frame) {
        public static final Pose UNEQUIPPED = new Pose(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, ClawKeyframes.IDLE);
        public static final Pose IDLE = new Pose(1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, ClawKeyframes.IDLE);

        public float ringGrip() { return Math.max(drawRing, Math.max(inspectRing, inspectHold)); }

        private static Pose blend(Pose a, Pose b, float t) {
            return new Pose(b.equip, b.charge,
                    lerp(a.drawLift, b.drawLift, t), lerpTurn(a.drawRoll, b.drawRoll, t),
                    lerp(a.drawRing, b.drawRing, t), lerp(a.windup, b.windup, t),
                    lerp(a.slash, b.slash, t), lerp(a.recoil, b.recoil, t),
                    lerp(a.inspectLift, b.inspectLift, t),
                    lerpTurn(a.inspectRoll, b.inspectRoll, t),
                    lerp(a.inspectRing, b.inspectRing, t),
                    lerp(a.inspectHold, b.inspectHold, t), ClawKeyframes.Frame.blend(a.frame, b.frame, t));
        }
    }
}
