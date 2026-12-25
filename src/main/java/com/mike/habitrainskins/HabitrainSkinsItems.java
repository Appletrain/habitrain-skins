package com.mike.habitrainskins;

import com.mike.habitrainskins.item.VirtualHatItem;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;

/**
 * 本模组的物品注册表。
 *
 * <p>目前有三件帽子皮肤底物：{@code habitrain_skins:spring_hat}、
 * {@code habitrain_skins:traffic_cone} 与 {@code habitrain_skins:newbie_sign}
 * （见 {@link VirtualHatItem} 顶部注释：
 * 必须是「非盔甲」的 {@link net.minecraft.world.item.Equipable} 物品，
 * 皮肤的物品模型才会被原版画到头顶）。</p>
 *
 * <p>注册时机：在 main 入口点 {@link HabitrainSkinsMod#onInitialize()} 里调用。
 * 注意皮肤注册入口点 {@code habitrain_lottery_skins} 由依赖模组在它自己的
 * {@code onInitialize} 里触发，而 {@code habitrain_lottery} 按 mod id 排序在
 * {@code habitrain_skins} 之前，所以 {@code SkinItems.bindItem(...)} 会先于这里的
 * 物品注册执行——这是安全的：绑定只记录「物品 id → 皮肤类型」的映射，
 * 真正解析物品是惰性的（衣柜打开时才查）。</p>
 */
public final class HabitrainSkinsItems {

    /** 弹簧帽底物：{@code habitrain_skins:spring_hat}。 */
    public static final ResourceLocation SPRING_HAT_ID =
            ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "spring_hat");

    /** 路障底物：{@code habitrain_skins:traffic_cone}。 */
    public static final ResourceLocation TRAFFIC_CONE_ID =
            ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "traffic_cone");

    /** 新人牌底物：{@code habitrain_skins:newbie_sign}。 */
    public static final ResourceLocation NEWBIE_SIGN_ID =
            ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "newbie_sign");

    /** 成长小鸡底物：{@code habitrain_skins:chick_growth}。 */
    public static final ResourceLocation CHICK_GROWTH_ID =
            ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "chick_growth");

    /** 弹簧帽底物物品本体；没有数值，只是外观载体。 */
    public static final Item SPRING_HAT = new VirtualHatItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.UNCOMMON), "item.habitrain_skins.spring_hat.tooltip");

    /** 路障底物物品本体；没有数值，只是外观载体。 */
    public static final Item TRAFFIC_CONE = new VirtualHatItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.UNCOMMON), "item.habitrain_skins.traffic_cone.tooltip");

    /** 新人牌底物物品本体；没有数值，只是外观载体。 */
    public static final Item NEWBIE_SIGN = new VirtualHatItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.UNCOMMON), "item.habitrain_skins.newbie_sign.tooltip");

    /** 成长小鸡底物物品本体；没有数值，只是外观载体。 */
    public static final Item CHICK_GROWTH = new VirtualHatItem(new Item.Properties()
            .stacksTo(1)
            .rarity(Rarity.EPIC), "item.habitrain_skins.chick_growth.tooltip");

    private HabitrainSkinsItems() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.ITEM, SPRING_HAT_ID, SPRING_HAT);
        Registry.register(BuiltInRegistries.ITEM, TRAFFIC_CONE_ID, TRAFFIC_CONE);
        Registry.register(BuiltInRegistries.ITEM, NEWBIE_SIGN_ID, NEWBIE_SIGN);
        Registry.register(BuiltInRegistries.ITEM, CHICK_GROWTH_ID, CHICK_GROWTH);
        // 放进"战斗"页（原版头盔就在这一页），方便创造模式直接拿来测试；
        // 生存模式下由管理员指令或邮件发放（刻意不做配方）。
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT)
                .register(entries -> {
                    entries.accept(SPRING_HAT);
                    entries.accept(TRAFFIC_CONE);
                    entries.accept(NEWBIE_SIGN);
                    entries.accept(CHICK_GROWTH);
                });
    }
}
