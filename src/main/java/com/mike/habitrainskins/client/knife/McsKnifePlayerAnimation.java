package com.mike.habitrainskins.client.knife;

import com.mike.habitrainskins.McsKnifeSkins;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;

import static com.mike.habitrainskins.client.knife.McsKnifeThirdPersonPose.Rotation;

/** World arms, grip and torso follow the existing visual timeline without replacing camera arms. */
public final class McsKnifePlayerAnimation implements IAnimation {
    private final AbstractClientPlayer player;
    private McsKnifeThirdPersonPose.Pose pose;

    private McsKnifePlayerAnimation(AbstractClientPlayer player) { this.player = player; }

    public static void register() {
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, layers) ->
                layers.addAnimLayer(905, new McsKnifePlayerAnimation(player)));
    }

    public static boolean active(AbstractClientPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isSleeping()
                && !player.isFallFlying() && !player.isVisuallySwimming()
                && McsKnifeModels.rig(McsKnifeSkins.id(player.getMainHandItem())) != null
                && (!player.isUsingItem() || player.getUsedItemHand() == InteractionHand.MAIN_HAND
                    && McsKnifeSkins.id(player.getUseItem()) != null);
    }

    @Override public boolean isActive() { return active(player); }
    @Override public FirstPersonMode getFirstPersonMode(float partial) { return FirstPersonMode.NONE; }

    @Override public void setupAnim(float partial) {
        String id = McsKnifeSkins.id(player.getMainHandItem());
        var rig = McsKnifeModels.rig(id);
        pose = rig == null ? null : McsKnifeThirdPersonPose.sample(McsKnifeAnimation.frame(player, partial),
                "ct_knife".equals(id), rig.source().duration("draw"),
                rig.source().duration("melee_push"), rig.source().duration("inspect"));
        if (pose != null && player.getMainArm() == HumanoidArm.LEFT) pose = pose.mirror();
    }

    @Override public Vec3f get3DTransform(String part, TransformType type, float partial, Vec3f original) {
        if (FirstPersonMode.isFirstPersonPass() || pose == null) return original;
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        float weight = pose.equip();
        if (part.equals(right ? "rightArm" : "leftArm")) {
            if (type == TransformType.POSITION) {
                // Cancel vanilla swing's sideways shoulder displacement; retain crouch/slim height.
                return new Vec3f(Mth.lerp(weight, original.getX(), right ? -5 : 5),
                        original.getY(), Mth.lerp(weight, original.getZ(), 0));
            }
            if (type == TransformType.ROTATION) {
                float pitch = Mth.clamp(player.getViewXRot(partial) * Mth.DEG_TO_RAD, -.9f, .9f) * .65f;
                float yaw = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot)
                        - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)) * Mth.DEG_TO_RAD, -.8f, .8f) * .55f;
                Rotation arm = pose.arm().aim(pitch, yaw);
                // Locomotion only contributes a bounded swing to the low guard and inspection.
                float walk = Mth.clamp(original.getX(), -.8f, .8f) * .24f * pose.locomotion();
                arm = new Rotation(arm.x() + walk, arm.y(), arm.z());
                return vector(Rotation.blend(rotation(original), arm, weight));
            }
        } else if (part.equals(right ? "leftArm" : "rightArm") && player.getOffhandItem().isEmpty()) {
            if (type == TransformType.ROTATION) return new Vec3f(original.getX() + weight * pose.freeArm(),
                    original.getY(), original.getZ() + (right ? -1 : 1) * weight * .20f * Math.max(0, pose.freeArm()));
        } else if (part.equals(right ? "rightItem" : "leftItem") && type == TransformType.ROTATION) {
            return vector(Rotation.blend(rotation(original), pose.item(), weight));
        } else if ((part.equals("body") || part.equals("head")) && type == TransformType.ROTATION) {
            // Body is pre-flip; matching head offsets cancel its lean/twist and preserve the gaze.
            return new Vec3f(original.getX() - weight * pose.lean(),
                    original.getY() + weight * pose.twist(), original.getZ());
        }
        return original;
    }

    private static Rotation rotation(Vec3f v) { return new Rotation(v.getX(), v.getY(), v.getZ()); }
    private static Vec3f vector(Rotation r) { return new Vec3f(r.x(), r.y(), r.z()); }
}
