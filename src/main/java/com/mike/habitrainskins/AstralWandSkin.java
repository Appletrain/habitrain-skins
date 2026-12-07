package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinQuality;
import com.habitrain.lottery.api.skin.SkinItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 苍星织梦：保留刀的玩法，外观由逐实体的魔法杖动画接管。 */
public final class AstralWandSkin {
    public static final String TYPE = "knife";
    public static final String SKIN_ID = "astral_wand";
    public static final String ENTRY = TYPE + "/" + SKIN_ID;

    private AstralWandSkin() { }

    public static void register() {
        HabiSkinApi.register(SkinDefinition.builder(TYPE, SKIN_ID, 0xFF8CDEFF)
                .quality(SkinQuality.RED)
                .model(HabitrainSkinsMod.MOD_ID, "item/skins/knife/astral_wand")
                .build());
    }

    public static boolean matches(ItemStack stack) {
        return stack != null && !stack.isEmpty() && ENTRY.equals(SkinItems.entryOf(stack));
    }

    public static boolean isWandKill(Player killer, ResourceLocation reason) {
        // SRE 的普通刀杀明确记录为 starrailexpress:knife_stab；枪/雷/技能不能借用手持皮肤。
        return killer != null && matches(killer.getMainHandItem()) && reason != null
                && "knife_stab".equals(reason.getPath())
                && ("starrailexpress".equals(reason.getNamespace())
                    || "trainmurdermystery".equals(reason.getNamespace())
                    || "wathe".equals(reason.getNamespace()));
    }
}
