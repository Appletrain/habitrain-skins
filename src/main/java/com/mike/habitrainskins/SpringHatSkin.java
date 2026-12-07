package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinAnimation;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinQuality;
import com.habitrain.lottery.api.skin.SkinEffects;
import com.habitrain.lottery.api.skin.SkinItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 「弹簧帽」—— {@code hat/spring_hat} 皮肤。
 *
 * <h2>它和黑洞手雷的区别</h2>
 * <p>黑洞手雷走的是「皮肤特效 API 的三个钩子」，弹簧帽要解决的是<b>皮肤 API 没覆盖到的地方
 * 该怎么做</b>：皮肤 API 明确<b>不接管玩家头饰渲染</b>（{@code docs/skin-api.md} 第 44 行），
 * 它只负责把 {@code habitat_lottery:skin} 组件写到底物物品上。而原版
 * {@code CustomHeadLayer} 会把<b>非盔甲类</b>头顶物品的物品模型画到头上，所以：</p>
 * <ol>
 *   <li><b>外观</b>：注册 {@code hat/spring_hat}，模型指向本模组命名空间
 *       （{@code item/skins/hat/spring_hat}）；</li>
 *   <li><b>底物</b>：{@link SkinItems#bindItem} 把 {@code habitrain_skins:spring_hat}
 *       绑成 {@code hat} 类型的物品（同时决定识别与预览底物），
 *       于是「装备帽子皮肤 → 底物带上皮肤组件 → 原版把皮肤模型画到头顶」；</li>
 *   <li><b>物理</b>：模型只是「静止的一圈弹簧」。真正的弹簧感（走路拖尾、急停回弹、
 *       落地压缩）需要<b>逐实体的状态与实时几何</b>，皮肤特效 API 的
 *       {@code SkinAnimation} 是"单一墙钟上的周期函数"，拿不到实体运动，
 *       因此由本模组客户端自己接管头顶渲染 —— 服务端同步权威装备选择后，
 *       {@code HatPlayerLayer} 负责不占头盔槽的世界显示；真实佩戴底物时仍由
 *       {@code CustomHeadLayerMixin} 兼容。两条路共用 {@code SpringHatPhysics} 与
 *       {@code SpringHatRenderer}。</li>
 * </ol>
 *
 * <p>为了让 GUI / 手持 / 掉落物也有点生气，这里额外注册了一个只作用于
 * 非 HEAD 上下文的呼吸（头顶上下文交给物理渲染器，垂直偏移已锁定为 0）。</p>
 */
public final class SpringHatSkin {

    /** 皮肤类型：帽子。 */
    public static final String TYPE = "hat";
    /** 皮肤 ID：最终键为 {@code hat/spring_hat}。 */
    public static final String SKIN_ID = "spring_hat";
    /** 皮肤完整条目串 {@code type/id}，同时也是物品组件里存的值。 */
    public static final String ENTRY = TYPE + "/" + SKIN_ID;

    /** 弹簧钢主题色；品质由 SkinQuality.RED 独立指定。 */
    private static final int ACCENT_COLOR = 0xFFAAAAFF;

    /** 物品模型（GUI / 手持 / 掉落 / 兜底的头顶渲染都用它）。 */
    public static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "item/skins/hat/" + SKIN_ID);

    private static final Logger LOGGER = LoggerFactory.getLogger(HabitrainSkinsMod.MOD_ID + "/spring_hat");

    private SpringHatSkin() {
    }

    /** 由 {@link HabitrainSkinsRegistrar#registerSkins()} 调用，两端各执行一次。 */
    public static void register() {
        registerDefinition();
        bindSubstrate();
        registerLooseAnimation();
    }

    private static void registerDefinition() {
        SkinDefinition definition = SkinDefinition.builder(TYPE, SKIN_ID, ACCENT_COLOR)
                .quality(SkinQuality.RED)
                .model(MODEL)
                .build();
        if (HabiSkinApi.register(definition)) {
            LOGGER.info("注册弹簧帽皮肤 {}/{}，模型 {}", TYPE, SKIN_ID, definition.model());
        } else {
            LOGGER.info("弹簧帽皮肤 {}/{} 之前已注册，跳过", TYPE, SKIN_ID);
        }
    }

    /**
     * 把底物物品绑到 {@code hat} 类型上。
     *
     * <p>必须绑定，否则 {@code hat} 会回退到原版 {@code minecraft:leather_helmet} ——
     * 而皮革头盔是 {@code ArmorItem}，原版 {@code CustomHeadLayer} 会把它交给护甲层，
     * 皮肤模型根本画不到头上（这也是"帽子显示成皮革头盔"的根因）。
     * 这里绑定的同时会确定衣柜的预览底物。</p>
     *
     * <p>数据包标签 {@code data/habitrain_lottery/tags/item/skin_items/hat.json} 里也登记了
     * 同一个 id（API 绑定优先于标签，两者一致更稳）。</p>
     *
     * <p><b>为什么每个帽子皮肤各自绑一件底物</b>：{@code bindItem} 会同时决定「识别」与
     * 「预览底物」，而 `defaultItem(type)` 只取<b>第一个仍存在</b>的绑定，所以同一类型下
     * 多个皮肤共用一个底物是可行的。这里仍然各绑一件，是为了让每件帽子在物品栏/创造页里
     * 有独立的图标与提示，且真实佩戴该物品时能走原版头顶路径。</p>
     */
    private static void bindSubstrate() {
        SkinItems.bindItem(HabitrainSkinsItems.SPRING_HAT_ID, TYPE);
    }

    /**
     * 非头顶上下文的轻微动效。
     *
     * <p>只让弹簧帽在背包 / 快捷栏 / 手上微微呼吸，保持模型高度稳定；
     * <b>刻意排除 {@code Slot.HEAD}</b>：头顶由本模组的物理渲染器独占，
     * 那里只保留横向弹性，垂直偏移已锁定为 0，不再叠一层墙钟正弦。</p>
     */
    private static void registerLooseAnimation() {
        SkinEffects.registerAnimation(TYPE, SKIN_ID, SkinAnimation.builder()
                .pulse(0.03F, 46.0F)
                .slots(SkinAnimation.Slot.GUI, SkinAnimation.Slot.HELD,
                        SkinAnimation.Slot.FIXED, SkinAnimation.Slot.THROWN)
                .build());
    }

    /**
     * 该物品堆叠是不是「戴着弹簧帽皮肤」。
     *
     * <p>用 API 公开的 {@link SkinItems#entryOf(ItemStack)} 读取组件，
     * 不碰提供者的内部类型；渲染 mixin 与物理驱动都用它做判定。</p>
     */
    public static boolean matches(ItemStack stack) {
        return stack != null && !stack.isEmpty() && ENTRY.equals(SkinItems.entryOf(stack));
    }
}
