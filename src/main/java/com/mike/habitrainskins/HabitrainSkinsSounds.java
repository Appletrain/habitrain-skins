package com.mike.habitrainskins;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** 本皮肤包自带的声音事件。 */
public final class HabitrainSkinsSounds {
    public static final ResourceLocation DEAGLE_SHOT_ID = id("item.deagle.shoot");
    public static final ResourceLocation DEAGLE_SHOT_3P_ID = id("item.deagle.shoot_3p");
    public static final ResourceLocation USP_SHOT_ID = id("item.usp_s.shoot");
    public static final ResourceLocation USP_SHOT_3P_ID = id("item.usp_s.shoot_3p");

    public static final SoundEvent DEAGLE_SHOT = SoundEvent.createVariableRangeEvent(DEAGLE_SHOT_ID);
    public static final SoundEvent DEAGLE_SHOT_3P = SoundEvent.createVariableRangeEvent(DEAGLE_SHOT_3P_ID);
    public static final SoundEvent USP_SHOT = SoundEvent.createVariableRangeEvent(USP_SHOT_ID);
    public static final SoundEvent USP_SHOT_3P = SoundEvent.createVariableRangeEvent(USP_SHOT_3P_ID);

    private HabitrainSkinsSounds() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.SOUND_EVENT, DEAGLE_SHOT_ID, DEAGLE_SHOT);
        Registry.register(BuiltInRegistries.SOUND_EVENT, DEAGLE_SHOT_3P_ID, DEAGLE_SHOT_3P);
        Registry.register(BuiltInRegistries.SOUND_EVENT, USP_SHOT_ID, USP_SHOT);
        Registry.register(BuiltInRegistries.SOUND_EVENT, USP_SHOT_3P_ID, USP_SHOT_3P);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, path);
    }
}
