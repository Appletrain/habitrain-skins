package com.mike.habitrainskins.client.knife;

import com.mike.habitrainskins.client.PoseMath;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Anatomical world-model poses, sampled from the same clock as the source camera rig. */
public final class McsKnifeThirdPersonPose {
    private McsKnifeThirdPersonPose() { }

    public record Rotation(float x, float y, float z) {
        public static final Rotation ZERO = new Rotation(0, 0, 0);

        public Quaternionf quaternion() { return new Quaternionf().rotationZYX(z, y, x); }

        public Rotation mirror() { return new Rotation(x, -y, -z); }

        public Rotation aim(float pitch, float yaw) {
            return rotation(new Quaternionf().rotationY(yaw).rotateX(pitch).mul(quaternion()));
        }

        public static Rotation blend(Rotation from, Rotation to, float weight) {
            return rotation(from.quaternion().slerp(to.quaternion(), clamp(weight)));
        }
    }

    public record Pose(Rotation arm, Rotation item, float lean, float twist,
                       float freeArm, float equip, float locomotion) {
        public Pose mirror() {
            return new Pose(arm.mirror(), item.mirror(), lean, -twist, freeArm, equip, locomotion);
        }
    }

    private static final Pose IDLE = pose(-.48f, -.12f, .12f, 0, 0, 0, 0, 0, 1);
    private static final Pose CT_IDLE = pose(-.62f, -.18f, .16f, 0, 0, 0, 0, 0, 1);
    private static final Pose DRAW_LOW = pose(.18f, .10f, .18f, 0, -.12f, -.06f, 0, 0, 0);
    private static final Pose DRAW_HIGH = pose(-1.05f, .10f, .20f, 0, .12f, -.04f, -.08f, -.20f, 0);
    private static final Pose CUT_LOAD = pose(-1.95f, .40f, .30f, 0, .18f, -.04f, -.20f, -.35f, 0);
    private static final Pose CUT_CONTACT = pose(-1.12f, -.50f, -.28f, 0, -.16f, .10f, .24f, .28f, 0);
    private static final Pose CUT_FOLLOW = pose(-.55f, -.62f, -.38f, 0, -.12f, .06f, .16f, .20f, 0);
    // Cant the reverse-grip blade outward, clearing the forearm instead of hiding inside it.
    private static final Pose CHARGE = pose(-2.25f, .22f, .18f, (float) Math.PI, .55f, -.03f, -.18f, -.30f, 0);
    private static final Pose STAB = pose(-1.48f, -.10f, .12f, (float) Math.PI, .35f, .14f, .22f, .35f, 0);
    private static final Pose STAB_FOLLOW = pose(-1.00f, -.30f, -.12f, (float) Math.PI, .45f, .10f, .14f, .25f, 0);
    private static final Pose INSPECT = pose(-1.18f, -.30f, .17f, 0, 0, 0, 0, 0, .20f);
    private static final Pose INSPECT_EDGE = pose(-1.12f, -.24f, .20f, .12f, -.80f, 0, -.03f, 0, .20f);
    private static final Pose INSPECT_BACK = pose(-1.22f, -.35f, .12f, -.12f, .70f, 0, .03f, 0, .20f);

    private static final float[] DRAW_TIMES = {0, .40f, 1};
    private static final float[] CUT_TIMES = {0, .10f, .24f, .42f, .78f, 1};
    private static final float[] STAB_TIMES = {0, McsKnifeRig.STRIKE_SECONDS, .28f, .60f, McsKnifeTimeline.CHARGED_ATTACK_SECONDS};
    private static final float[] INSPECT_TIMES = {0, .10f, .28f, .48f, .66f, .82f, 1};

