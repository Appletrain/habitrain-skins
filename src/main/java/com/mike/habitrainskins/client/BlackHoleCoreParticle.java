package com.mike.habitrainskins.client;

import com.mike.habitrainskins.effect.BlackHoleParticles;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/**
 * 黑洞爆炸的<b>核心</b>粒子，同时也是整段特效的<b>导演</b>。
 *
 * <p>它自己只画一张正对镜头的贴图（纯黑视界 + 光子环 + 外发光），
 * 其余所有表现——向内塌缩的暗雾、沿盘面旋进的火花、释放时的水平冲击环、余韵烟雾——
 * 都由它在客户端本地按 tick 生成。这样做有三个好处：</p>
 *
 * <ul>
 *   <li><b>只有一个粒子走网络</b>，其余全是本地粒子，特效不会因为丢包/延迟而断帧；</li>
 *   <li>时间轴由粒子年龄驱动，天然与帧率无关；</li>
 *   <li>缩放/透明度按<b>帧</b>插值（不是按 tick），因此 20Hz 的位置更新不会让动画一顿一顿。</li>
 * </ul>
 *
 * <p>时间轴（{@value #LIFETIME} tick ≈ 2.3 秒）：</p>
 * <ol>
 *   <li>0–6：塌缩 —— 亮闪一下，外圈暗物质向爆心收拢，视界从很大缩到正常大小；</li>
 *   <li>6–30：事件视界 —— 吸积盘自转，火花沿盘面旋进；</li>
 *   <li>30–46：释放 —— 视界扩张并淡出，水平冲击环向外扩散，留下少量烟雾。</li>
 * </ol>
 */
public final class BlackHoleCoreParticle extends TextureSheetParticle {

    private static final int LIFETIME = 46;
    private static final float TAU = (float) (Math.PI * 2.0);
    /** 视界“正常大小”时的屏幕尺寸（格）。 */
    private static final float BASE_SIZE = 1.5F;
    /** 塌缩阶段的结束 tick。 */
    private static final int COLLAPSE_END_TICK = 6;
    /** 塌缩结束的进度，与 {@link #COLLAPSE_END_TICK} 对应。 */
    private static final float COLLAPSE_END = (float) COLLAPSE_END_TICK / LIFETIME;
    /** 释放开始的进度：与服务端的释放音效共用 {@link BlackHoleParticles#RELEASE_DELAY_TICKS}。 */
    private static final float RELEASE_START = (float) BlackHoleParticles.RELEASE_DELAY_TICKS / LIFETIME;
    private static final float FADE_START = 0.72F;

    private final float rollSpeed;
    private final Quaternionf rotation = new Quaternionf();

