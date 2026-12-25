package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinItems;
import com.habitrain.lottery.api.skin.SkinQuality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 「新人牌」—— {@code hat/newbie_sign} 皮肤：银色钢管托举在头顶的双面「实习」白色木板牌。
 *
 * <p>与 {@link TrafficConeSkin} 同属刚体头饰，完全走原版物品模型路径与
 * {@code HatPlayerLayer} 虚拟帽渲染层，不占用头盔槽，模型头顶落点由
 * {@code tools/generate_newbie_sign_assets.py} 单一推导并经 {@code verifySkinAssets} 校验。</p>
 */
public final class NewbieSignSkin {

    /** 皮肤类型：帽子。 */
    public static final String TYPE = "hat";
    /** 皮肤 ID：最终键为 {@code hat/newbie_sign}。 */
    public static final String SKIN_ID = "newbie_sign";
    /** 皮肤完整条目串 {@code type/id}，同时也是物品组件里存的值。 */
    public static final String ENTRY = TYPE + "/" + SKIN_ID;

    /** 银白木牌主题色；品质由 SkinQuality.PURPLE 独立指定。 */
    private static final int ACCENT_COLOR = 0xFFDCE4EC;

    /** 物品模型（GUI / 手持 / 掉落 / 头顶静态渲染共用）。 */
    public static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "item/skins/hat/" + SKIN_ID);

    private static final Logger LOGGER = LoggerFactory.getLogger(HabitrainSkinsMod.MOD_ID + "/newbie_sign");

    private NewbieSignSkin() {
    }

    /** 由 {@link HabitrainSkinsRegistrar#registerSkins()} 调用，两端各执行一次。 */
    public static void register() {
        registerDefinition();
        bindSubstrate();
    }

    private static void registerDefinition() {
        SkinDefinition definition = SkinDefinition.builder(TYPE, SKIN_ID, ACCENT_COLOR)
                .quality(SkinQuality.PURPLE)
                .model(MODEL)
                .build();
        if (HabiSkinApi.register(definition)) {
            LOGGER.info("注册新人牌皮肤 {}/{}，模型 {}", TYPE, SKIN_ID, definition.model());
        } else {
            LOGGER.info("新人牌皮肤 {}/{} 之前已注册，跳过", TYPE, SKIN_ID);
        }
    }

    /** 把新人牌底物绑到 {@code hat} 类型上（与数据包标签 skin_items/hat.json 保持一致）。 */
    private static void bindSubstrate() {
        SkinItems.bindItem(HabitrainSkinsItems.NEWBIE_SIGN_ID, TYPE);
    }

    /** 该物品堆叠是不是「戴着新人牌皮肤」。 */
    public static boolean matches(ItemStack stack) {
        return stack != null && !stack.isEmpty() && ENTRY.equals(SkinItems.entryOf(stack));
    }
}
