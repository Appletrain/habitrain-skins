package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinCardText;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinItems;
import com.habitrain.lottery.api.skin.SkinQuality;
import com.habitrain.lottery.api.skin.SkinSounds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Single source of truth for static skin model locations, registration builders,
 * author attribution, and own-catalog membership.
 */
public final class StaticSkinSpecs {
    public static final String MCS2_AUTHOR = "作者：放弃思考の乔孙";

    private static final Set<String> REGISTERED_OWN_KEYS = new LinkedHashSet<>();

    static {
        addOwn(ElytraBackSkin.ENTRY);
        for (String id : AwpBackSkins.IDS) addOwn(AwpBackSkins.TYPE + "/" + id);
        addOwn(BlackHoleGrenadeSkin.TYPE + "/" + BlackHoleGrenadeSkin.SKIN_ID);
        addOwn(SpringHatSkin.ENTRY);
        addOwn(TrafficConeSkin.ENTRY);
        addOwn(NewbieSignSkin.ENTRY);
        addOwn(ChickGrowthSkin.ENTRY);
        addOwn(AstralWandSkin.ENTRY);
        addOwn(EmeraldClawSkin.ENTRY);
        for (String id : McsKnifeSkins.IDS) addOwn("knife/" + id);
        addOwn(BaguetteSkin.ENTRY);
        addOwn(DeaglePistolSkin.TYPE + "/" + DeaglePistolSkin.SKIN_ID);
        addOwn(UspPistolSkin.TYPE + "/" + UspPistolSkin.SKIN_ID);
        for (SkinDefinition def : ImportedSkins.DEFINITIONS) {
            addOwn(def.type() + "/" + def.id());
        }
        OWN_KEYS_VIEW = Set.copyOf(REGISTERED_OWN_KEYS);
    }

    private static final Set<String> OWN_KEYS_VIEW;

    private StaticSkinSpecs() {
    }

    private static void addOwn(String entry) {
        REGISTERED_OWN_KEYS.add(entry);
    }

    public static Set<String> ownKeys() {
        return OWN_KEYS_VIEW;
    }

    public static boolean isOwnKey(String entry) {
        return REGISTERED_OWN_KEYS.contains(entry);
    }

    public static boolean isOwnSkin(String type, String id) {
        if (type == null || id == null) {
            return false;
        }
        int expectedLen = type.length() + 1 + id.length();
        for (String key : REGISTERED_OWN_KEYS) {
            if (key.length() == expectedLen && key.startsWith(type)
                    && key.charAt(type.length()) == '/' && key.endsWith(id)) {
                return true;
            }
        }
        return false;
    }

    public static ResourceLocation skinModel(String type, String id) {
        return ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "item/skins/" + type + "/" + id);
    }

    public static SkinDefinition buildDefinition(String type, String id, SkinQuality quality, int accentColor) {
        return SkinDefinition.builder(type, id, accentColor)
                .quality(quality)
                .model(skinModel(type, id))
                .build();
    }

    public static SkinDefinition buildDefinition(String type, String id, SkinQuality quality) {
        return SkinDefinition.builder(type, id, quality)
                .model(skinModel(type, id))
                .build();
    }

    public static boolean registerSkin(SkinDefinition definition) {
        return HabiSkinApi.register(definition);
    }

    public static void registerPistolWithSound(String type, String id, int accentColor, SkinQuality quality) {
        HabiSkinApi.register(buildDefinition(type, id, quality, accentColor));
        SkinSounds.register(type, id);
    }

    public static void registerAuthorForBatch(String type, Collection<String> ids, String author) {
        for (String id : ids) {
            SkinCardText.register(type, id, author);
        }
    }

    public static boolean matchesEntry(ItemStack stack, String expectedEntry) {
        return stack != null && !stack.isEmpty() && expectedEntry.equals(SkinItems.entryOf(stack));
    }

    public static String matchAnyId(ItemStack stack, String type, List<String> ids) {
        if (stack == null || stack.isEmpty() || type == null) {
            return null;
        }
        String entry = SkinItems.entryOf(stack);
        if (entry == null || entry.length() <= type.length() + 1
                || !entry.startsWith(type) || entry.charAt(type.length()) != '/') {
            return null;
        }
        String id = entry.substring(type.length() + 1);
        return ids.contains(id) ? id : null;
    }
}
