package com.mike.habitrainskins.mixin;

import com.mike.habitrainskins.effect.BaguetteEffects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** SRE bat contact bypasses vanilla damage (including shield interception). */
@Pseudo
@Mixin(targets = "io.wifi.starrailexpress.game.GameUtils", remap = false)
public abstract class BaguetteHitMixin {
    @Inject(method = "killPlayer(Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/entity/player/Player;Lnet/minecraft/resources/ResourceLocation;)V",
            at = @At("HEAD"), remap = true)
    private static void habitrain_skins$batContact(Player victim, boolean spawnBody, Player attacker,
            ResourceLocation reason, CallbackInfo ci) {
        if (victim != null && victim.isAlive() && BaguetteEffects.isBatReason(reason)) {
            BaguetteEffects.hit(attacker, victim);
        }
    }
}