    private BlackHoleCoreParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        super(level, x, y, z, 0.0D, 0.0D, 0.0D);
        this.pickSprite(sprites);
        this.lifetime = LIFETIME;
        this.gravity = 0.0F;
        // friction 保持 1、速度保持 0：核心停在爆点，位移全部由缩放/透明度表现。
        this.friction = 1.0F;
        this.hasPhysics = false;
        this.quadSize = BASE_SIZE;
        this.rollSpeed = (this.random.nextBoolean() ? 1.0F : -1.0F) * (0.035F + this.random.nextFloat() * 0.02F);
        this.setColor(1.0F, 1.0F, 1.0F);
        this.setAlpha(1.0F);
    }

    public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (type, level, x, y, z, vx, vy, vz) -> new BlackHoleCoreParticle(level, x, y, z, sprites);
    }

    @Override
    public void tick() {
        super.tick();
        // 贴图在屏幕平面内缓慢自转：用 oRoll/roll 让渲染时按 partialTick 插值。
        this.oRoll = this.roll;
        this.roll += this.rollSpeed;
        this.choreography(this.age);
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        // 透明度按帧设置：20Hz 的 tick 衰减会看出台阶。
        this.setAlpha(alphaProfile(progress(partialTicks)));
        Quaternionf rotation = this.rotation.identity();
        this.getFacingCameraMode().setRotation(rotation, camera, partialTicks);
        if (this.roll != 0.0F) {
            rotation.rotateZ(Mth.lerp(partialTicks, this.oRoll, this.roll));
        }
        this.renderRotatedQuad(buffer, camera, rotation, partialTicks);
    }

    @Override
    public float getQuadSize(float partialTicks) {
        float t = progress(partialTicks);
        // 轻微脉动：连续正弦，不会引入跳变。
        float pulse = 1.0F + 0.035F * Mth.sin(t * LIFETIME * 0.42F);
        return BASE_SIZE * scaleProfile(t) * pulse;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    /** 黑洞要“自己发光”：不受周围亮度影响，否则夜里完全看不见。 */
    @Override
    protected int getLightColor(float partialTicks) {
        return LightTexture.FULL_BRIGHT;
    }

    // ────────────────────────────────────────────────────────────────
    //  时间轴
    // ────────────────────────────────────────────────────────────────

    private void choreography(int age) {
        if (age == 1) {
            // ① 亮闪（顶掉被抑制的原版爆炸闪光）+ 两圈向内收的暗物质
            this.level.addParticle(ParticleTypes.FLASH, this.x, this.y + 0.1D, this.z, 0.0D, 0.0D, 0.0D);
            this.ring(1.3F, 16, ParticleTypes.SQUID_INK, 0.10F, 0.0F);
            this.ring(2.1F, 12, ParticleTypes.LARGE_SMOKE, 0.05F, 0.02F);
            this.spawnAccretionDisks();
        }
        if (age >= 2 && age <= 8) {
            // 半径随时间收缩 + 速度指向爆心 => 视觉上的“被吸进去”
            this.ring(3.4F - age * 0.30F, 4, ParticleTypes.REVERSE_PORTAL, 0.13F, 0.01F);
        }
        if (age >= COLLAPSE_END_TICK && age <= BlackHoleParticles.RELEASE_DELAY_TICKS) {
            this.orbitSparks(age);
        }
        if (age == BlackHoleParticles.RELEASE_DELAY_TICKS) {
            this.shockwave();
        }
        if (age > BlackHoleParticles.RELEASE_DELAY_TICKS + 4) {
            this.afterglow();
        }
    }

    /** 三层不同高度/相位的吸积盘，叠出厚度感。 */
    private void spawnAccretionDisks() {
        this.level.addParticle(BlackHoleParticles.BLACK_HOLE_DISK, this.x, this.y + 0.02D, this.z, 0.0D, 0.0D, 0.0D);
        this.level.addParticle(BlackHoleParticles.BLACK_HOLE_DISK, this.x, this.y + 0.13D, this.z, 0.0D, 0.0D, 0.0D);
        this.level.addParticle(BlackHoleParticles.BLACK_HOLE_DISK, this.x, this.y - 0.09D, this.z, 0.0D, 0.0D, 0.0D);
    }

    /**
     * 一圈粒子。
     *
     * @param inward 速度朝内的比例；取负值即为向外扩散（释放阶段用）
     */
    private void ring(float radius, int count, ParticleOptions options, float inward, float lift) {
        for (int i = 0; i < count; i++) {
            double angle = (i + this.random.nextDouble() * 0.6D) / count * TAU;
            double dx = Math.cos(angle) * radius;
            double dz = Math.sin(angle) * radius;
            this.level.addParticle(options,
                    this.x + dx, this.y + this.random.nextDouble() * 0.3D, this.z + dz,
                    -dx * inward, lift, -dz * inward);
        }
    }

    /**
     * 沿盘面旋进的火花。
     *
     * <p>原版粒子一旦生成就无法再改速度，所以“公转”是靠每 tick 在旋转的相位上
     * 补点实现的：切向速度 + 一点点向内速度，看起来就是在绕圈并慢慢掉进去。</p>
     */
    private void orbitSparks(int age) {
        float phase = age * 0.42F;
        int count = 2 + (age % 3 == 0 ? 1 : 0);
        for (int i = 0; i < count; i++) {
            double angle = phase + i * (TAU / count);
            double radius = 1.1D + this.random.nextDouble() * 2.5D;
            double px = this.x + Math.cos(angle) * radius;
            double pz = this.z + Math.sin(angle) * radius;
            double py = this.y + (this.random.nextDouble() - 0.5D) * 0.22D;
            double vx = -Math.sin(angle) * 0.16D - Math.cos(angle) * 0.05D;
            double vz = Math.cos(angle) * 0.16D - Math.sin(angle) * 0.05D;
            this.level.addParticle(sparkFor(i, age), px, py, pz, vx, 0.015D, vz);
        }
    }

    private ParticleOptions sparkFor(int index, int age) {
        return switch ((index + age) % 4) {
            case 0 -> ParticleTypes.ELECTRIC_SPARK;
            case 1 -> ParticleTypes.SOUL_FIRE_FLAME;
            case 2 -> ParticleTypes.END_ROD;
            default -> ParticleTypes.REVERSE_PORTAL;
        };
    }

    /** 释放：一圈水平扩散的云 + 发光的余波。 */
    private void shockwave() {
        int count = 28;
        for (int i = 0; i < count; i++) {
            double angle = (double) i / count * TAU;
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            this.level.addParticle(ParticleTypes.CLOUD,
                    this.x + dx * 0.5D, this.y + 0.06D, this.z + dz * 0.5D, dx * 0.62D, 0.02D, dz * 0.62D);
            if ((i & 1) == 0) {
                this.level.addParticle(ParticleTypes.END_ROD,
                        this.x + dx * 0.35D, this.y + 0.12D, this.z + dz * 0.35D, dx * 0.45D, 0.03D, dz * 0.45D);
            }
        }
        this.ring(2.6F, 14, ParticleTypes.SMOKE, -0.05F, 0.03F);
    }

    /** 余韵：慢慢散掉的烟与暗雾，避免镜头切回时“空得突兀”。 */
    private void afterglow() {
        if (this.random.nextFloat() < 0.6F) {
            this.level.addParticle(ParticleTypes.LARGE_SMOKE,
                    this.x + this.jitter(1.5D), this.y + this.random.nextDouble() * 0.6D, this.z + this.jitter(1.5D),
                    0.0D, 0.01D, 0.0D);
        }
        if (this.random.nextFloat() < 0.3F) {
            this.level.addParticle(ParticleTypes.SQUID_INK,
                    this.x + this.jitter(1.2D), this.y + this.random.nextDouble() * 0.5D, this.z + this.jitter(1.2D),
                    0.0D, 0.005D, 0.0D);
        }
    }

    private double jitter(double spread) {
        return (this.random.nextDouble() - 0.5D) * 2.0D * spread;
    }

    // ────────────────────────────────────────────────────────────────
    //  曲线：全部用 smoothstep，保证一阶连续（不会有“折角”）
    // ────────────────────────────────────────────────────────────────

    private float progress(float partialTicks) {
        return Mth.clamp((this.age + partialTicks) / LIFETIME, 0.0F, 1.0F);
    }

    private static float scaleProfile(float t) {
        if (t < COLLAPSE_END) {
            return smoothstep(2.35F, 1.0F, t / COLLAPSE_END);
        }
        if (t < RELEASE_START) {
            return smoothstep(1.0F, 1.14F, (t - COLLAPSE_END) / (RELEASE_START - COLLAPSE_END));
        }
        return smoothstep(1.14F, 2.25F, (t - RELEASE_START) / (1.0F - RELEASE_START));
    }

    private static float alphaProfile(float t) {
        if (t <= FADE_START) {
            return 1.0F;
        }
        return 1.0F - smoothstep(0.0F, 1.0F, (t - FADE_START) / (1.0F - FADE_START));
    }

    private static float smoothstep(float from, float to, float t) {
        float clamped = Mth.clamp(t, 0.0F, 1.0F);
        float eased = clamped * clamped * (3.0F - 2.0F * clamped);
        return from + (to - from) * eased;
    }
}
