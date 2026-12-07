package com.mike.habitrainskins.client;

import com.habitrain.lottery.api.skin.SkinTrailHandler;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 黑洞手雷的飞行拖尾（纯客户端）。
 *
 * <p>每 tick 由依赖模组的客户端 ticker 调用一次，参数里的位置已经按 partialTick 插值，
 * 所以高速飞行时拖尾也不会“跳格”。三层叠加：</p>
 *
 * <ul>
 *   <li>{@code SQUID_INK} —— 深色墨雾，做出“吞掉周围光”的感觉；</li>
 *   <li>{@code REVERSE_PORTAL} / {@code SOUL_FIRE_FLAME} —— 紫/青色的余晖，负责好看看；</li>
 *   <li>{@code ELECTRIC_SPARK} —— 少量火花，暗示盘面在被撕扯。</li>
 * </ul>
 *
 * <p>全部使用原版粒子，不引入任何新资源；拖尾由每个客户端本地生成，
 * 因此不受网络抖动影响，也不占用带宽。</p>
 *
 * <p>注意签名用的是 {@link Level} 而不是 {@code ClientLevel}：{@link SkinTrailHandler}
 * 会在两端被加载，方法签名里出现客户端专有类型会让专用服务端在加载类时报错。
 * 真正的客户端逻辑集中在本类（只由客户端入口点注册与调用）。</p>
 */
public final class BlackHoleTrail {

    private BlackHoleTrail() {
    }

    public static void spawn(Level level, Entity projectile, Vec3 position, float partialTick) {
        if (!(level instanceof ClientLevel client)) {
            return;
        }
        RandomSource random = client.getRandom();
        double x = position.x;
        double y = position.y + 0.1D;
        double z = position.z;

        client.addParticle(ParticleTypes.SQUID_INK,
                x + jitter(random, 0.16D), y + jitter(random, 0.12D), z + jitter(random, 0.16D),
                0.0D, 0.004D, 0.0D);

        if (random.nextFloat() < 0.7F) {
            client.addParticle(ParticleTypes.REVERSE_PORTAL,
                    x + jitter(random, 0.14D), y + jitter(random, 0.14D), z + jitter(random, 0.14D),
                    jitter(random, 0.012D), jitter(random, 0.012D), jitter(random, 0.012D));
        }
        if (random.nextFloat() < 0.4F) {
            client.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    x + jitter(random, 0.1D), y + jitter(random, 0.1D), z + jitter(random, 0.1D),
                    0.0D, 0.006D, 0.0D);
        }
        if (random.nextFloat() < 0.2F) {
            client.addParticle(ParticleTypes.ELECTRIC_SPARK,
                    x + jitter(random, 0.22D), y + jitter(random, 0.18D), z + jitter(random, 0.22D),
                    jitter(random, 0.02D), jitter(random, 0.02D), jitter(random, 0.02D));
        }
    }

    private static double jitter(RandomSource random, double spread) {
        return (random.nextDouble() - 0.5D) * 2.0D * spread;
    }
}
