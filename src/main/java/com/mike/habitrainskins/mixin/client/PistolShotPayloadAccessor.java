package com.mike.habitrainskins.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Optional upstream integration without bundling or modifying SRE. */
@Pseudo
@Mixin(targets = "io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload", remap = false)
public interface PistolShotPayloadAccessor {
    @Accessor(value = "shooterId", remap = false)
    int habitrain_skins$shooterId();
}
