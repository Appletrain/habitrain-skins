package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.SkinQuality;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Static MCS2 AWP appearances, equipped exclusively through the back cosmetic API. */
public final class AwpBackSkins {
    public static final String TYPE = "back";
    public static final List<String> IDS = List.of("awp", "awp_dragon_lore", "awp_fade");

    private AwpBackSkins() { }

    public static ResourceLocation model(String id) {
        return StaticSkinSpecs.skinModel(TYPE, id);
    }

    public static void register() {
        for (String id : IDS) {
            StaticSkinSpecs.registerSkin(StaticSkinSpecs.buildDefinition(TYPE, id, SkinQuality.RED));
        }
    }
}
