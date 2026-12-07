package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinQuality;
import com.habitrain.lottery.api.skin.SkinItems;
import net.minecraft.world.item.ItemStack;

/** A hollow-ring karambit with a faceted emerald blade. */
public final class EmeraldClawSkin {
    public static final String TYPE = "knife";
    public static final String SKIN_ID = "emerald_claw";
    public static final String ENTRY = TYPE + "/" + SKIN_ID;

    private EmeraldClawSkin() { }

    public static void register() {
        HabiSkinApi.register(SkinDefinition.builder(TYPE, SKIN_ID, 0xFF34E29C)
                .quality(SkinQuality.RED)
                .model(HabitrainSkinsMod.MOD_ID, "item/skins/knife/emerald_claw")
                .build());
    }

    public static boolean matches(ItemStack stack) {
        return stack != null && !stack.isEmpty() && ENTRY.equals(SkinItems.entryOf(stack));
    }
}
