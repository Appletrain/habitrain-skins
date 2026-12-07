package com.mike.habitrainskins.mixin.client;

import com.mike.habitrainskins.client.claw.ClawPlayerAnimation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Camera arms inherit view yaw instead of the torso's movement-driven yaw. */
@Mixin(PlayerRenderer.class)
public abstract class ClawFirstPersonViewMixin {
    @ModifyVariable(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float habitrain_skins$fixedClawYaw(float bodyYaw, AbstractClientPlayer player,
            PoseStack poses, float age, float originalBodyYaw, float partialTick, float scale) {
        return FirstPersonMode.isFirstPersonPass() && player == Minecraft.getInstance().player
                && ClawPlayerAnimation.isActive(player) ? player.getViewYRot(partialTick) : bodyYaw;
    }
}
