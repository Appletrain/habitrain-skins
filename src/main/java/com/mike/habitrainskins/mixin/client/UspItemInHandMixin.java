package com.mike.habitrainskins.mixin.client;

import com.mike.habitrainskins.client.pistol.ImportedPistol;
import com.mike.habitrainskins.client.usp.UspRenderer;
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

/** Source-rig hand pass shared by USP-S and Desert Eagle. */
@Mixin(value = ItemInHandRenderer.class, priority = 850)
public abstract class UspItemInHandMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void habitrain_skins$uspHand(AbstractClientPlayer player, float partial, float pitch,
            InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack poses,
            MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!player.isAlive() || player.isSpectator()) return;
        ImportedPistol pistol = ImportedPistol.of(player.getMainHandItem());
        if (pistol == null) return;
        if (hand == InteractionHand.MAIN_HAND) {
            if (UspRenderer.firstPerson(player,poses,buffers,light)) ci.cancel();
        } else if (stack.isEmpty() && com.mike.habitrainskins.client.usp.UspPistolModels.rig(pistol) != null) ci.cancel();
    }
}
