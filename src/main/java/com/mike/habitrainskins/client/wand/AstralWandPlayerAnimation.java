package com.mike.habitrainskins.client.wand;

import com.mike.habitrainskins.AstralWandSkin;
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

import static com.mike.habitrainskins.client.wand.WandKeyframes.*;

/**
 * 持杖手臂 + 空手配重 + 第三人称的躯干扭转/前倾；第一人称为长杖保留可见的画面构图。
 * 躯干只在世界模型上转动，头部反向补偿，视线方向保持不变。
 */
public final class AstralWandPlayerAnimation implements IAnimation {
    private static final FirstPersonConfiguration FIRST_PERSON = new FirstPersonConfiguration(true, true, true, true);
    private final AbstractClientPlayer player;
    private AstralWandPlayerAnimation(AbstractClientPlayer player) { this.player = player; }

    public static void register() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, layers) ->
                layers.addAnimLayer(890, new AstralWandPlayerAnimation(player)));
    }

    @Override public boolean isActive() {
        return player.isAlive() && !player.isSpectator() && !player.isSleeping()
                && !player.isFallFlying() && !player.isVisuallySwimming()
                && (AstralWandSkin.matches(player.getMainHandItem()) || AstralWandSkin.matches(player.getOffhandItem()));
    }

    @Override public void setupAnim(float partial) { }

    @Override public Vec3f get3DTransform(String part, TransformType type, float partial, Vec3f original) {
        if (type != TransformType.ROTATION && type != TransformType.POSITION) return original;
        // Do not interfere with eating, blocking or using an occupied opposite hand.
        if (player.isUsingItem() && !AstralWandSkin.matches(player.getUseItem())) return original;
        return switch (part) {
            case "rightArm" -> arm(true, type, partial, original);
            case "leftArm" -> arm(false, type, partial, original);
            case "body", "head" -> torso(type, partial, original);
            default -> original;
        };
    }

    private Vec3f arm(boolean right, TransformType type, float partial, Vec3f original) {
        InteractionHand hand = hand(right);
        boolean holding = AstralWandSkin.matches(player.getItemInHand(hand));
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        // The free hand joins in only when it is empty and the other hand holds the staff.
        if (!holding && !(player.getItemInHand(hand).isEmpty()
                && AstralWandSkin.matches(player.getItemInHand(other)))) return original;
        var motion = AstralWandAnimation.pose(player, holding ? hand : other, partial);
        boolean firstPerson = FirstPersonMode.isFirstPersonPass();
        var frame = motion.frame(firstPerson);
        if (!holding) {
            float weight = motion.equip() * frame.get(SUPPORT_WEIGHT);
            if (weight <= 0 || type == TransformType.POSITION) return original;
            Vector3f blended = WandArmPose.blend(vector(original),
                    WandArmPose.support(right, viewPitch(partial), viewYaw(partial), frame), weight);
            return new Vec3f(blended.x, blended.y, blended.z);
        }
        if (type == TransformType.POSITION) {
            // Vanilla swing moves the shoulders sideways before the animation layer.
            // Keep the canonical X/Z anchors and preserve crouching/slim-model height.
            float equip = motion.equip();
            return new Vec3f(Mth.lerp(equip, original.getX(), right ? -5 : 5),
                    original.getY() + equip * frame.get(SHOULDER_Y),
                    Mth.lerp(equip, original.getZ(), (firstPerson ? -3 : 0) + frame.get(SHOULDER_Z)));
        }
        Vector3f target = firstPerson
                ? WandArmPose.firstPerson(right, viewPitch(partial), viewYaw(partial), motion)
                : WandArmPose.holding(right, viewPitch(partial), viewYaw(partial), motion);
        Vector3f blended = WandArmPose.blend(vector(original), target, motion.equip());
        return new Vec3f(blended.x, blended.y, blended.z);
    }

    /** Whole-body twist and lean around the hips, third person only; the head keeps its gaze. */
    private Vec3f torso(TransformType type, float partial, Vec3f original) {
        if (type != TransformType.ROTATION || FirstPersonMode.isFirstPersonPass()) return original;
        InteractionHand hand = AstralWandSkin.matches(player.getMainHandItem()) ? InteractionHand.MAIN_HAND
                : AstralWandSkin.matches(player.getOffhandItem()) ? InteractionHand.OFF_HAND : null;
        if (hand == null) return original;
        var motion = AstralWandAnimation.pose(player, hand, partial);
        boolean right = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
        float yaw = (right ? 1 : -1) * motion.equip() * motion.third().get(BODY_YAW);
        float lean = motion.equip() * motion.third().get(BODY_PITCH);
        // "body" rotates the pre-flip entity frame; the head's model frame is flipped on X and Y,
        // so the same offsets turn the body and cancel it on the head.
        return new Vec3f(original.getX() - lean, original.getY() + yaw, original.getZ());
    }

    private InteractionHand hand(boolean right) {
        return (right == (player.getMainArm() == HumanoidArm.RIGHT)) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    private float viewPitch(float partial) { return player.getViewXRot(partial) * Mth.DEG_TO_RAD; }

    private float viewYaw(float partial) {
        return Mth.wrapDegrees(Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot)
                - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)) * Mth.DEG_TO_RAD;
    }

    private static Vector3f vector(Vec3f value) { return new Vector3f(value.getX(), value.getY(), value.getZ()); }

    @Override public FirstPersonMode getFirstPersonMode(float partial) { return FirstPersonMode.THIRD_PERSON_MODEL; }
    @Override public FirstPersonConfiguration getFirstPersonConfiguration(float partial) { return FIRST_PERSON; }
}
