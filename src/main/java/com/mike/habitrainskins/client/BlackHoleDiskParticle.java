package com.mike.habitrainskins.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/**
 * 吸积盘粒子：一张贴着盘面、绕自身法线自转的圆形贴图。
 *
 * <p>它不是 billboard（不像大多数原版粒子永远正对镜头），而是<b>平放在世界里</b>、
 * 只带一点点仰角。这正是“3D 黑洞”的关键：从不同高度看过去，盘面会呈现不同开合度的
 * 椭圆，而不是一张永远平贴屏幕的贴图。</p>
 *
 * <h2>动画连续性</h2>
 * <ul>
 *   <li>自转是<b>先快后慢</b>的：若直接用“当前角速度 × 时间”会在大约 1 秒处出现折角，
 *       所以对线性衰减的角速度做了积分：{@code φ(t) = φ₀ + ω₀t + (ω₁-ω₀)t²/(2T)}，
 *       相位因此一阶连续，减速过程看不出接缝；</li>
 *   <li>缩放与透明度都是 smoothstep 曲线，并在 {@code render} 里按 partialTick 求值，
 *       所以是按帧平滑而不是 20Hz 阶跃。</li>
 * </ul>
 */
public final class BlackHoleDiskParticle extends TextureSheetParticle {

    private static final int LIFETIME = 44;
    /** 盘面贴图的基准直径（格）。 */
    private static final float BASE_SIZE = 2.3F;
    /**
     * 盘面倾角：绕 X 转 78°，使盘面法线从 +Y 偏转 12°。
     * 粒子是双面的，所以法线朝上还是朝下不影响观感——写清楚符号只是为了避免误读。
     */
    private static final float TILT = (float) Math.toRadians(78.0D);
    private static final float GROW_END = 0.14F;
    private static final float FADE_START = 0.62F;

    private final float phase;
    private final float sizeScale;
    private final float startSpin;
    private final float endSpin;
    private final Quaternionf rotation = new Quaternionf();

    private BlackHoleDiskParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        super(level, x, y, z, 0.0D, 0.0D, 0.0D);
        this.pickSprite(sprites);
        this.lifetime = LIFETIME;
        this.gravity = 0.0F;
        this.friction = 1.0F;
        this.hasPhysics = false;
        this.quadSize = BASE_SIZE;
        this.phase = this.random.nextFloat() * (float) (Math.PI * 2.0);
        // 三层同时生成时会各自得到不同的尺度与相位，叠出厚度感。
        this.sizeScale = 0.72F + this.random.nextFloat() * 0.5F;
        // 先快后慢：起爆瞬间是“甩起来”的，之后逐渐稳定，符合吸积盘被甩开的直觉。
        this.startSpin = 0.40F + this.random.nextFloat() * 0.12F;
        this.endSpin = 0.09F + this.random.nextFloat() * 0.05F;
        this.setColor(1.0F, 1.0F, 1.0F);
        this.setAlpha(0.0F);
    }

    public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (type, level, x, y, z, vx, vy, vz) -> new BlackHoleDiskParticle(level, x, y, z, sprites);
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        float elapsed = this.age + partialTicks;
        float t = Mth.clamp(elapsed / LIFETIME, 0.0F, 1.0F);
        this.setAlpha(alphaProfile(t));

        // 角速度线性衰减的积分；elapsed 连续增长，因此相位不会跳。
        float spin = this.phase + this.startSpin * elapsed
                + (this.endSpin - this.startSpin) * elapsed * elapsed / (2.0F * LIFETIME);

        // 先把粒子面放平（粒子本地法线 +Z -> 世界上方），再绕本地 Z 轴自转。
        Quaternionf rotation = this.rotation.rotationX(TILT).rotateZ(spin);
        this.renderRotatedQuad(buffer, camera, rotation, partialTicks);
    }

    @Override
    public float getQuadSize(float partialTicks) {
        float t = Mth.clamp((this.age + partialTicks) / LIFETIME, 0.0F, 1.0F);
        return BASE_SIZE * this.sizeScale * sizeProfile(t);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    protected int getLightColor(float partialTicks) {
        return LightTexture.FULL_BRIGHT;
    }

    private static float sizeProfile(float t) {
        if (t < GROW_END) {
            return smoothstep(0.15F, 1.0F, t / GROW_END);
        }
        if (t < FADE_START) {
            return smoothstep(1.0F, 1.12F, (t - GROW_END) / (FADE_START - GROW_END));
        }
        return smoothstep(1.12F, 1.75F, (t - FADE_START) / (1.0F - FADE_START));
    }

    private static float alphaProfile(float t) {
        if (t < GROW_END) {
            return smoothstep(0.0F, 0.95F, t / GROW_END);
        }
        if (t <= FADE_START) {
            return 0.95F;
        }
        return 0.95F * (1.0F - smoothstep(0.0F, 1.0F, (t - FADE_START) / (1.0F - FADE_START)));
    }

    private static float smoothstep(float from, float to, float t) {
        float clamped = Mth.clamp(t, 0.0F, 1.0F);
        float eased = clamped * clamped * (3.0F - 2.0F * clamped);
        return from + (to - from) * eased;
    }
}
