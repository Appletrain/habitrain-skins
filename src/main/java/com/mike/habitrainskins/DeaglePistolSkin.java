package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.SkinQuality;
import net.minecraft.world.item.ItemStack;

/** MCS2 Desert Eagle appearance on the upstream pistol, using the USP-S port's visual runtime. */
public final class DeaglePistolSkin {
    public static final String TYPE = "revolver";
    public static final String SKIN_ID = "deagle";
    public static final String ENTRY = TYPE + "/" + SKIN_ID;

    private DeaglePistolSkin() { }

    public static boolean matches(ItemStack stack) {
        return StaticSkinSpecs.matchesEntry(stack, ENTRY);
    }

    public static void register() {
        StaticSkinSpecs.registerPistolWithSound(TYPE, SKIN_ID, 0xFFC2C6CA, SkinQuality.RED);
    }
}
