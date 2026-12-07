package com.mike.habitrainskins.client.wand;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.client.resources.model.BakedModel;
public final class WandWorkbenchBridge {
    public static void render(PoseStack poses, MultiBufferSource buffers, BakedModel model, boolean left, WandTimeline.Pose motion, float tick, int light) {
        AstralWandRenderer.renderPose(Minecraft.getInstance().getItemRenderer(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                left, poses, buffers, light, 0, model, motion, tick);
    }
}
