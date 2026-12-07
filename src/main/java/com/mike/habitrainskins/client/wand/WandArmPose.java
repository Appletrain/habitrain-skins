package com.mike.habitrainskins.client.wand;

import com.mike.habitrainskins.client.PoseMath;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static com.mike.habitrainskins.client.wand.WandKeyframes.*;

/** Staff arm and free-hand poses, mirrored per arm. ModelPart applies Euler rotations in Z/Y/X order. */
public final class WandArmPose {
    private WandArmPose() { }

    public static Vector3f holding(boolean right, float pitch, float yaw, WandTimeline.Pose motion) {
        return arm(right, pitch, yaw, motion.third());
    }

    public static Vector3f firstPerson(boolean right, float pitch, float yaw, WandTimeline.Pose motion) {
        return arm(right, pitch, yaw, motion.first());
    }

    /** The empty other hand: aims and counterbalances, authored as a right arm. */
    public static Vector3f support(boolean right, float pitch, float yaw, WandKeyframes.Frame frame) {
        float sign = right ? 1 : -1;
        return aim(pitch, yaw, frame.get(SUPPORT_X), sign * frame.get(SUPPORT_Y), sign * frame.get(SUPPORT_Z));
    }

    private static Vector3f arm(boolean right, float pitch, float yaw, WandKeyframes.Frame frame) {
        float sign = right ? 1 : -1;
        return aim(pitch, yaw, frame.get(ARM_X), sign * frame.get(ARM_Y), sign * frame.get(ARM_Z));
    }

    public static float wristPitchDegrees(boolean firstPerson, WandTimeline.Pose motion) {
        return motion.frame(firstPerson).get(WRIST_PITCH);
    }

    public static float wristRollDegrees(boolean firstPerson, WandTimeline.Pose motion) {
        return motion.frame(firstPerson).get(WRIST_ROLL);
    }

    private static Vector3f aim(float pitch, float yaw, float x, float y, float z) {
        // Compose view rotation once, before the mirrored pose. Adding yaw directly
        // to Z/Y/X Euler angles skews the guard when the view pitches and turns.
        return euler(new Quaternionf().rotationY(yaw).rotateX(pitch).rotateZYX(z, y, x));
    }

    public static Vector3f blend(Vector3f original, Vector3f target, float weight) {
        return euler(new Quaternionf().rotationZYX(original.z, original.y, original.x)
                .slerp(new Quaternionf().rotationZYX(target.z, target.y, target.x),
                        Math.max(0, Math.min(1, weight))));
    }

    private static Vector3f euler(Quaternionf q) {
        return PoseMath.zyxEuler(q);
    }
}
