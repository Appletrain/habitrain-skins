package com.mike.habitrainskins.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mike.habitrainskins.client.baguette.BaguetteClient;
import com.mike.habitrainskins.client.baguette.BaguetteModels;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ItemRenderer.class, priority = 840)
public abstract class BaguetteItemRendererMixin {
    @WrapMethod(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V")
    private void habitrain_skins$breadOwner(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
            boolean left, PoseStack poses, MultiBufferSource buffers, Level level, int light, int overlay, int seed,
            Operation<Void> original) {
        LivingEntity previous = BaguetteClient.owner(entity);
        try { original.call(entity, stack, context, left, poses, buffers, level, light, overlay, seed); }
        finally { BaguetteClient.owner(previous); }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void habitrain_skins$breadStage(ItemStack stack, ItemDisplayContext context, boolean left,
            PoseStack poses, MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        if (BaguetteModels.render((ItemRenderer)(Object)this, stack, context, left, poses, buffers, light, overlay))
            ci.cancel();
    }
}
