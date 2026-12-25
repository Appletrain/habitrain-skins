package com.mike.habitrainskins;

import com.mike.habitrainskins.command.HabitrainSkinsCommand;
import com.mike.habitrainskins.effect.BlackHoleParticles;
import com.mike.habitrainskins.network.HatVisibility;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 普通模组主入口。
 *
 * <p>它只负责三件与皮肤系统「周边」有关的事情：</p>
 * <ol>
 *   <li>注册帽子皮肤底物物品 {@code habitrain_skins:spring_hat} 与
 *       {@code habitrain_skins:traffic_cone}（以及放进创造模式"战斗"页，方便直接拿来测试）；</li>
 *   <li>注册黑洞手雷爆炸特效用的两个自定义粒子类型（客户端工厂在
 *       {@code client/HabitrainSkinsClient} 里注册）；</li>
 *   <li>注册一个只读的调试指令 {@code /habitrain_skins}，用于查询皮肤 API 的注册表。</li>
 * </ol>
 *
 * <p><b>皮肤本身不要在这里注册</b>：请使用 {@code habitrain_lottery_skins} 专用入口点
 * （{@link HabitrainSkinsRegistrar}）。原因见该类顶部注释——专用入口点由依赖模组按 mod id
 * 排序后统一调用，才能保证客户端/服务端的皮肤整数 ID 顺序一致。</p>
 *
 * <p>当然，{@code HabiSkinApi.register(...)} 本身是可以在任何时机直接调用的，
 * 只是「在 main 入口点里注册」无法保证与其它模组之间的调用顺序，
 * 多模组整合时容易出现串号，所以只作为不推荐的备选方案。</p>
 */
public final class HabitrainSkinsMod implements ModInitializer {

    public static final String MOD_ID = "habitrain_skins";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        // 帽子皮肤底物：保留给物品预览与真实佩戴兼容路径；衣柜装备后的世界显示由独立玩家层负责。
        HabitrainSkinsItems.register();

        // 黑洞特效粒子类型：两端都要注册（注册表 id 必须一致），工厂只在客户端注册。
        BlackHoleParticles.register();
        com.mike.habitrainskins.effect.BaguetteEffects.register();

        // 翠影爪刃命中迸发的碎晶粒子 + 刀伤的命中响应（服务端）。
        com.mike.habitrainskins.effect.EmeraldClawParticles.register();
        com.mike.habitrainskins.effect.EmeraldClawHit.register();

        // USP-S 与沙鹰的声音事件：注册表必须两端一致，播放与替换只发生在客户端。
        HabitrainSkinsSounds.register();

        // 同步玩家存档中的帽子皮肤装备选择；世界渲染不再依赖头盔槽里真的有底物物品。
        HatVisibility.register();
        com.mike.habitrainskins.network.AstralWandEvents.register();

        HabitrainSkinsCommand.register();
        io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents.BEFORE_STANDARD_REQUEST.register(attempt -> {
            var victim = attempt.victim();
            if (victim != null && victim.isAlive() && com.mike.habitrainskins.effect.BaguetteEffects.isBatReason(attempt.reason())) {
                com.mike.habitrainskins.effect.BaguetteEffects.hit(attempt.killer(), victim);
            }
            return attempt;
        });
        io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents.AFTER_KILL.register(kill -> {
            com.mike.habitrainskins.effect.EmeraldClawHit.confirmed(kill.killer(), kill.victim(), kill.reason(), true);
            if (kill.victim() != null && AstralWandSkin.isWandKill(kill.killer(), kill.reason())) {
                com.mike.habitrainskins.network.AstralWandEvents.killed(kill.killer(), kill.victim());
            }
        });

        LOGGER.info("[{}] 初始化完成：帽子底物 {} / {} / {} / {} 已注册，黑洞粒子类型已注册，皮肤注册由 "
                + "habitrain_lottery_skins 入口点负责", MOD_ID,
                HabitrainSkinsItems.SPRING_HAT_ID, HabitrainSkinsItems.TRAFFIC_CONE_ID,
                HabitrainSkinsItems.NEWBIE_SIGN_ID, HabitrainSkinsItems.CHICK_GROWTH_ID);
    }
}
