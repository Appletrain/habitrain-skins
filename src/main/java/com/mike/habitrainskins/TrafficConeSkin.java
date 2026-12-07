package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinQuality;
import com.habitrain.lottery.api.skin.SkinItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 「路障」—— {@code hat/traffic_cone} 皮肤：一顶原版味的三维三角锥。
 *
 * <h2>它和弹簧帽的区别</h2>
 * <p>弹簧帽需要「逐实体物理 + 每帧重算几何」，所以有一整套自己的实时渲染器
 * （{@code client/spring/*}）。路障是<b>刚体</b>：戴在头上就该牢牢跟着头转，
 * 不需要任何形变，因此它完全走<b>原版物品模型路径</b>：</p>
 *
 * <ol>
 *   <li><b>外观</b>：注册 {@code hat/traffic_cone}，模型指向本模组的
 *       {@code item/skins/hat/traffic_cone}；</li>
 *   <li><b>底物</b>：{@link SkinItems#bindItem} 把 {@code habitrain_skins:traffic_cone}
 *       绑成 {@code hat} 类型的物品，于是衣柜的识别与预览底物都成立；</li>
 *   <li><b>世界显示</b>：由 {@code network/HatVisibility} 同步玩家的权威装备选择，
 *       客户端 {@code client/hat/HatPlayerLayer} 对非弹簧帽的条目直接调用原版
 *       {@code ItemInHandRenderer#renderItem(..., ItemDisplayContext.HEAD, ...)}，
 *       用模型 JSON 自带的 {@code display.head} 摆放 —— 头顶落点的推导只有一处
 *       （见 {@code tools/generate_traffic_cone_assets.py}），不占用头盔槽。</li>
 * </ol>
 *
 * <p>为了让 GUI / 手持 / 掉落物也有点生气，这里额外注册了一个只作用于
 * <b>非 HEAD 上下文</b>的呼吸（头顶交给世界渲染层，保持高度稳定）。</p>
 */
public final class TrafficConeSkin {

    /** 皮肤类型：帽子。 */
    public static final String TYPE = "hat";
    /** 皮肤 ID：最终键为 {@code hat/traffic_cone}。 */
    public static final String SKIN_ID = "traffic_cone";
    /** 皮肤完整条目串 {@code type/id}，同时也是物品组件里存的值。 */
    public static final String ENTRY = TYPE + "/" + SKIN_ID;

    /** 路障锥警示主题色；品质由 SkinQuality.PURPLE 独立指定。 */
    private static final int ACCENT_COLOR = 0xFFFF8B3D;

    /** 物品模型（GUI / 手持 / 掉落 / 头顶静态渲染都用它）。 */
    public static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "item/skins/hat/" + SKIN_ID);

    private static final Logger LOGGER = LoggerFactory.getLogger(HabitrainSkinsMod.MOD_ID + "/traffic_cone");

    private TrafficConeSkin() {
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
            LOGGER.info("注册路障皮肤 {}/{}，模型 {}", TYPE, SKIN_ID, definition.model());
        } else {
            LOGGER.info("路障皮肤 {}/{} 之前已注册，跳过", TYPE, SKIN_ID);
        }
    }

    /** 把路障底物绑到 {@code hat} 类型上（理由见弹簧帽的同类方法）。 */
    private static void bindSubstrate() {
        SkinItems.bindItem(HabitrainSkinsItems.TRAFFIC_CONE_ID, TYPE);
    }

    /**
     * 该物品堆叠是不是「戴着路障皮肤」。
     *
     * <p>用 API 公开的 {@link SkinItems#entryOf(ItemStack)} 读取组件，
     * 不碰提供者的内部类型；渲染 mixin 与物理驱动都用它做判定。</p>
     */
    public static boolean matches(ItemStack stack) {
        return stack != null && !stack.isEmpty() && ENTRY.equals(SkinItems.entryOf(stack));
    }
}
