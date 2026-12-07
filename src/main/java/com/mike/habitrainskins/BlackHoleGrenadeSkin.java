package com.mike.habitrainskins;

import com.mike.habitrainskins.effect.BlackHoleImpact;
import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinAnimation;
import com.habitrain.lottery.api.skin.SkinDefinition;
import com.habitrain.lottery.api.skin.SkinQuality;
import com.habitrain.lottery.api.skin.SkinEffects;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 「黑洞手雷」—— 一个把皮肤特效 API 全套用上的完整皮肤。
 *
 * <p>它同时用到了四件事：</p>
 *
 * <ol>
 *   <li><b>外观</b>（皮肤 API v3）：注册 {@code grenade/black_hole}，
 *       模型指向本模组自己的命名空间；</li>
 *   <li><b>物品限制</b>（{@code SkinEffects.restrictToItems}）：{@code grenade} 这个皮肤
 *       类型默认同时覆盖普通雷 / 粘性雷 / 滞时雷，这里把它限制在<b>普通手雷</b>上，
 *       于是粘性雷与滞时雷完全保持原版外观与表现；</li>
 *   <li><b>模型动效</b>（{@code registerAnimation}）：慢速自转 + 进动 + 呼吸缩放，
 *       全部是时间的连续周期函数，因此在任何界面/重载/暂停下都不会跳变；</li>
 *   <li><b>命中特效</b>（{@code registerImpact}）：爆炸时接管视觉，由客户端粒子
 *       演出“塌缩 → 事件视界 → 释放”的三段式黑洞效果。</li>
 * </ol>
 *
 * <p>飞行拖尾是纯客户端钩子，注册在客户端入口点里（见
 * {@code client/HabitrainSkinsClient}），这样公共代码不需要引用任何客户端类型。</p>
 */
public final class BlackHoleGrenadeSkin {

    /** 皮肤类型：手雷。 */
    public static final String TYPE = "grenade";
    /** 皮肤 ID：最终键为 {@code grenade/black_hole}。 */
    public static final String SKIN_ID = "black_hole";

    /** 黑洞主题色；品质由 SkinQuality.RED 独立指定。 */
    private static final int ACCENT_COLOR = 0xFF9B5CFF;

    /**
     * 「普通手雷」的物品 id。
     *
     * <p>不同上游构建的命名空间不同（{@code trainmurdermystery} / {@code starrailexpress} /
     * {@code wathe}），三个都列上即可：没安装的 id 永远匹配不到，不会产生副作用。
     * 粘性雷与滞时雷只是后缀不同（{@code sticky_grenade} / {@code timed_grenade}），
     * 故意不列出。</p>
     */
    private static final ResourceLocation[] PLAIN_GRENADE_ITEMS = {
            ResourceLocation.parse("trainmurdermystery:grenade"),
            ResourceLocation.parse("starrailexpress:grenade"),
            ResourceLocation.parse("wathe:grenade"),
    };

    private static final Logger LOGGER = LoggerFactory.getLogger(HabitrainSkinsMod.MOD_ID + "/black_hole");

    private BlackHoleGrenadeSkin() {
    }

    /**
     * 由 {@link HabitrainSkinsRegistrar#registerSkins()} 调用，两端各执行一次。
     *
     * <p>顺序很重要：先注册 {@link SkinDefinition}，再挂特效——特效注册时会检查皮肤是否
     * 已存在，先挂特效会得到一条“尚未注册”的提示日志。</p>
     */
    public static void register() {
        registerDefinition();
        restrictToPlainGrenade();
        registerAnimation();
        registerImpact();
    }

    private static void registerDefinition() {
        SkinDefinition definition = SkinDefinition.builder(TYPE, SKIN_ID, ACCENT_COLOR)
                .quality(SkinQuality.RED)
                .model(HabitrainSkinsMod.MOD_ID, "item/skins/grenade/" + SKIN_ID)
                .build();
        if (HabiSkinApi.register(definition)) {
            LOGGER.info("注册黑洞手雷皮肤 {}/{}，模型 {}", TYPE, SKIN_ID, definition.model());
        } else {
            LOGGER.info("黑洞手雷皮肤 {}/{} 之前已注册，跳过", TYPE, SKIN_ID);
        }
    }

    /**
     * 只让普通手雷使用这个皮肤。
     *
     * <p>没有这一行，装备该皮肤后粘性雷和滞时雷也会变成黑洞外观，但按本模组的设计
     * 它们不该有黑洞爆炸效果——那就会出现“模型是黑洞、爆炸是原版”的割裂感。
     * 想改成三者通用，删掉这一行即可（特效 API 本身对三种手雷都派发事件）。</p>
     */
    private static void restrictToPlainGrenade() {
        SkinEffects.restrictToItems(TYPE, SKIN_ID, PLAIN_GRENADE_ITEMS);
    }

    /**
     * 模型动效。
     *
     * <p>数值都是“看得见但不晕”的区间：GUI/手持 3°/tick（6 秒一圈），抛出后 ×6
     * （约 1 秒一圈，飞行中非常抓眼），再叠加 6° 的缓慢进动和 ±5% 的缩放呼吸。</p>
     */
    private static void registerAnimation() {
        SkinEffects.registerAnimation(TYPE, SKIN_ID, SkinAnimation.builder()
                .spin(SkinAnimation.SpinAxis.Y, 3.0F)
                .thrownSpinMultiplier(6.0F)
                .wobble(6.0F, 90.0F)
                .pulse(0.05F, 45.0F)
                .build());
    }

    private static void registerImpact() {
        SkinEffects.registerImpact(TYPE, SKIN_ID, BlackHoleImpact::onImpact);
    }
}
