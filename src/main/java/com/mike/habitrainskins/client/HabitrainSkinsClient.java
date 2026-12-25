package com.mike.habitrainskins.client;

import com.mike.habitrainskins.effect.BlackHoleParticles;
import com.mike.habitrainskins.client.hat.HatClientState;
import com.mike.habitrainskins.client.hat.HatPlayerLayer;
import com.mike.habitrainskins.client.spring.SpringHatPhysics;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.EntityType;
import com.habitrain.lottery.api.skin.SkinEffects;
import com.mike.habitrainskins.BlackHoleGrenadeSkin;

/**
 * 客户端入口点。
 *
 * <p>这里做三件只有物理客户端才该做的事：</p>
 *
 * <ol>
 *   <li>注册两个自定义粒子的<b>客户端工厂</b>（粒子类型的注册在公共入口点，
 *       工厂只能在客户端注册，这是原版粒子系统的固定分工）；</li>
 *   <li>注册黑洞手雷的<b>飞行拖尾</b>。拖尾处理器只在客户端被调用，
 *       把它注册在这里，公共代码 {@code registerSkins()} 就完全不需要引用
 *       {@code ClientLevel} 之类的客户端类型——专用服务端不会因为加载本模组而报错；</li>
 *   <li>启动帽子的<b>状态同步、玩家渲染层与弹簧帽物理</b>；真正佩戴底物物品时，
 *       {@code CustomSkinRenderPipeline.HEAD} 继续提供兼容路径。</li>
 * </ol>
 *
 * <p>皮肤定义、模型动效、命中特效仍然在 {@code habitrain_lottery_skins} 入口点里注册，
 * 保证两端注册序列一致。</p>
 */
public final class HabitrainSkinsClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        FabricLoader.getInstance().getModContainer("habitrain_skins").ifPresent(container ->
                ResourceManagerHelper.registerBuiltinResourcePack(
                        ResourceLocation.fromNamespaceAndPath("habitrain_skins", "mipmap_fix"),
                        container,
                        ResourcePackActivationType.ALWAYS_ENABLED));
        com.mike.habitrainskins.client.motion.MotionProfiles.register();
        ParticleFactoryRegistry.getInstance().register(
                BlackHoleParticles.BLACK_HOLE_CORE, BlackHoleCoreParticle::provider);
        ParticleFactoryRegistry.getInstance().register(
                BlackHoleParticles.BLACK_HOLE_DISK, BlackHoleDiskParticle::provider);
        ParticleFactoryRegistry.getInstance().register(
                com.mike.habitrainskins.effect.EmeraldClawParticles.EMERALD_SHARD,
                com.mike.habitrainskins.client.claw.ClawShardParticle::provider);

        SkinEffects.registerTrail(BlackHoleGrenadeSkin.TYPE, BlackHoleGrenadeSkin.SKIN_ID,
                BlackHoleTrail::spawn);

        com.mike.habitrainskins.client.usp.UspPistolModels.register();
        com.mike.habitrainskins.client.usp.UspAnimation.register();
        com.mike.habitrainskins.client.knife.McsKnifeModels.register();
        com.mike.habitrainskins.client.knife.McsKnifeAnimation.register();
        com.mike.habitrainskins.client.back.AwpBackModels.register();
        com.mike.habitrainskins.client.wand.AstralWandRenderer.register();
        com.mike.habitrainskins.client.wand.AstralWandAnimation.register();
        com.mike.habitrainskins.client.claw.ClawMeshModel.register();
        com.mike.habitrainskins.client.claw.ClawAnimation.register();
        com.mike.habitrainskins.client.baguette.BaguetteModels.register();
        com.mike.habitrainskins.client.baguette.BaguetteClient.register();
        com.mike.habitrainskins.client.hat.ChickGrowthModels.register();

        // 帽子：注册客户端 tick 与断开连接时的清理
        SkinRenderBindings.register();
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            com.mike.habitrainskins.client.usp.UspPistolModels.clearSessionCaches();
            SkinRenderBindings.clearSessionCaches();
        });
        HatClientState.register();
        SpringHatPhysics.register();
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, renderer, helper, context) -> {
            if (entityType == EntityType.PLAYER && renderer instanceof PlayerRenderer playerRenderer) {
                helper.register(new HatPlayerLayer(playerRenderer));
            }
        });
    }
}
