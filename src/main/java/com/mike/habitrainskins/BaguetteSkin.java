package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinQuality;
import com.habitrain.lottery.api.skin.SkinItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** 法棍的破损是独立外观数据；绝不写 DAMAGE、数量、属性或冷却。 */
public final class BaguetteSkin {
    public static final String TYPE = "bat";
    public static final String SKIN_ID = "baguette";
    public static final String ENTRY = TYPE + "/" + SKIN_ID;
    public static final String WEAR_KEY = "habitrain_skins:baguette_wear";
    public static final int LAST_STAGE = 5;

    private BaguetteSkin() { }

    public static void register() {
        HabiSkinApi.register(SkinDefinition.builder(TYPE, SKIN_ID, 0xFFE8B25C)
                .quality(SkinQuality.RED)
                .model(HabitrainSkinsMod.MOD_ID, "item/skins/bat/baguette")
                .build());
    }

    public static boolean matches(ItemStack stack) {
        return stack != null && !stack.isEmpty() && ENTRY.equals(SkinItems.entryOf(stack));
    }

    @SuppressWarnings("deprecation")
    public static int stage(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null || !data.contains(WEAR_KEY) ? 0 : clampStage(data.getUnsafe().getInt(WEAR_KEY));
    }

    public static int clampStage(int stage) { return Math.max(0, Math.min(LAST_STAGE, stage)); }

    public static int chip(ItemStack stack) {
        int old = stage(stack), next = clampStage(old + 1);
        if (next != old) CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(WEAR_KEY, next));
        return next;
    }
}
