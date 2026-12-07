package com.mike.habitrainskins.effect;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * 翠影爪刃命中特效用的自定义粒子类型。
 *
 * <p>为什么需要自定义粒子：原版唯一的"可上色"粒子是 {@code DustParticleOptions}（尘土），
 * 它是一团柔和的雾，做不出"刃口崩出的碎晶"。而爪刃的辨识度全部来自
 * <b>锋利、发亮、向外迸发</b>的绿色碎片，所以这里单独注册一个：
 * 一张锥形碎晶贴图 + 自发光 + 快速衰减，绕自身法线自转，落地前就消失。</p>
 *
 * <p>类型必须在<b>两端</b>注册一致（原版注册表要同步），客户端工厂只在物理客户端注册
 * （见 {@code client/HabitrainSkinsClient}）。{@code alwaysSpawn = true}：
 * 命中特效被粒子上限裁掉，比多几个粒子糟糕得多。</p>
 */
public final class EmeraldClawParticles {

    public static final SimpleParticleType EMERALD_SHARD = FabricParticleTypes.simple(true);

    private EmeraldClawParticles() { }

    public static void register() {
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, id("emerald_shard"), EMERALD_SHARD);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("habitrain_skins", path);
    }
}