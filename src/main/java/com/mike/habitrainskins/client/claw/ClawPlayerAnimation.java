package com.mike.habitrainskins.client.claw;

import com.mike.habitrainskins.EmeraldClawSkin;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Vector3f;

/** 低位反握、切刀、上挑切与检视；空手侧在第一人称配合。 */
public final class ClawPlayerAnimation implements IAnimation {
    private static final FirstPersonConfiguration FIRST_PERSON =
            new FirstPersonConfiguration(true, true, true, true);
    private final AbstractClientPlayer player;

    private ClawPlayerAnimation(AbstractClientPlayer player) { this.player = player; }

    public static void register() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, layers) ->
                layers.addAnimLayer(895, new ClawPlayerAnimation(player)));
    }

    @Override public boolean isActive() {
        return isActive(player);
    }

    public static boolean isActive(AbstractClientPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isSleeping()
                && !player.isFallFlying() && !player.isVisuallySwimming()
                && (EmeraldClawSkin.matches(player.getMainHandItem())
                    || EmeraldClawSkin.matches(player.getOffhandItem()));
    }

    @Override public void setupAnim(float partial) { }

    @Override public Vec3f get3DTransform(String part, TransformType type, float partial, Vec3f original) {
        if (type != TransformType.ROTATION && type != TransformType.POSITION) return original;
        if (part.equals("body") || part.equals("head")) return torso(type, partial, original);
        if (!(part.equals("rightArm") || part.equals("leftArm"))) return original;
        boolean right = part.equals("rightArm");
        InteractionHand hand = (right == (player.getMainArm() == HumanoidArm.RIGHT))
                ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        boolean holdingClaw = EmeraldClawSkin.matches(player.getItemInHand(hand));
        InteractionHand partnerHand = hand == InteractionHand.MAIN_HAND
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        boolean firstPerson = FirstPersonMode.isFirstPersonPass();
        boolean emptyPartner = !holdingClaw && player.getItemInHand(hand).isEmpty()
                && EmeraldClawSkin.matches(player.getItemInHand(partnerHand));
        boolean support = emptyPartner && firstPerson;
        if (!holdingClaw && !emptyPartner) return original;
        // 吃东西、格挡、副手忙时不要抢原版动作。
        if (player.isUsingItem() && !EmeraldClawSkin.matches(player.getUseItem())) return original;
        if (emptyPartner && !firstPerson) {
            // 第三人称空手只叠加反向配重摆臂，保留原版走路摆动。
            if (type != TransformType.ROTATION) return original;
            var motion = ClawAnimation.state(player, partnerHand, partial);
            if (motion == null) return original;
            Vector3f swing = ClawArmPose.freeArm(right, motion);
            return new Vec3f(original.getX() + swing.x, original.getY() + swing.y, original.getZ() + swing.z);
        }
        var motion = ClawAnimation.state(player, support ? partnerHand : hand, partial);
        if (motion == null) return original;
        float pitch = player.getViewXRot(partial) * Mth.DEG_TO_RAD;
        if (type == TransformType.POSITION) {
            Vector3f target = support
                    ? ClawArmPose.supportPosition(right, motion)
                    : ClawArmPose.position(right, firstPerson, motion);
            if (firstPerson) target.y += ClawArmPose.cameraPitchDrop(pitch);
            return new Vec3f(Mth.lerp(motion.equip(), original.getX(), target.x),
                    firstPerson ? Mth.lerp(motion.equip(), original.getY(), target.y)
                            : original.getY() + target.y * motion.equip(),
                    Mth.lerp(motion.equip(), original.getZ(), target.z));
        }
        float yaw = Mth.wrapDegrees(Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot)
                - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)) * Mth.DEG_TO_RAD;
        Vector3f target = support
                ? ClawArmPose.support(right, pitch, yaw, motion)
                : firstPerson
                        ? ClawArmPose.firstPerson(right, pitch, yaw, motion)
                        : ClawArmPose.holding(right, pitch, yaw, motion);
        Vector3f blended = ClawArmPose.blend(
                new Vector3f(original.getX(), original.getY(), original.getZ()), target, motion.equip());
        return new Vec3f(blended.x, blended.y, blended.z);
    }

    /** 第三人称整身扭转/前倾，头部反向抵消，视线不变（与苍星织梦同一做法）。 */
    private Vec3f torso(TransformType type, float partial, Vec3f original) {
        if (type != TransformType.ROTATION || FirstPersonMode.isFirstPersonPass()) return original;
        if (player.isUsingItem() && !EmeraldClawSkin.matches(player.getUseItem())) return original;
        InteractionHand hand = EmeraldClawSkin.matches(player.getMainHandItem()) ? InteractionHand.MAIN_HAND
                : EmeraldClawSkin.matches(player.getOffhandItem()) ? InteractionHand.OFF_HAND : null;
        if (hand == null) return original;
        var motion = ClawAnimation.state(player, hand, partial);
        if (motion == null) return original;
        boolean right = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
        Vector3f torso = ClawArmPose.torso(right, motion);
        // "body" rotates the pre-flip entity frame; the head's model frame is flipped on X and Y,
        // so the same offsets turn the body and cancel it on the head.
        return new Vec3f(original.getX() - torso.x, original.getY() + torso.y, original.getZ());
    }

    @Override public FirstPersonMode getFirstPersonMode(float partial) {
        return FirstPersonMode.THIRD_PERSON_MODEL;
    }

    @Override public FirstPersonConfiguration getFirstPersonConfiguration(float partial) {
        return FIRST_PERSON;
    }

}
