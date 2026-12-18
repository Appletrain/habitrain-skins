package com.mike.habitrainskins.client.baguette;

import com.habitrain.lottery.api.skin.client.CustomSkinRenderPipeline;
import com.mike.habitrainskins.BaguetteSkin;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.stream.IntStream;

public final class BaguetteModels {
    public static final ResourceLocation[] STAGES = IntStream.rangeClosed(0, BaguetteSkin.LAST_STAGE)
            .mapToObj(stage -> ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID,
                    "item/skins/bat/baguette_stage_" + stage)).toArray(ResourceLocation[]::new);
    private static final ItemStack DRAW_STACK = new ItemStack(Items.STICK);
    private BaguetteModels() { }
    public static void register() {
        ModelLoadingPlugin.register(context -> context.addModels(STAGES));
    }

    public static boolean render(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context, boolean left,
            PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        if (!BaguetteSkin.matches(stack)) return false;
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(STAGES[BaguetteSkin.stage(stack)]);
        if (CustomSkinRenderPipeline.client().isMissing(model)) return false;
        poses.pushPose();
        try {
            model.getTransforms().getTransform(context).apply(left, poses);
            BaguetteClient.capture(stack, context, left, poses);
        } finally { poses.popPose(); }
        // A plain draw stack prevents recursive skin replacement. All contexts show this stack's own stage.
        renderer.render(DRAW_STACK, context, left, poses, buffers, light, overlay, model);
        return true;
    }

    public static boolean isHand(ItemDisplayContext context) {
        return context.firstPerson() || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
    }
}
