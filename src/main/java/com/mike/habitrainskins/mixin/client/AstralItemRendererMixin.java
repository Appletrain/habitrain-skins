package com.mike.habitrainskins.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mike.habitrainskins.client.StandaloneMeshRenderDispatcher;
import com.mike.habitrainskins.client.wand.AstralWandAnimation;
import com.mike.habitrainskins.client.wand.AstralWandRenderer;
import com.mike.habitrainskins.client.claw.ClawAnimation;
import com.mike.habitrainskins.client.claw.ClawRenderer;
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

@Mixin(value = ItemRenderer.class, priority = 850)
public abstract class AstralItemRendererMixin {
    @WrapMethod(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V")
    private void habitrain_skins$wandOwner(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
            boolean left, PoseStack poses, MultiBufferSource buffers, Level level, int light, int overlay, int seed,
            Operation<Void> original) {
        LivingEntity prevWand = AstralWandAnimation.push(entity);
        LivingEntity prevClaw = ClawAnimation.push(entity);
        var prevUsp = com.mike.habitrainskins.client.usp.UspAnimation.push(entity, stack);
        try {
            original.call(entity, stack, context, left, poses, buffers, level, light, overlay, seed);
        } finally {
            com.mike.habitrainskins.client.usp.UspAnimation.pop(prevUsp);
            ClawAnimation.pop(prevClaw);
            AstralWandAnimation.pop(prevWand);
        }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void habitrain_skins$wand(ItemStack stack, ItemDisplayContext context, boolean left,
            PoseStack poses, MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        if (AstralWandRenderer.render((ItemRenderer)(Object)this, stack, context, left,
                poses, buffers, light, overlay, model)) ci.cancel();
        else if (ClawRenderer.render((ItemRenderer)(Object)this, stack, context, left,
                poses, buffers, light, overlay, model)) ci.cancel();
    }

    @Inject(
            method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/model/BakedModel;isCustomRenderer()Z"),
            cancellable = true
    )
    private void habitrain_skins$renderStandaloneMesh(
            ItemStack stack, ItemDisplayContext context, boolean left,
            PoseStack poses, MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        if (StandaloneMeshRenderDispatcher.tryRender(model, poses, buffers, light, overlay)) {
            poses.popPose();
            ci.cancel();
        }
    }
}
