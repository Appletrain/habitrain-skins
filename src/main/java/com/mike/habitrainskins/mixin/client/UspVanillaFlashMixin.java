package com.mike.habitrainskins.mixin.client;

import com.mike.habitrainskins.client.pistol.ImportedPistol;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hide the upstream hand-position flash when the skin supplies its muzzle-position flash. */
@Pseudo
@Mixin(targets = {
        "io.wifi.starrailexpress.content.item.RevolverItem",
        "io.wifi.starrailexpress.content.item.StandardRevolverItem",
        "io.wifi.starrailexpress.content.item.DerringerItem"
}, remap = false)
public abstract class UspVanillaFlashMixin {
    @Inject(method = "spawnHandParticle", at = @At("HEAD"), cancellable = true, require = 0)
    private static void habitrain_skins$uspFlash(CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.isAlive() && !player.isSpectator()
                && com.mike.habitrainskins.client.usp.UspPistolModels.rig(
                ImportedPistol.of(player.getMainHandItem())) != null) ci.cancel();
    }
}
