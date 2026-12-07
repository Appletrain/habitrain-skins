package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinQuality;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Static Blockbench skins; quality is independent of their original texture colors. */
public final class ImportedSkins {
    public static final List<SkinDefinition> DEFINITIONS = List.of(
            definition("grenade", "astro_grenade"),
            definition("revolver", "dark_spear"),
            definition("knife", "lava_blade"),
            definition("revolver", "plasma_lance_gun"),
            definition("revolver", "sci_fi_pistol"),
            definition("knife", "scimitar"),
            definition("grenade", "tech_core"));

    private static final Set<String> KEYS = DEFINITIONS.stream()
            .map(skin -> skin.type() + "/" + skin.id())
            .collect(Collectors.toUnmodifiableSet());

    private ImportedSkins() {
    }

    private static SkinDefinition definition(String type, String id) {
        return StaticSkinSpecs.buildDefinition(type, id, SkinQuality.BLUE, SkinQuality.BLUE.color());
    }

    public static void register() {
        DEFINITIONS.forEach(HabiSkinApi::register);
    }

    public static boolean contains(String key) {
        return KEYS.contains(key);
    }
}
