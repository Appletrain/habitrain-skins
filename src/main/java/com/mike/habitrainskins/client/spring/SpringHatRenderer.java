package com.mike.habitrainskins.client.spring;

import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.SpringHatSkin;
import com.mike.habitrainskins.client.hat.HatAppearanceResolver;
import com.mike.habitrainskins.client.hat.HatDisplayPolicy;
import com.mike.habitrainskins.client.hat.HatRenderBuffers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 弹簧帽的实时几何：把 {@link SpringHatPhysics} 算出的位移画成「会弯、会伸缩的一圈线圈 + 顶端绿苹果」。
 *
 * <h2>为什么需要自己画</h2>
 * <p>静态物品模型（{@code models/item/skins/hat/spring_hat.json}）只能表达"一圈固定的弹簧"，
 * 而弹簧的看点恰恰在<b>形变</b>：走路时被甩在身后、急停时回弹、落地时被压短。
 * 皮肤特效 API 的 {@code SkinAnimation} 是"单一墙钟上的周期函数"，天然拿不到实体运动，
 * 所以本模组客户端通过 {@code HatPlayerLayer}（衣柜装备状态）或
 * {@code mixin/client/CustomHeadLayerMixin}（真实佩戴底物）接管头顶渲染，
 * 用每一帧重新生成的几何来表现真实位移。</p>
 *
 * <h2>形变方式</h2>
 * <p>线圈由 {@link SpringHatGeometry} 里 {@code COIL_SEGMENTS}（= 圈数 × 每圈段数，当前 42）段
 * 「沿切线的小方盒」拼成，每一帧重算中心线：起点固定在头顶底座，
 * 终点是"静止终点 + 物理位移"。
 * 于是横向位移自然表现为<b>弯曲</b>（线圈整体倾斜），
 * 纵向位移自然表现为<b>伸缩</b>（圈距变大/变小），两者叠加就是一根真弹簧。</p>
 *
 * <p>本类只在客户端加载；{@link #tryRender} 返回 {@code false} 时调用方回落到原版渲染路径
 * （例如婴儿的头部坐标不同，交由静态模型处理）。应隐藏的帽子返回 true，禁止静态兜底泄露。</p>
 */
@Environment(EnvType.CLIENT)
public final class SpringHatRenderer {

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            HabitrainSkinsMod.MOD_ID, "textures/item/skins/hat/spring_hat.png");

    /**
     * 实体渲染层：贴着光照的 cutout，带法线方向光，观感和玩家模型一致。
     * 用 NoCull 是因为线圈的钢丝方盒在弯到极限时会互相穿插，
     * 剔除背面会让穿插处出现空洞。
     */
    private static final RenderType RENDER_TYPE = RenderType.entityCutoutNoCull(TEXTURE);
    private static final RenderType TRANSLUCENT_RENDER_TYPE = RenderType.entityTranslucent(TEXTURE);

    private static final Vector3f X_AXIS = new Vector3f(1.0F, 0.0F, 0.0F);
    private static final Vector3f Y_AXIS = new Vector3f(0.0F, 1.0F, 0.0F);
    private static final Vector3f Z_AXIS = new Vector3f(0.0F, 0.0F, 1.0F);
    private static final Vector3f CAP_CENTER = new Vector3f(
            0.0F, (SpringHatGeometry.CAP_BOTTOM + SpringHatGeometry.CAP_TOP) * 0.5F, 0.0F);
    private static final Vector3f COLLAR_CENTER = new Vector3f(
            0.0F, (SpringHatGeometry.CAP_TOP + SpringHatGeometry.COLLAR_TOP) * 0.5F, 0.0F);

    /**
     * 把 {@link SpringHatGeometry} 的本地单位换算进 mixin 拿到的头部坐标系。
     *
     * <p>{@code CustomHeadLayer} 调 {@code renderItem} 前做的 {@code translateToHead} 里有
     * {@code scale(0.625,-0.625,-0.625)}，而那个坐标系的单位是 1 格（= 16 个单位），
     * 所以本地 1 单位要乘 {@code 1/16 × 1/0.625 = 0.1}；负号抵消那条链的 Y 镜像。
     * Y 方向的平移量 {@code -0.4 = -0.25/0.625} 把原点从"头顶上方 0.25 格"搬回脖子。</p>
     *
     * <p><b>这三个数与 {@code tools/generate_spring_hat_assets.py} 里 {@code display.head} 的
     * 推导是同一套</b>：静态物品模型（兜底）与这里的实时几何必须落在同一处，
     * 改动其中一边时另一边要一起改（见 README 第 6 节）。</p>
     */
    private static final float HEAD_POSE_SCALE = 0.1F;
    private static final float HEAD_POSE_DROP = 0.4F;

    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private SpringHatRenderer() {
    }

    /**
     * 试着用"带物理的弹簧"接管这次头顶渲染。
     *
     * @return {@code true} 表示已经画完（调用方不要再走原版渲染）；
     *         {@code false} 表示不归我们管，调用方按原版处理
     */
    public static boolean tryRender(LivingEntity entity, ItemStack stack, PoseStack pose,
            MultiBufferSource buffers, int light) {
        if (!SpringHatSkin.matches(stack)) {
            return false;
        }
        return tryRender(entity, stack, pose, buffers, light, HatAppearanceResolver.view(entity));
    }

    public static boolean tryRender(LivingEntity entity, ItemStack stack, PoseStack pose,
            MultiBufferSource buffers, int light, HatDisplayPolicy.View view) {
        // 婴儿的头部坐标系被 CustomHeadLayer 额外做了 translate/scale，
        // "头顶在 y=+8" 这个前提不再成立 —— 交回原版用 display.head 摆放更稳。
        if (!SpringHatSkin.matches(stack)) {
            return false;
        }
        if (!view.visible()) return true;
        if (entity.isBaby()) return false;
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        Scratch scratch = SCRATCH.get();

        // ── 先把「帽子局部坐标系」摆进 mixin 拿到的那个头部坐标系 ──────────────
        // CustomHeadLayer 在调用 renderItem 之前已经做完了 translateToHead：
        //     translate(0, -0.25, 0) → Ry(180) → scale(0.625, -0.625, -0.625)
        // 于是本方法拿到的 pose 是「头部局部坐标系」：**单位是 1 格 = 16 个帽子局部单位**
        // （不是 1/16 格！），+Y 朝下，且被上面那次 Y 取反镜像过。
        // 帽子几何（SpringHatGeometry）用的是 1/16 格 + Y 朝上的本地单位，
        // 所以这里补一次逆变换把它摆正：
        //     scale(1/16 × 1/0.625) = scale(0.1, -0.1, 0.1)   （-Y 抵消 translateToHead 的镜像）
        //     translate(0, -0.25/0.625, 0) = translate(0, -0.4, 0)  （把原点搬回脖子）
        // 之后 emitBox 里那一次 Y 取反、以及下面的位移换算，全部按帽子局部单位来。
        // 若这里不补：几何会被按"格"解释，整顶帽子落到脖子下方 4~13 格处（完全看不到）。
        pose.pushPose();
        pose.translate(0.0F, -HEAD_POSE_DROP, 0.0F);
        pose.scale(HEAD_POSE_SCALE, -HEAD_POSE_SCALE, HEAD_POSE_SCALE);

        // ── 世界位移 → 帽子局部坐标系（单位 = 1/16 格）────────────────────
        // pose 的 3×3 此时已经把「帽子局部单位 → 相机相对世界」的旋转与缩放全都包含进去
        // （含上面那次 1/16 与实体/模型的均匀缩放），所以取逆即可把世界位移换算成帽子局部
        // 单位，不需要再手工乘 16。
        Matrix4f matrix = pose.last().pose();
        Matrix3f rotationWithScale = scratch.rotationWithScale.set(matrix);
        SpringHatPhysics.worldOffset(entity.getId(), partialTick, scratch.offsetWorld);
        // 注意 transform(...) 是就地变换并返回同一个对象，所以结果必须拷进自己的向量
        scratch.local.set(rotationWithScale.invert(scratch.inverse).transform(scratch.offsetWorld));
        // emitBox 发射顶点时会把 Y 取反，这里同样取反，得到的才是"Y 朝上"的帽子局部位移
        scratch.local.y = 0.0F;
        Vector3f local = scratch.local;
        // 顶点的矩阵与法线矩阵都取自这一帧的姿态快照
        PoseStack.Pose snapshot = pose.last();

        // ── 线圈中心线：起点固定在底座，终点 = 静止终点 + 位移 ─────────────
        scratch.base.set(0.0F, SpringHatGeometry.COIL_BOTTOM, 0.0F);
        scratch.end.set(local.x, SpringHatGeometry.COIL_BOTTOM + SpringHatGeometry.COIL_LENGTH + local.y, local.z);

        scratch.axisVector.set(scratch.end).sub(scratch.base);
        float length = scratch.axisVector.length();
        if (length < SpringHatGeometry.MIN_COIL_LENGTH) {
            // 压缩到下限：再短轴线就反了，按最短长度重新摆终点。
            // 长度真的为 0（尚未出现，但别让 normalize 掉进 0×∞=NaN）时退回 +Y。
            if (length > 1.0E-4F) {
                scratch.axisVector.div(length);
            } else {
                scratch.axisVector.set(0.0F, 1.0F, 0.0F);
            }
            length = SpringHatGeometry.MIN_COIL_LENGTH;
            scratch.end.set(scratch.base).fma(length, scratch.axisVector);
        } else {
            scratch.axisVector.div(length);
        }
        scratch.dir.set(scratch.axisVector);

        Vector3f helper = Math.abs(scratch.dir.z) < 0.9F ? Z_AXIS : X_AXIS;
        scratch.u.set(scratch.dir).cross(helper).normalize();
        scratch.v.set(scratch.dir).cross(scratch.u).normalize();

        VertexConsumer vc = HatRenderBuffers.alpha(buffers.getBuffer(view.opacity() < 1
                ? TRANSLUCENT_RENDER_TYPE : RENDER_TYPE), view.opacity());
        emitMount(vc, snapshot, light);

        // 螺旋中心线采样
        for (int i = 0; i <= SpringHatGeometry.COIL_SEGMENTS; i++) {
            float t = i / (float) SpringHatGeometry.COIL_SEGMENTS;
            float theta = Mth.TWO_PI * SpringHatGeometry.COIL_TURNS * t;
            scratch.points[i].set(scratch.base)
                    .fma(length * t, scratch.dir)
                    .fma(SpringHatGeometry.COIL_RADIUS * Mth.cos(theta), scratch.u)
                    .fma(SpringHatGeometry.COIL_RADIUS * Mth.sin(theta), scratch.v);
        }

        // 每段钢丝：一个沿切线的方盒；截面朝向取"径向"，这样四个侧面的明暗稳定
        Vector3f previous = scratch.points[0];
        for (int i = 1; i <= SpringHatGeometry.COIL_SEGMENTS; i++) {
            Vector3f current = scratch.points[i];
            scratch.tmp.set(current).sub(previous);
            float segment = scratch.tmp.length();
            if (segment > 1.0E-4F) {
                scratch.tmp.div(segment);                      // 切线方向
                scratch.center.set(previous).add(current).mul(0.5F);
                scratch.radial.set(previous).sub(scratch.base);
                scratch.radial.fma(-scratch.radial.dot(scratch.dir), scratch.dir);
                if (scratch.radial.lengthSquared() < 1.0E-6F) {
                    scratch.radial.set(scratch.u);
                }
                scratch.radial.normalize();
                // 截面基：ay 沿钢丝，ax 取径向（先与 ay 正交化），az = ax × ay
                scratch.ax.set(scratch.radial).fma(-scratch.radial.dot(scratch.tmp), scratch.tmp).normalize();
                scratch.az.set(scratch.ax).cross(scratch.tmp);
                SpringHatGeometry.emitBox(vc, snapshot, scratch.center, scratch.ax, scratch.tmp, scratch.az,
                        SpringHatGeometry.WIRE * 0.5F,
                        segment * 0.5F + SpringHatGeometry.WIRE * 0.35F,
                        SpringHatGeometry.WIRE * 0.5F,
                        SpringHatGeometry.STEEL_TOP, SpringHatGeometry.STEEL_END, SpringHatGeometry.STEEL_SIDE,
                        light, OverlayTexture.NO_OVERLAY);
            }
            previous = current;
        }

        emitApple(vc, snapshot, scratch, light);
        pose.popPose();
        return true;
    }

    /**
     * 顶端绿苹果：用三层收放的果肉、果梗和一片侧叶拼成原版像素风轮廓。
     * 整颗苹果沿弹簧当前轴线摆放，因此甩动时会与弹簧末端保持刚性连接。
     */
    private static void emitApple(VertexConsumer vc, PoseStack.Pose pose, Scratch scratch, int light) {
        emitApplePart(vc, pose, scratch, 0.0F, SpringHatGeometry.APPLE_LOWER_TOP,
                0.0F, 0.0F, SpringHatGeometry.APPLE_LOWER_HALF, SpringHatGeometry.APPLE_LOWER_HALF,
                SpringHatGeometry.APPLE_TOP, SpringHatGeometry.APPLE_BOTTOM, SpringHatGeometry.APPLE_SIDE, light);
        emitApplePart(vc, pose, scratch, SpringHatGeometry.APPLE_MIDDLE_BOTTOM,
                SpringHatGeometry.APPLE_MIDDLE_TOP, 0.0F, 0.0F,
                SpringHatGeometry.APPLE_MIDDLE_HALF, SpringHatGeometry.APPLE_MIDDLE_HALF,
                SpringHatGeometry.APPLE_TOP, SpringHatGeometry.APPLE_BOTTOM, SpringHatGeometry.APPLE_SIDE, light);
        emitApplePart(vc, pose, scratch, SpringHatGeometry.APPLE_UPPER_BOTTOM,
                SpringHatGeometry.APPLE_BODY_TOP, 0.0F, 0.0F,
                SpringHatGeometry.APPLE_UPPER_HALF, SpringHatGeometry.APPLE_UPPER_HALF,
                SpringHatGeometry.APPLE_TOP, SpringHatGeometry.APPLE_BOTTOM, SpringHatGeometry.APPLE_SIDE, light);

        emitApplePart(vc, pose, scratch, SpringHatGeometry.APPLE_BODY_TOP, SpringHatGeometry.STEM_TOP,
                0.0F, 0.0F, SpringHatGeometry.STEM_HALF, SpringHatGeometry.STEM_HALF,
                SpringHatGeometry.STEM_TOP_UV, SpringHatGeometry.STEM_SIDE, SpringHatGeometry.STEM_SIDE, light);

        float leafHalfX = (SpringHatGeometry.LEAF_X_MAX - SpringHatGeometry.LEAF_X_MIN) * 0.5F;
        float leafCenterX = (SpringHatGeometry.LEAF_X_MAX + SpringHatGeometry.LEAF_X_MIN) * 0.5F;
        emitApplePart(vc, pose, scratch, SpringHatGeometry.LEAF_BOTTOM, SpringHatGeometry.LEAF_TOP,
                leafCenterX, 0.0F, leafHalfX, SpringHatGeometry.LEAF_HALF_Z,
                SpringHatGeometry.LEAF, SpringHatGeometry.LEAF, SpringHatGeometry.LEAF, light);
    }

    /** 发射一个以弹簧末端为原点、以当前弹簧轴线为 Y 轴的苹果零件。 */
    private static void emitApplePart(VertexConsumer vc, PoseStack.Pose pose, Scratch scratch,
            float bottom, float top, float offsetX, float offsetZ, float halfX, float halfZ,
            SpringHatGeometry.Uv topUv, SpringHatGeometry.Uv bottomUv, SpringHatGeometry.Uv sideUv, int light) {
        float middle = (bottom + top) * 0.5F;
        scratch.center.set(scratch.end)
                .fma(middle, scratch.dir)
                .fma(offsetX, scratch.u)
                .fma(offsetZ, scratch.v);
        SpringHatGeometry.emitBox(vc, pose, scratch.center, scratch.u, scratch.dir, scratch.v,
                halfX, (top - bottom) * 0.5F, halfZ,
                topUv, bottomUv, sideUv, light, OverlayTexture.NO_OVERLAY);
    }

    /** 底座 + 凸台：固定在头上，不参与形变。 */
    private static void emitMount(VertexConsumer vc, PoseStack.Pose pose, int light) {
        SpringHatGeometry.emitBox(vc, pose, CAP_CENTER, X_AXIS, Y_AXIS, Z_AXIS,
                SpringHatGeometry.CAP_HALF, (SpringHatGeometry.CAP_TOP - SpringHatGeometry.CAP_BOTTOM) * 0.5F,
                SpringHatGeometry.CAP_HALF,
                SpringHatGeometry.BRASS_TOP, SpringHatGeometry.BRASS_SIDE, SpringHatGeometry.BRASS_SIDE,
                light, OverlayTexture.NO_OVERLAY);

        SpringHatGeometry.emitBox(vc, pose, COLLAR_CENTER, X_AXIS, Y_AXIS, Z_AXIS,
                SpringHatGeometry.COLLAR_HALF, (SpringHatGeometry.COLLAR_TOP - SpringHatGeometry.CAP_TOP) * 0.5F,
                SpringHatGeometry.COLLAR_HALF,
                SpringHatGeometry.BRASS_SIDE, SpringHatGeometry.BRASS_SIDE, SpringHatGeometry.COLLAR_SIDE,
                light, OverlayTexture.NO_OVERLAY);
    }

    /**
     * 渲染线程上复用的临时向量/矩阵。
     *
     * <p>一顶帽子每帧要生成几十个盒子，逐帧分配几十个 {@link Vector3f} 会给 GC 送垃圾；
     * 用 ThreadLocal 而不是静态字段，是为了对任何可能在别的线程调用实体渲染的情况都安全。</p>
     */
    private static final class Scratch {
        private final Vector3f[] points = new Vector3f[SpringHatGeometry.COIL_SEGMENTS + 1];
        private final Vector3f base = new Vector3f();
        private final Vector3f end = new Vector3f();
        private final Vector3f axisVector = new Vector3f();
        private final Vector3f dir = new Vector3f();
        private final Vector3f u = new Vector3f();
        private final Vector3f v = new Vector3f();
        private final Vector3f tmp = new Vector3f();
        private final Vector3f ax = new Vector3f();
        private final Vector3f az = new Vector3f();
        private final Vector3f center = new Vector3f();
        private final Vector3f radial = new Vector3f();
        private final Vector3f offsetWorld = new Vector3f();
        private final Vector3f local = new Vector3f();
        private final Matrix3f rotationWithScale = new Matrix3f();
        private final Matrix3f inverse = new Matrix3f();

        private Scratch() {
            for (int i = 0; i < points.length; i++) {
                points[i] = new Vector3f();
            }
        }
    }
}
