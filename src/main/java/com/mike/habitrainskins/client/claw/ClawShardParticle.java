package com.mike.habitrainskins.client.claw;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/**
 * 命中瞬间从刃口迸出的翠绿碎晶。
 *
 * <p>自发光、快速缩小并淡出：它是一块崩下来的刃屑，不是一团烟。绕自身法线自转，
 * 让它在一片碎片里也不会看成"贴纸"。颜色在深翠与薄荷之间随机，和刃身的渐变同源。</p>
 */
public final class ClawShardParticle extends TextureSheetParticle {
    /** 深翠 → 亮薄荷：与刃身贴图的色阶一致。 */
    private static final float[] DEEP = {.10f, .78f, .46f};
    private static final float[] MINT = {.60f, 1.00f, .80f};

    private final float spin;
    private final float size;
    private final org.joml.Quaternionf rotation = new org.joml.Quaternionf();

    private ClawShardParticle(ClientLevel level, double x, double y, double z,
            double vx, double vy, double vz, SpriteSet sprites) {
        super(level, x, y, z, vx, vy, vz);
        // The server supplies an oriented impact burst. Particle's default constructor
        // randomizes velocity, so restore it to preserve the cut's direction.
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.pickSprite(sprites);
        this.lifetime = 9 + this.random.nextInt(9);
        this.gravity = .055f;
        this.friction = .86f;
        this.hasPhysics = false;
        this.size = .055f + this.random.nextFloat() * .055f;
        this.quadSize = this.size;
        this.spin = (this.random.nextBoolean() ? 1f : -1f) * (.20f + this.random.nextFloat() * .32f);
        float mix = this.random.nextFloat();
        this.setColor(DEEP[0] + (MINT[0] - DEEP[0]) * mix,
                DEEP[1] + (MINT[1] - DEEP[1]) * mix,
                DEEP[2] + (MINT[2] - DEEP[2]) * mix);
        this.setAlpha(1f);
    }

    public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (type, level, x, y, z, vx, vy, vz) ->
                new ClawShardParticle(level, x, y, z, vx, vy, vz, sprites);
    }

    @Override
    public void tick() {
        super.tick();
        this.oRoll = this.roll;
        this.roll += this.spin;
    }

    @Override
    public void render(com.mojang.blaze3d.vertex.VertexConsumer buffer,
            net.minecraft.client.Camera camera, float partialTicks) {
        // 透明度按帧衰减：20 Hz 的 tick 会看出台阶。
        float t = Mth.clamp((this.age + partialTicks) / this.lifetime, 0f, 1f);
        this.setAlpha(1f - t * t);
        var facing = this.rotation.identity();
        this.getFacingCameraMode().setRotation(facing, camera, partialTicks);
        facing.rotateZ(Mth.lerp(partialTicks, this.oRoll, this.roll));
        this.renderRotatedQuad(buffer, camera, facing, partialTicks);
    }

    @Override
    public float getQuadSize(float partialTicks) {
        float t = Mth.clamp((this.age + partialTicks) / this.lifetime, 0f, 1f);
        return this.size * (1f - .72f * t);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    /** 碎晶要"自己发光"，否则夜里看不见。 */
    @Override
    protected int getLightColor(float partialTicks) {
        return LightTexture.FULL_BRIGHT;
    }
}
