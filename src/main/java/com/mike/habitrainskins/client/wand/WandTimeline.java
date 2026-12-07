package com.mike.habitrainskins.client.wand;

import static com.mike.habitrainskins.client.wand.WandKeyframes.*;

/**
 * 20 Hz 状态 + 渲染帧插值；纯数值类，暂停时不会被墙钟推进。
 *
 * <p>Clips: draw → guard; hold use to gather and cock the staff overhead; release to
 * smash (a short press only lowers it); an ordinary swing sweeps; a confirmed kill
 * ends the smash with a twirl. Any interruption blends from the pose on screen.</p>
 */
public final class WandTimeline {
    public static final int KILL_TICKS = 38;
    // SRE's ordinary knife needs 8 ticks of preparation. Finish the visual build
    // in 6 ticks; these are fixed art timings, never a query of role cooldowns.
    public static final int CHARGE_TICKS = CHARGE_READY;
    /** Shorter presses lower the staff instead of striking. */
    public static final int MIN_CHARGE_TICKS = 4;
    public static final int BURST_TICKS = 6;
    public static final float CHARGED_SPEED = 24;
    /** SRE releases first and then broadcasts the contact swing; ignore that echo. */
    private static final int ECHO_TICKS = 8;
    /** A kill confirmed during the smash waits for the follow-through before the twirl. */
    private static final int FLOURISH_AFTER = 7;
    private static final float BREATH_PERIOD = 64;

    public enum Clip {
        DRAW, IDLE, CHARGE, SMASH, SWEEP, FLOURISH;

        final String thirdTrack = name().toLowerCase(java.util.Locale.ROOT) + "_third";
        final String firstTrack = name().toLowerCase(java.util.Locale.ROOT) + "_first";
    }

    private Clip clip = Clip.DRAW;
    private int clipAge, life;
    private float charge, previousCharge, equip, previousEquip;
    private float chargeProgress, burstStrength;
    private double rotorSpeed = 1, previousRotorSpeed = 1;
    private double rotorTime, previousRotorTime;
    private boolean wasCharging, wasSwinging, killPending;
    private int chargeTicks, previousSwingTime;
    private int sinceRelease = ECHO_TICKS + 1;
    private int killAge = KILL_TICKS + 1;
    private int burstAge = BURST_TICKS + 1;
    private Pose transitionFrom;
    private int transitionAge;
    private float transitionDuration;
    private float cachedPartial = Float.NaN;
    private int cachedRevision = -1;
    private Pose cachedPose;

    public void tick(boolean charging) {
        tick(charging, false, 0);
    }

    public void tick(boolean charging, boolean swinging, int swingTime) {
        Pose before = pose(1);
        cachedPartial = Float.NaN;
        previousCharge = charge;
        previousEquip = equip;
        equip = Math.min(1, equip + 1f / 3);
        chargeProgress = Math.max(0, Math.min(1, chargeProgress
                + (charging ? 1f / CHARGE_TICKS : -1f / 7)));
        charge = smooth(chargeProgress);
        // Integrate speed instead of multiplying world age by charge (which jumps
        // the rings to a different angle on every raise/release).
        previousRotorSpeed = rotorSpeed;
        previousRotorTime = rotorTime;
        rotorSpeed = 1 + 1.5f * smooth(equip) + (CHARGED_SPEED - 2.5f) * charge;
        rotorTime += (previousRotorSpeed + rotorSpeed) * .5;
        life++;
        clipAge++;
        if (burstAge <= BURST_TICKS) burstAge++;
        if (killAge <= KILL_TICKS) killAge++;
        if (sinceRelease <= ECHO_TICKS) sinceRelease++;
        if (transitionFrom != null && ++transitionAge > transitionDuration + 1) transitionFrom = null;

        // Finished clips hold the guard they were authored to end on.
        if (clip != Clip.IDLE && clip != Clip.CHARGE && clipAge - 1 >= length(clip)) clip = Clip.IDLE;
        if (clip == Clip.SMASH && killPending && clipAge - 1 >= FLOURISH_AFTER) {
            killPending = false;
            start(Clip.FLOURISH, before, 3);
        }

        boolean swingStarted = swinging && (!wasSwinging || swingTime < previousSwingTime);
        if (charging && !wasCharging) {
            start(Clip.CHARGE, before, 2);
        } else if (!charging && wasCharging && clip == Clip.CHARGE) {
            if (chargeTicks >= MIN_CHARGE_TICKS) {
                start(Clip.SMASH, before, 1);
                sinceRelease = 0;
                // The crystal bursts on the impact frame, not on the button release.
                burstAge = 1 - (int) SMASH_IMPACT;
            } else {
                // A cancelled raise only lowers the staff with a small spark.
                start(Clip.IDLE, before, 5);
                burstAge = 1;
            }
            burstStrength = .2f + .8f * previousCharge;
        } else if (swingStarted && !charging && sinceRelease > ECHO_TICKS
                && !(clip == Clip.SWEEP && clipAge < 5)) {
            start(Clip.SWEEP, before, 1.5f);
        }
        chargeTicks = charging ? chargeTicks + 1 : 0;
        wasCharging = charging;
        wasSwinging = swinging;
        previousSwingTime = swingTime;
    }

    public void killed() {
        Pose before = pose(1);
        cachedPartial = Float.NaN;
        killAge = 0;
        if (clip == Clip.SMASH && clipAge - 1 < FLOURISH_AFTER) killPending = true;
        else if (clip != Clip.CHARGE) start(Clip.FLOURISH, before, 3);
    }

    private void start(Clip next, Pose from, float duration) {
        clip = next;
        // Age 1 samples the new clip from time 0 on the very next frame.
        clipAge = 1;
        killPending = false;
        transitionFrom = from;
        transitionAge = 1;
        transitionDuration = duration;
    }

