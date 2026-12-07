package com.mike.habitrainskins.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mike.habitrainskins.client.FirstPersonModelCompat;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidArmorLayer.class)
public abstract class FirstPersonBodyArmorMixin {
    @Unique
    private static final ThreadLocal<LivingEntity> habitrain_skins$entity = new ThreadLocal<>();

    @WrapMethod(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V")
    private void habitrain_skins$scopeEntity(PoseStack poses, MultiBufferSource buffers, int light,
            LivingEntity entity, float limbSwing, float limbSwingAmount, float partial,
            float age, float yaw, float pitch, Operation<Void> original) {
        LivingEntity previous = habitrain_skins$entity.get();
        habitrain_skins$entity.set(entity);
        try {
            original.call(poses, buffers, light, entity, limbSwing, limbSwingAmount, partial, age, yaw, pitch);
        } finally {
            if (previous == null) habitrain_skins$entity.remove();
            else habitrain_skins$entity.set(previous);
        }
    }

    @Inject(method = "setPartVisibility", at = @At("TAIL"))
    private void habitrain_skins$hideArmArmor(HumanoidModel<?> model, EquipmentSlot slot, CallbackInfo ci) {
        if (slot == EquipmentSlot.CHEST
                && habitrain_skins$entity.get() instanceof AbstractClientPlayer player
                && FirstPersonModelCompat.hideBodyArms(player)) {
            model.rightArm.visible = false;
            model.leftArm.visible = false;
        }
    }
}
