package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.SkinQuality;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** MCS2 faction knife appearances on the existing knife substrates. */
public final class McsKnifeSkins {
    public static final String TYPE = "knife";
    public static final List<String> IDS = List.of("t_knife", "ct_knife");

    public static final String T_ENTRY = TYPE + "/t_knife";
    public static final String CT_ENTRY = TYPE + "/ct_knife";

    private McsKnifeSkins() { }

    public static String id(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        String entry = com.habitrain.lottery.api.skin.SkinItems.entryOf(stack);
        if (entry == null) return null;
        return switch (entry) {
            case T_ENTRY -> "t_knife";
            case CT_ENTRY -> "ct_knife";
            default -> null;
        };
    }

    public static void register() {
        for (String id : IDS) {
            StaticSkinSpecs.registerSkin(StaticSkinSpecs.buildDefinition(TYPE, id, SkinQuality.RED));
        }
    }
}
