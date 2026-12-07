package com.mike.habitrainskins.effect;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 命中特效的判定契约。真正的粒子投放需要 {@code ServerLevel}，只能在游戏里验收；
 * 这里锁住的是「什么算一次刀击」这个容易写错、又只在联机时才暴露的部分。
 */
class ClawHitContractTest {

    @Test void recognisesEveryUpstreamKnifeDeathReason() {
        for (String namespace : new String[]{"starrailexpress", "trainmurdermystery", "wathe"}) {
            assertTrue(EmeraldClawHit.isKnifeReason(
                    ResourceLocation.fromNamespaceAndPath(namespace, "knife_stab")),
                    namespace + " knife_stab must count as a knife hit");
        }
    }

    @Test void ignoresEverythingThatIsNotAKnifeKill() {
        assertFalse(EmeraldClawHit.isKnifeReason(null));
        // 枪、棒、手雷、摔落都不是刀。
        for (String path : new String[]{"gun_shot", "bat_hit", "grenade", "fell_out_of_train"}) {
            assertFalse(EmeraldClawHit.isKnifeReason(
                    ResourceLocation.fromNamespaceAndPath("starrailexpress", path)), path);
        }
        // 名字对了但命名空间不对（别的模组自己的 knife_stab）也不该触发。
        assertFalse(EmeraldClawHit.isKnifeReason(
                ResourceLocation.fromNamespaceAndPath("some_other_mod", "knife_stab")));
    }

    @Test void confirmedIsANoOpWhenAnythingIsMissing() {
        assertDoesNotThrow(() -> EmeraldClawHit.confirmed(null, null, null, false));
        assertDoesNotThrow(() -> EmeraldClawHit.confirmed(null, null,
                ResourceLocation.fromNamespaceAndPath("starrailexpress", "knife_stab"), true));
        // 没真的死 / 自己杀自己 / 不是刀杀：都不该有反应。
        assertDoesNotThrow(() -> EmeraldClawHit.confirmed(null, null,
                ResourceLocation.fromNamespaceAndPath("starrailexpress", "gun_shot"), true));
    }
}