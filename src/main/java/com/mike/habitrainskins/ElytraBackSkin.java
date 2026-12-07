package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinQuality;
import net.minecraft.resources.ResourceLocation;

/** Vanilla elytra appearance, equipped through the lottery provider's back API. */
public final class ElytraBackSkin {
    public static final String TYPE = "back";
    public static final String SKIN_ID = "elytra";
    public static final String ENTRY = TYPE + "/" + SKIN_ID;
    public static final ResourceLocation MODEL = StaticSkinSpecs.skinModel(TYPE, SKIN_ID);

    private ElytraBackSkin() { }

    public static void register() {
        StaticSkinSpecs.registerSkin(StaticSkinSpecs.buildDefinition(TYPE, SKIN_ID, SkinQuality.WHITE));
    }

    public static boolean matches(SkinDefinition skin) {
        return skin != null && TYPE.equals(skin.type()) && SKIN_ID.equals(skin.id())
                && MODEL.equals(skin.model());
    }
}
