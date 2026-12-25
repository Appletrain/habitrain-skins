package com.mike.habitrainskins;

import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinItems;
import com.habitrain.lottery.api.skin.SkinQuality;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 「成长小鸡」—— {@code hat/chick_growth} 四阶段动态成长帽子皮肤。
 *
 * <p>根据玩家在 SRE 中的累计对局数自动切换外观阶段（服务端权威同步，客户端按显示拥有者绘制）：</p>
 * <ul>
 *   <li>阶段 1（索引 0，{@code totalGamesPlayed < 100}）：鸟巢里的奶油蛋；</li>
 *   <li>阶段 2（索引 1，{@code 100 <= totalGamesPlayed < 1000}）：鸟巢里的小黄鸡；</li>
 *   <li>阶段 3（索引 2，{@code 1000 <= totalGamesPlayed <= 2000}）：离巢且萌出青绿羽尖的小黄鸡；</li>
 *   <li>阶段 4（索引 3，{@code totalGamesPlayed > 2000}）：成年翡翠大鸡。</li>
 * </ul>
 */
public final class ChickGrowthSkin {

    /** 皮肤类型：帽子。 */
    public static final String TYPE = "hat";
    /** 皮肤 ID：最终键为 {@code hat/chick_growth}。 */
    public static final String SKIN_ID = "chick_growth";
    /** 皮肤完整条目串 {@code type/id}，同时也是物品组件里存的值。 */
    public static final String ENTRY = TYPE + "/" + SKIN_ID;

    /** 总阶段数（0..3 共 4 阶段）。 */
    public static final int STAGE_COUNT = 4;
    /** 最高阶段索引（阶段 4）。 */
    public static final int LAST_STAGE = STAGE_COUNT - 1;

    /** 阶段阈值（严格对应：&lt;100 / 100–999 / 1000–2000 / &gt;2000）。 */
    public static final int STAGE_2_MIN_GAMES = 100;
    public static final int STAGE_3_MIN_GAMES = 1000;
    public static final int STAGE_3_MAX_GAMES = 2000;

    /** 可选物品自定义数据覆写键（仅用于外观调试/静态展示，绝不触碰 DAMAGE 或数值属性）。 */
    public static final String STAGE_OVERRIDE_KEY = "habitrain_skins:chick_growth_stage";

    /** 暖金雏鸡主题色；品质由 SkinQuality.RED 独立指定。 */
    private static final int ACCENT_COLOR = 0xFFFFC933;

    /** 主入口模型（对应阶段 1 巢中蛋，同时满足衣柜资源校验与回退渲染）。 */
    public static final ResourceLocation MODEL =
            ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "item/skins/hat/" + SKIN_ID);

    private static final Logger LOGGER = LoggerFactory.getLogger(HabitrainSkinsMod.MOD_ID + "/chick_growth");

    private ChickGrowthSkin() {
    }

    /** 由 {@link HabitrainSkinsRegistrar#registerSkins()} 调用，两端各执行一次（零 IO / 零状态）。 */
    public static void register() {
        registerDefinition();
        bindSubstrate();
    }

    private static void registerDefinition() {
        SkinDefinition definition = SkinDefinition.builder(TYPE, SKIN_ID, ACCENT_COLOR)
                .quality(SkinQuality.RED)
                .model(MODEL)
                .build();
        if (HabiSkinApi.register(definition)) {
            LOGGER.info("注册成长小鸡皮肤 {}/{}，模型 {}", TYPE, SKIN_ID, definition.model());
        } else {
            LOGGER.info("成长小鸡皮肤 {}/{} 之前已注册，跳过", TYPE, SKIN_ID);
        }
    }

    private static void bindSubstrate() {
        SkinItems.bindItem(HabitrainSkinsItems.CHICK_GROWTH_ID, TYPE);
    }

    /** 该物品堆叠是不是「戴着成长小鸡皮肤」。 */
    public static boolean matches(ItemStack stack) {
        return stack != null && !stack.isEmpty() && ENTRY.equals(SkinItems.entryOf(stack));
    }

    /** 根据累计对局次数计算成长阶段索引（0..3）。 */
    public static int stageForGames(int totalGamesPlayed) {
        if (totalGamesPlayed < STAGE_2_MIN_GAMES) {
            return 0;
        }
        if (totalGamesPlayed < STAGE_3_MIN_GAMES) {
            return 1;
        }
        if (totalGamesPlayed <= STAGE_3_MAX_GAMES) {
            return 2;
        }
        return LAST_STAGE;
    }

    public static int clampStage(int stage) {
        return Math.max(0, Math.min(LAST_STAGE, stage));
    }

    /** 返回对应阶段（0..3）的独立物品模型资源路径。 */
    public static ResourceLocation stageModel(int stage) {
        return ResourceLocation.fromNamespaceAndPath(
                HabitrainSkinsMod.MOD_ID, "item/skins/hat/" + SKIN_ID + "_stage_" + clampStage(stage));
    }

    /** 若物品堆叠携带显式阶段覆写则返回 0..3，否则返回 -1。 */
    @SuppressWarnings("deprecation")
    public static int stageOverride(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return -1;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(STAGE_OVERRIDE_KEY)) {
            return -1;
        }
        return clampStage(data.getUnsafe().getInt(STAGE_OVERRIDE_KEY));
    }

    /** 写入外观阶段覆写键（仅外观元数据，不改数值）。 */
    public static void setStageOverride(ItemStack stack, int stage) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        int clamped = clampStage(stage);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(STAGE_OVERRIDE_KEY, clamped));
    }
}
