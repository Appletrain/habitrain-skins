package com.mike.habitrainskins.mixin.client;

import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Reuse upstream's fixed-disguise rules without duplicating role-specific conditions. */
@Pseudo
@Mixin(targets = "io.wifi.starrailexpress.hat.HatEquipmentApi", remap = false)
public interface HatEquipmentApiInvoker {
    @Invoker(value = "isConcealedByFixedSkin", remap = false)
    static boolean habitrain_skins$isConcealedByFixedSkin(AbstractClientPlayer player) {
        throw new AssertionError("HatEquipmentApi invoker was not applied");
    }
}
