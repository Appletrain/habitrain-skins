package com.mike.habitrainskins.client.claw;

import com.mike.habitrainskins.client.PoseMath;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 爪刀的手臂姿态：低位反握、抬手切刀、右上挑切与掌前检视。
 *
 * <p>单位是弧度。{@code ModelPart} 按 Z/Y/X 顺序应用欧拉角；视线旋转在镜像姿态
 * <b>之前</b>合成一次，否则抬头/转头会让护势歪掉（与苍星织梦同一套做法）。</p>
 */
public final class ClawArmPose {
    private ClawArmPose() { }

    public static Vector3f holding(boolean right, float pitch, float yaw, ClawTimeline.Pose motion) {
        var arm = motion.frame().knife();
        float sign = right ? 1 : -1;
        return aim(pitch, yaw, arm.rx(), sign * arm.ry(), sign * arm.rz());
    }

    public static Vector3f firstPerson(boolean right, float pitch, float yaw, ClawTimeline.Pose motion) {
        return cameraRotation(right, pitch, motion.frame().knife());
    }

    public static Vector3f support(boolean right, float pitch, float yaw, ClawTimeline.Pose motion) {
        return cameraRotation(right, pitch, motion.frame().support());
    }

    private static Vector3f cameraRotation(boolean right, float pitch, ClawKeyframes.Arm arm) {
        float sign = right ? 1 : -1;
        // Camera pitch is composed once; body yaw must never move the camera hands.
        return euler(new Quaternionf().rotationX(pitch)
                .rotateZYX(sign * arm.rz(), sign * arm.ry(), arm.rx()));
    }

    public static Vector3f supportPosition(boolean right, ClawTimeline.Pose motion) {
        var arm = motion.frame().support();
        return new Vector3f((right ? 1 : -1) * arm.x(), arm.y(), arm.z());
    }

    /** Camera shoulder follows the authored sweep; world shoulders retain their anatomical anchor. */
    public static Vector3f position(boolean right, boolean firstPerson, ClawTimeline.Pose motion) {
        var arm = motion.frame().knife();
        float sign = right ? 1 : -1;
        if (firstPerson) return new Vector3f(sign * arm.x(), arm.y(), arm.z());
        var idle = ClawKeyframes.IDLE.knife();
        return new Vector3f(sign * (-5 + .18f * (arm.x() - idle.x())),
                .32f * (arm.y() - idle.y()), .25f * (arm.z() - idle.z()));
    }

    /**
     * Third-person torso offsets (pitch lean, yaw twist) in radians, mirrored for the left
     * hand. Positive lean is forward; positive twist unwinds the torso toward the cut.
     */
    public static Vector3f torso(boolean right, ClawTimeline.Pose motion) {
        var body = motion.frame().body();
        return new Vector3f(motion.equip() * body.pitch(), (right ? 1 : -1) * motion.equip() * body.yaw(), 0);
    }

    /**
     * Additive rotation for the empty arm in third person: it counter-swings against the
     * knife, forward in the load, yanked back and slightly out with the strike.
     */
    public static Vector3f freeArm(boolean right, ClawTimeline.Pose motion) {
        float swing = motion.equip() * motion.frame().body().freeArm();
        return new Vector3f(swing, 0, (right ? 1 : -1) * .3f * Math.max(0, swing));
    }

    /** Move camera arms down with a lowered gaze so their shoulders stay near the visible torso. */
    public static float cameraPitchDrop(float pitch) {
        return 3.0f * Math.max(-1.0f, Math.min(1.0f, pitch));
    }

    private static Vector3f aim(float pitch, float yaw, float x, float y, float z) {
        // 先合成视线旋转，再镜像护势：把 yaw 直接加进 Z/Y/X 会歪掉护势。
        return euler(new Quaternionf().rotationY(yaw).rotateX(pitch).rotateZYX(z, y, x));
    }

    public static Vector3f blend(Vector3f original, Vector3f target, float weight) {
        return euler(new Quaternionf().rotationZYX(original.z, original.y, original.x)
                .slerp(new Quaternionf().rotationZYX(target.z, target.y, target.x),
                        Math.max(0, Math.min(1, weight))));
    }

    /** 显式 Z/Y/X 分解：随包 JOML 的 getEulerAnglesZYX 在复合视角下不可靠。 */
    private static Vector3f euler(Quaternionf q) {
        return PoseMath.zyxEuler(q);
    }
}
