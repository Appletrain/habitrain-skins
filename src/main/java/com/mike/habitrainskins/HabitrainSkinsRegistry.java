package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinEffects;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Read-only query facade over {@link HabiSkinApi} scoped to {@code habitrain_skins}.
 */
public final class HabitrainSkinsRegistry {

    private HabitrainSkinsRegistry() {
    }

    public static List<SkinDefinition> ownDefinitions() {
        List<SkinDefinition> all = HabiSkinApi.registrations();
        List<SkinDefinition> own = new ArrayList<>(Math.min(all.size(), 24));
        for (SkinDefinition definition : all) {
            if (StaticSkinSpecs.isOwnSkin(definition.type(), definition.id())) {
                own.add(definition);
            }
        }
        return List.copyOf(own);
    }

    public static int ownCount() {
        int count = 0;
        for (SkinDefinition definition : HabiSkinApi.registrations()) {
            if (StaticSkinSpecs.isOwnSkin(definition.type(), definition.id())) {
                count++;
            }
        }
        return count;
    }

    public static List<String> describeApiSkins() {
        List<SkinDefinition> definitions = HabiSkinApi.registrations();
        List<String> lines = new ArrayList<>(definitions.size());
        for (SkinDefinition definition : definitions) {
            lines.add("%s/%s  color=#%08X  quality=%s  model=%s".formatted(
                    definition.type(),
                    definition.id(),
                    definition.color(),
                    definition.quality(),
                    definition.model()));
        }
        return lines;
    }

    public static Optional<SkinDefinition> lookup(String type, String id) {
        return HabiSkinApi.find(type, id);
    }

    public static Optional<ResourceLocation> resolveModel(String type, String id, boolean inHand) {
        return HabiSkinApi.model(type, id, inHand);
    }

    public static String stats() {
        return "皮肤 API v%d + 皮肤特效 API v%d：全局 API 皮肤 %d 个，其中本模组 %d 个"
                .formatted(HabiSkinApi.API_VERSION,
                        SkinEffects.API_VERSION,
                        HabiSkinApi.size(), ownCount());
    }
}
