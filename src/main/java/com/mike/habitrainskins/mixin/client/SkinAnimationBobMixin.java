package com.mike.habitrainskins.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mike.habitrainskins.client.WardrobePreviewMotion;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Suppresses only the animation's vertical translation while the wardrobe renders. */
@Mixin(targets = "com.habitrain.lottery.client.SkinAnimationModels$AnimatedItemTransform")
public abstract class SkinAnimationBobMixin {
    @WrapOperation(method = "apply", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
    private void habitrain_skins$withoutPreviewBob(PoseStack poseStack, float x, float y,
            float z, Operation<Void> original) {
        if (!WardrobePreviewMotion.rendering()) {
            original.call(poseStack, x, y, z);
        }
    }
}