    public Clip clip() { return clip; }

    private static float length(Clip clip) {
        return switch (clip) {
            case DRAW -> DRAW.length();
            case SMASH -> SMASH.length();
            case SWEEP -> SWEEP.length();
            case FLOURISH -> FLOURISH.length();
            default -> Float.MAX_VALUE;
        };
    }

    public Pose pose(float partial) {
        float p = Math.max(0, Math.min(1, partial));
        int rev = com.mike.habitrainskins.client.motion.MotionProfiles.revision();
        if (cachedPose != null && p == cachedPartial && rev == cachedRevision) {
            return cachedPose;
        }
        float age = Math.max(0, killAge - 1 + p);
        float flare = smooth(age / 5) * (1 - smooth((age - 7) / 31));
        float wave = smooth(age / 28);
        // A scheduled burst has a negative age until the impact frame; it stays dark until then.
        float burst = Math.max(0, burstAge - 1 + p);
        float time = Math.max(0, clipAge - 1 + p);
        Frame third, first;
        switch (clip) {
            case DRAW -> { third = sample(DRAW.third(), time); first = sample(DRAW.first(), time); }
            case CHARGE -> {
                third = sample(CHARGE.third(), Math.min(time, CHARGE_READY));
                first = sample(CHARGE.first(), Math.min(time, CHARGE_READY));
                // Holding past full tension: the staff keeps coiling back and trembles.
                float hold = Math.max(0, time - CHARGE_READY);
                float amount = smooth(hold / 16);
                float shake = .018f * amount * ((float) Math.sin(time * 2.3) + .6f * (float) Math.sin(time * 3.9 + 1.3));
                float coil = .07f * smooth(hold / 30);
                third = third.add(ARM_X, shake - coil).add(ARM_Z, .6f * shake)
                        .add(WRIST_PITCH, 60 * shake);
                first = first.add(ARM_X, .7f * shake - .5f * coil).add(ARM_Z, .4f * shake)
                        .add(WRIST_PITCH, 45 * shake + 8 * coil);
            }
            case SMASH -> { third = sample(SMASH.third(), time); first = sample(SMASH.first(), time); }
            case SWEEP -> { third = sample(SWEEP.third(), time); first = sample(SWEEP.first(), time); }
            case FLOURISH -> { third = sample(FLOURISH.third(), time); first = sample(FLOURISH.first(), time); }
            default -> { third = GUARD_THIRD_FRAME; first = GUARD_FIRST_FRAME; }
        }
        if (com.mike.habitrainskins.client.motion.MotionProfiles.hasTrack("astral_wand", clip.thirdTrack)) {
            third = new Frame(com.mike.habitrainskins.client.motion.MotionProfiles.sample(
                    "astral_wand", clip.thirdTrack, time, third.values()));
        }
        if (com.mike.habitrainskins.client.motion.MotionProfiles.hasTrack("astral_wand", clip.firstTrack)) {
            first = new Frame(com.mike.habitrainskins.client.motion.MotionProfiles.sample(
                    "astral_wand", clip.firstTrack, time, first.values()));
        }
        // A slow breath keeps the guard alive; it is small enough to ride on every clip.
        float breath = (float) Math.sin((life - 1 + p) * 2 * Math.PI / BREATH_PERIOD);
        third = third.add(ARM_X, .025f * breath).add(WRIST_PITCH, -1.5f * breath);
        first = first.add(ARM_X, .018f * breath).add(WRIST_PITCH, -1.2f * breath);
        if (transitionFrom != null) {
            float blend = smooth((transitionAge - 1 + p) / transitionDuration);
            third = Frame.blend(transitionFrom.third, third, blend);
            first = Frame.blend(transitionFrom.first, first, blend);
        }
        Pose resolved = new Pose(lerp(previousCharge, charge, p), smooth(lerp(previousEquip, equip, p)),
                flare, wave, previousRotorTime + (rotorTime - previousRotorTime) * p
                        + .5 * (rotorSpeed - previousRotorSpeed) * p * (p - 1),
                burst, burstStrength, third, first);
        cachedPartial = p;
        cachedRevision = rev;
        cachedPose = resolved;
        return resolved;
    }

    public static float smooth(float value) {
        float t = Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    /** Degrees; yaw is authored for a right hand and mirrored by the caller. */
    public record CameraMotion(float yaw, float pitch) {
        public static final CameraMotion ZERO = new CameraMotion(0, 0);
    }

    public record Pose(float charge, float equip, float flare, float wave, double rotorTime,
                       float burstAge, float burstStrength, Frame third, Frame first) {
        public static final Pose IDLE = new Pose(0, 1, 0, 1, 0, BURST_TICKS, 0,
                GUARD_THIRD_FRAME, GUARD_FIRST_FRAME);
        public static final Pose UNEQUIPPED = new Pose(0, 0, 0, 1, 0, BURST_TICKS, 0,
                GUARD_THIRD_FRAME, GUARD_FIRST_FRAME);

        public Frame frame(boolean firstPerson) { return firstPerson ? first : third; }

        public CameraMotion camera() {
            return new CameraMotion(first.get(CAMERA_YAW), first.get(CAMERA_PITCH));
        }

        public float burst() {
            return burstStrength * smooth(burstAge / .6f)
                    * (1 - smooth((burstAge - 1) / (BURST_TICKS - 1)));
        }

        public float burstTravel() { return 1 - (float)Math.pow(1 - Math.min(1, burstAge / BURST_TICKS), 3); }

        public float rotorAngle(float degreesPerTick) {
            return (float)((rotorTime * degreesPerTick) % 360);
        }
    }
}
