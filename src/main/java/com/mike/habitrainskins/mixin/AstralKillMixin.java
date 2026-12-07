package com.mike.habitrainskins.mixin;

import com.mike.habitrainskins.AstralWandSkin;
import com.mike.habitrainskins.effect.EmeraldClawHit;
import com.mike.habitrainskins.network.AstralWandEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "io.wifi.starrailexpress.game.GameUtils", remap = false)
public abstract class AstralKillMixin {
    @Inject(method = "recordPlayerKill", at = @At("HEAD"))
    private static void habitrain_skins$confirmedKill(Player killer, Player victim, ResourceLocation reason,
            boolean actuallyDead, CallbackInfo ci) {
        EmeraldClawHit.confirmed(killer, victim, reason, actuallyDead);
        if (actuallyDead && victim != null && AstralWandSkin.isWandKill(killer, reason)) {
            AstralWandEvents.killed(killer, victim);
        }
    }
}
