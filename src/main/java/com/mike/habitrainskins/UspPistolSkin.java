package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.SkinQuality;
import net.minecraft.world.item.ItemStack;

/** MCS2 USP-S appearance on an existing upstream pistol, with no weapon registration. */
public final class UspPistolSkin {
    public static final String TYPE = "revolver";
    public static final String SKIN_ID = "usp_s";
    public static final String ENTRY = TYPE + "/" + SKIN_ID;

    private UspPistolSkin() { }

    public static boolean matches(ItemStack stack) {
        return StaticSkinSpecs.matchesEntry(stack, ENTRY);
    }

    public static void register() {
        StaticSkinSpecs.registerPistolWithSound(TYPE, SKIN_ID, 0xFF8B9299, SkinQuality.RED);
    }
}
