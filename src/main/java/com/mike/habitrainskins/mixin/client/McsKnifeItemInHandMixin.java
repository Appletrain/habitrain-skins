package com.mike.habitrainskins.mixin.client;

import com.mike.habitrainskins.McsKnifeSkins;
import com.mike.habitrainskins.client.knife.McsKnifeModels;
import com.mike.habitrainskins.client.knife.McsKnifeRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ItemInHandRenderer.class, priority = 850)
public abstract class McsKnifeItemInHandMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void habitrain_skins$mcsKnife(AbstractClientPlayer player, float partial, float pitch,
            InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack poses,
            MultiBufferSource buffers, int light, CallbackInfo ci) {
        String id = McsKnifeSkins.id(player.getMainHandItem());
        if (id == null) return;
        if (hand == InteractionHand.MAIN_HAND) {
            if (McsKnifeRenderer.firstPerson(player, partial, poses, buffers, light)) ci.cancel();
        } else if (stack.isEmpty() && McsKnifeModels.rig(id) != null && player.isAlive() && !player.isSpectator()) ci.cancel();
    }
}