    private static final Pose[] T_DRAW_TRACK = {DRAW_LOW, DRAW_HIGH, IDLE};
    private static final Pose[] CT_DRAW_TRACK = {DRAW_LOW, DRAW_HIGH, CT_IDLE};
    private static final Pose[] T_CUT_TRACK = {IDLE, CUT_LOAD, CUT_CONTACT, CUT_FOLLOW, IDLE, IDLE};
    private static final Pose[] CT_CUT_TRACK = {CT_IDLE, CUT_LOAD, CUT_CONTACT, CUT_FOLLOW, CT_IDLE, CT_IDLE};
    private static final Pose[] T_STAB_TRACK = {CHARGE, STAB, STAB_FOLLOW, IDLE, IDLE};
    private static final Pose[] CT_STAB_TRACK = {CHARGE, STAB, STAB_FOLLOW, CT_IDLE, CT_IDLE};
    private static final Pose[] T_INSPECT_TRACK = {IDLE, INSPECT, INSPECT_EDGE, INSPECT_BACK, INSPECT_EDGE, INSPECT, IDLE};
    private static final Pose[] CT_INSPECT_TRACK = {CT_IDLE, INSPECT, INSPECT_EDGE, INSPECT_BACK, INSPECT_EDGE, INSPECT, CT_IDLE};

    /** Radians; item rotations act at the baked model's palm-aligned grip. */
    private static Pose pose(float x, float y, float z, float itemX, float itemY,
                             float lean, float twist, float freeArm, float locomotion) {
        return new Pose(new Rotation(x, y, z), new Rotation(itemX, itemY, 0),
                lean, twist, freeArm, 1, locomotion);
    }

    public static Pose sample(McsKnifeTimeline.Frame frame, boolean ct,
                              float drawLength, float attackLength, float inspectLength) {
        Pose idle = ct ? CT_IDLE : IDLE;
        Pose target = switch (frame.clip()) {
            case "draw" -> {
                Pose draw = track(progress(frame.seconds(), drawLength), DRAW_TIMES, ct ? CT_DRAW_TRACK : T_DRAW_TRACK);
                yield new Pose(draw.arm, draw.item, draw.lean, draw.twist, draw.freeArm,
                        smooth(frame.seconds() / .18f), draw.locomotion);
            }
            case "melee_push" -> track(progress(frame.seconds(), attackLength), CUT_TIMES, ct ? CT_CUT_TRACK : T_CUT_TRACK);
            case McsKnifeTimeline.CHARGE_CLIP -> {
                Pose held = blend(idle, CHARGE, smooth(frame.seconds()));
                float tremor = .004f * smooth(frame.heldSeconds() / .20f)
                        * (float) (Math.sin(frame.heldSeconds() * 37) + .35 * Math.sin(frame.heldSeconds() * 53));
                yield new Pose(new Rotation(held.arm.x + tremor, held.arm.y, held.arm.z), held.item,
                        held.lean, held.twist, held.freeArm, held.equip, held.locomotion);
            }
            case McsKnifeTimeline.CHARGED_ATTACK_CLIP -> track(frame.seconds(), STAB_TIMES, ct ? CT_STAB_TRACK : T_STAB_TRACK);
            case "inspect" -> track(progress(frame.seconds(), inspectLength), INSPECT_TIMES, ct ? CT_INSPECT_TRACK : T_INSPECT_TRACK);
            default -> idle;
        };
        return frame.previous() == null ? target
                : blend(sample(frame.previous(), ct, drawLength, attackLength, inspectLength), target, frame.blend());
    }

    private static Pose track(float time, float[] times, Pose[] poses) {
        for (int i = 1; i < times.length; i++) {
            if (time <= times[i]) return blend(poses[i - 1], poses[i],
                    smooth((time - times[i - 1]) / (times[i] - times[i - 1])));
        }
        return poses[poses.length - 1];
    }

    private static Pose blend(Pose from, Pose to, float weight) {
        float t = clamp(weight);
        return new Pose(Rotation.blend(from.arm, to.arm, t), Rotation.blend(from.item, to.item, t),
                lerp(from.lean, to.lean, t), lerp(from.twist, to.twist, t),
                lerp(from.freeArm, to.freeArm, t), lerp(from.equip, to.equip, t),
                lerp(from.locomotion, to.locomotion, t));
    }

    private static float progress(float seconds, float length) { return clamp(seconds / Math.max(.001f, length)); }
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float clamp(float t) { return Math.max(0, Math.min(1, t)); }
    private static float smooth(float t) { return PoseMath.quinticSmooth(t); }

    // ModelPart applies Z/Y/X. Explicit decomposition also handles the reverse-grip half turn.
    private static Rotation rotation(Quaternionf q) {
        Vector3f euler = PoseMath.zyxEuler(q);
        return new Rotation(euler.x, euler.y, euler.z);
    }
}
