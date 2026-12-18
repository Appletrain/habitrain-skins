package com.mike.habitrainskins.client.claw;

import com.habitrain.lottery.api.skin.client.CustomSkinRenderPipeline;
import com.mike.habitrainskins.EmeraldClawSkin;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Draw roll, upward cut and inspection catch in centred item coordinates.
 * ItemRenderer adds (-.5,-.5,-.5) after this transform, so model pivots are
 * (X/16-.5,Y/16-.5,Z/16-.5). During each roll the ring is seated on the
 * palm; the inspection keeps the ring on the finger until the hand returns to guard.
 */
public final class ClawRenderer {
    // Delay registry access until a real client render. Pure animation code is also used
    // by model tests before Minecraft's registries have bootstrapped.
    private static final class DrawStack {
        private static final ItemStack VALUE = new ItemStack(Items.STICK);
    }

    /** 拳心：握柄中段，手指扣住的位置（模型单位）。 */
    static final float FIST_X = 9.85f, FIST_Y = 5.70f;
    /** 尾环中心：爪刀绕指转环的圆心（模型单位）。 */
    static final float RING_X = 6.92f, RING_Y = 1.72f;

    /** 低位反握时刀刃横向指向画面中央。 */
    static final float REVERSE_GRIP_DEGREES = -10;
    /** 切刀和检视各绕尾环一整圈。 */
    static final float ROLL_DEGREES = 360;

    private ClawRenderer() { }

    /** 手腕在 Z/X/Y 上的角度（度），未镜像。 */
    static float[] wristDegrees(ClawTimeline.Pose motion) {
        var frame = motion.frame();
        return new float[]{frame.wristZ(), frame.wristX(), frame.wristY()};
    }

    /** 切刀和检视各完成一次完整绕环。 */
    static float rollDegrees(ClawTimeline.Pose motion) {
        return ROLL_DEGREES * (motion.drawRoll() + motion.inspectRoll());
    }

    public static boolean render(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context,
            boolean left, PoseStack poses, MultiBufferSource buffers, int light, int overlay,
            BakedModel original) {
        if (!EmeraldClawSkin.matches(stack) || !(context.firstPerson()
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) return false;
        var owner = ClawAnimation.entity();
        if (owner != null) {
            if (owner.isInvisible()) return false;
            if (!CustomSkinRenderPipeline.client().resolve(owner).allowsOwnSkinFor("knife")) return false;
        }
        BakedModel model = CustomSkinRenderPipeline.client().model(stack, true, original);
        if (CustomSkinRenderPipeline.client().isMissing(model)) return false;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        return renderPose(renderer, context, left, poses, buffers, light, overlay, model,
                ClawAnimation.pose(stack, left, partial));
    }

    /** 也供离线/游戏内冒烟检查直接调用，绕开皮肤栈。 */
    public static boolean renderPose(ItemRenderer renderer, ItemDisplayContext context, boolean left,
            PoseStack poses, MultiBufferSource buffers, int light, int overlay, BakedModel model,
            ClawTimeline.Pose motion) {
        poses.pushPose();
        try {
            // Player Animator renders real arms using a THIRD_PERSON item context
            // even in its first-person pass; explicitly select the camera framing.
            ItemDisplayContext framing = FirstPersonMode.isFirstPersonPass()
                    ? (left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)
                    : context;
            model.getTransforms().getTransform(framing).apply(left, poses);
            applyMotion(poses, motion, left, framing.firstPerson());
            renderer.render(DrawStack.VALUE, ItemDisplayContext.NONE, false, poses, buffers, light, overlay, model);
        } finally { poses.popPose(); }
        return true;
    }

    /** Complete local chain, shared with the real-palm regression test. */
    static void applyMotion(PoseStack poses, ClawTimeline.Pose motion, boolean left) {
        applyMotion(poses, motion, left, false);
    }

    static void applyMotion(PoseStack poses, ClawTimeline.Pose motion, boolean left, boolean firstPerson) {
        float sign = left ? -1 : 1;
        float[] wrist = wristDegrees(motion);
        // ItemRenderer centres model vertices after this chain. Both pivots must
        // therefore be centred too; z=8/16-.5=0.
        poses.translate(FIST_X / 16 - .5f, FIST_Y / 16 - .5f, 0);
        poses.mulPose(Axis.ZP.rotationDegrees(sign * wrist[0]));
        poses.mulPose(Axis.XP.rotationDegrees(wrist[1]));
        poses.mulPose(Axis.YP.rotationDegrees(sign * wrist[2]));
        poses.mulPose(Axis.ZP.rotationDegrees(sign * rollDegrees(motion)));
        // Vanilla mirrors the hand/display rotations, but the asymmetric hook mesh itself
        // is not mirrored. Turn its opposite face outward as well: Sx * wrist * Sz.
        // A constant Z offset only matched idle and inverted the cutting edge during turns.
        if (left) poses.mulPose(Axis.YP.rotationDegrees(180));
        // Keep the chosen pivot in the real palm through both turns and the inspection.
        float x = FIST_X + (RING_X - FIST_X) * motion.ringGrip();
        float y = FIST_Y + (RING_Y - FIST_Y) * motion.ringGrip();
        poses.translate(.5f - x / 16, .5f - y / 16, 0);
    }
}
