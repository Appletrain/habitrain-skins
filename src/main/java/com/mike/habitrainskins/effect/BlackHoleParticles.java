package com.mike.habitrainskins.effect;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * 「黑洞手雷」爆炸特效用的两个自定义粒子类型。
 *
 * <p>为什么需要自定义粒子：原版粒子的贴图是固定朝向、且无法按自身法线自转的，
 * 而黑洞的辨识度几乎全部来自“一圈旋转的吸积盘 + 一个正对镜头的黑色视界”。
 * 两个类型分工明确：</p>
 *
 * <ul>
 *   <li>{@link #BLACK_HOLE_CORE} —— 正对镜头的核心（视界 + 光子环 + 外发光），
 *       同时充当整段特效的“导演”，由它在客户端本地按时间轴生成其余粒子；</li>
 *   <li>{@link #BLACK_HOLE_DISK} —— 平放在世界里的吸积盘，绕自身法线自转。</li>
 * </ul>
 *
 * <p>两个类型都在 {@code alwaysSpawn = true} 下注册：爆炸特效被粒子上限裁掉会比
 * “多了几个粒子”糟糕得多。类型必须两端注册一致（这是原版注册表同步的前提），
 * 但客户端工厂只在物理客户端注册（见 {@code client/HabitrainSkinsClient}）。</p>
 */
public final class BlackHoleParticles {

    public static final SimpleParticleType BLACK_HOLE_CORE = FabricParticleTypes.simple(true);
    public static final SimpleParticleType BLACK_HOLE_DISK = FabricParticleTypes.simple(true);

    /**
     * “释放”阶段在爆炸后第几 tick 开始。
     *
     * <p>服务端（第二声释放音效）与客户端（核心粒子的时间轴）共用这一个常量，
     * 否则两边各写一个 30，改了一边就会出现“声音早了/晚了”的隐性错位。</p>
     */
    public static final int RELEASE_DELAY_TICKS = 30;

    private BlackHoleParticles() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("black_hole_core"), BLACK_HOLE_CORE);
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("black_hole_disk"), BLACK_HOLE_DISK);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("habitrain_skins", path);
    }
}
