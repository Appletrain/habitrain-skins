package com.mike.habitrainskins.client.knife;

/** Tick-based draw, held charge and attack -> inspect -> idle, including interrupted poses. */
public final class McsKnifeTimeline {
    public static final float BLEND_SECONDS = .12f;
    public static final int CHARGE_TICKS = 8;
    public static final String CHARGE_CLIP = "charge";
    public static final String CHARGED_ATTACK_CLIP = "charge_release";
    public static final float CHARGED_ATTACK_SECONDS = .65f;
    private static final float RELEASE_BLEND_SECONDS = .05f;
    private static final int RELEASE_SWING_GUARD_TICKS = 6;
    private final float drawLength, attackLength, inspectLength;
    private boolean attacking, chargedAttack, charging, returning, wasSwinging;
    private int ticks, lastSwing = -1, heldTicks, chargeDuration = CHARGE_TICKS, swingGuard;
    private float charge, previousCharge, blendSeconds = BLEND_SECONDS;
    private Frame interrupted;

    public McsKnifeTimeline(float drawLength, float attackLength, float inspectLength) {
        this.drawLength = drawLength;
        this.attackLength = attackLength;
        this.inspectLength = inspectLength;
    }

    public void tick(boolean swinging, int swingTime) {
        tick(false, 0, CHARGE_TICKS, swinging, swingTime);
    }

    public void tick(boolean using, int useTicks, int maxChargeTicks, boolean swinging, int swingTime) {
        Frame outgoing = frame(1);
        ticks++;
        boolean newSwing = swinging && (!wasSwinging || swingTime < lastSwing);
        if (using) {
            if (!charging) {
                begin(outgoing, BLEND_SECONDS);
                charging = true;
                attacking = chargedAttack = returning = false;
                charge = previousCharge = 0;
            }
            chargeDuration = Math.max(1, maxChargeTicks);
            heldTicks = Math.max(0, useTicks);
            previousCharge = charge;
            charge = Math.min(1, heldTicks / (float) chargeDuration);
            swingGuard = 0;
        } else if (charging) {
            charging = false;
            // Upstream KnifeItem requires strictly more than its 8/4 tick threshold.
            if (heldTicks > chargeDuration) {
                begin(outgoing, RELEASE_BLEND_SECONDS);
                attacking = chargedAttack = true;
                swingGuard = RELEASE_SWING_GUARD_TICKS;
            } else {
                begin(outgoing, BLEND_SECONDS);
                returning = true;
                attacking = false;
                swingGuard = RELEASE_SWING_GUARD_TICKS;
            }
        } else if (newSwing && swingGuard == 0) {
            begin(outgoing, BLEND_SECONDS);
            attacking = true;
            chargedAttack = false;
            returning = false;
        }
        if (ticks / 20f >= blendSeconds) interrupted = null;
        if (!using && swingGuard > 0) swingGuard--;
        wasSwinging = swinging;
        lastSwing = swingTime;
    }

    private void begin(Frame outgoing, float duration) {
        interrupted = outgoing;
        blendSeconds = duration;
        ticks = 0;
    }

    public Frame frame(float partial) {
        float p = Math.max(0, Math.min(1, partial));
        float time = (ticks + p) / 20f;
        Frame frame;
        if (charging) {
            float progress = previousCharge + (charge - previousCharge) * p;
            float heldSeconds = Math.max(0, (heldTicks - 1 + p - chargeDuration) / 20f);
            frame = new Frame(CHARGE_CLIP, progress, null, 1, heldSeconds);
        } else if (returning) frame = Frame.IDLE;
        else if (!attacking) frame = time < drawLength ? new Frame("draw", time, null, 1)
                : transition(Frame.IDLE, new Frame("draw", drawLength, null, 1), time - drawLength);
        else {
            float length = chargedAttack ? CHARGED_ATTACK_SECONDS : attackLength;
            String clip = chargedAttack ? CHARGED_ATTACK_CLIP : "melee_push";
            if (time < length) frame = new Frame(clip, time, null, 1);
            else if (time < length + inspectLength)
                frame = transition(new Frame("inspect", time - length, null, 1),
                        new Frame(clip, length, null, 1), time - length);
            else frame = transition(Frame.IDLE, new Frame("inspect", inspectLength, null, 1),
                        time - length - inspectLength);
        }
        return interrupted != null ? transition(frame, interrupted, time, blendSeconds) : frame;
    }

    private static Frame transition(Frame target, Frame previous, float seconds) {
        return transition(target, previous, seconds, BLEND_SECONDS);
    }

    private static Frame transition(Frame target, Frame previous, float seconds, float duration) {
        if (seconds >= duration) return target;
        float t = Math.max(0, seconds / duration);
        return new Frame(target.clip, target.seconds, previous, t * t * (3 - 2 * t), target.heldSeconds);
    }

    public record Frame(String clip, float seconds, Frame previous, float blend, float heldSeconds) {
        public Frame(String clip, float seconds, Frame previous, float blend) {
            this(clip, seconds, previous, blend, 0);
        }
        public static final Frame IDLE = new Frame("static_idle", 0, null, 1);
    }
}
