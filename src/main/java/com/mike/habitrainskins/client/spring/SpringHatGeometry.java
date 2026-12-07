package com.mike.habitrainskins.client.spring;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 弹簧帽的几何常量与「发射一个方盒」的底层工具。
 *
 * <h2>坐标系</h2>
 * <p>本类里的所有数字都在<b>帽子局部坐标系</b>中，约定与离线脚本完全一致：</p>
 * <ul>
 *   <li>原点 = 玩家头部模型的枢轴（= 脖子），单位 = 1/16 格；</li>
 *   <li><b>Y 轴朝上</b>，所以头顶在 {@code y = +8}（玩家头部是 8×8×8 的立方体）；</li>
 *   <li>X 向右、Z 向后（正前方是 -Z），与头部模型一致。</li>
 * </ul>
 * <p>而 mixin 拿到的 {@code PoseStack} 是原版 {@code CustomHeadLayer#translateToHead} 之后的
 * 「头部局部坐标系」：单位是 <b>1 格（= 16 个本类单位）</b>、<b>+Y 朝下</b>，
 * 而且已经被 {@code scale(0.625,-0.625,-0.625)} 镜像过一次。
 * {@link SpringHatRenderer} 在发射几何前会 push 一次补偿姿态
 * （{@code translate(0,-0.4,0)} + {@code scale(0.1,-0.1,0.1)}，推导见那边的常量注释），
 * 从那之后本类的单位/方向才成立。
 * {@link #emitBox} 发射顶点时还会把 Y 取反一次：这一步与补偿姿态里 Y 的 {@code -0.1}
 * 相乘正好还原成"Y 朝上"，同时它也让位移换算（{@code SpringHatRenderer} 里的
 * {@code local.y = -local.y}）保持在同一套符号上。</p>
 *
 * <h2>为什么不是「一个 ModelPart」</h2>
 * <p>弹簧要随物理实时弯曲、伸缩，几何每帧都不同，无法用静态 {@code ModelPart.Cube} 表达，
 * 所以这里直接往 {@link VertexConsumer} 写四边形。每个盒子的 6 个面都按
 * 「法线 = 对应基向量」给出显式法线，光照与原版实体一致。</p>
 *
 * <p><b>参数来源</b>：{@code tools/generate_spring_hat_assets.py}（静态物品模型与贴图）与
 * {@code tools/preview_spring_hat.py}（离线预览）里有一份数值完全相同的副本，
 * 改动几何时必须三处一起改。</p>
 */
final class SpringHatGeometry {

    // ── 几何参数（1 单位 = 1/16 格，Y 轴朝上，原点在头部枢轴）──────────────
    /** 头顶高度：玩家头部 8×8×8，枢轴在脖子。 */
    static final float HEAD_TOP = 8.0F;
    /** 底座半宽 → 9×9，比 8×8 的头略宽一圈。 */
    static final float CAP_HALF = 4.5F;
    /** 底座底面：与头顶齐平，避免金属底座切进玩家额头和头发层。 */
    static final float CAP_BOTTOM = HEAD_TOP;
    static final float CAP_TOP = 10.2F;
    /** 底座上的小凸台，弹簧从这里长出来。 */
    static final float COLLAR_HALF = 1.9F;
    static final float COLLAR_TOP = 11.2F;
    /** 弹簧起点 = 凸台顶面。 */
    static final float COIL_BOTTOM = 11.2F;
    /** 线圈半径：内缘 1.9 ≈ 凸台边缘，看上去是"接上去"的。 */
    static final float COIL_RADIUS = 2.5F;
    /** 静止时的弹簧长度（沿轴）。 */
    static final float COIL_LENGTH = 6.8F;
    static final float COIL_TURNS = 3.5F;
    static final int SEGMENTS_PER_TURN = 12;
    /** 钢丝正方形截面边长；1.0 = 正好 1 像素，原版味最足。 */
    static final float WIRE = 1.0F;
    // ── 顶端绿苹果（所有 Y 都相对弹簧末端）─────────────────────────────
    /** 苹果下层：收窄底部，避免看成一个绿色方块。 */
    static final float APPLE_LOWER_HALF = 1.6F;
    static final float APPLE_LOWER_TOP = 0.8F;
    /** 苹果主体：最宽的一层。 */
    static final float APPLE_MIDDLE_HALF = 2.3F;
    static final float APPLE_MIDDLE_BOTTOM = 0.6F;
    static final float APPLE_MIDDLE_TOP = 3.4F;
    /** 苹果肩部：再次收窄，留出果梗。 */
    static final float APPLE_UPPER_HALF = 1.8F;
    static final float APPLE_UPPER_BOTTOM = 3.0F;
    static final float APPLE_BODY_TOP = 4.0F;
    /** 果梗和叶片。 */
    static final float STEM_HALF = 0.35F;
    static final float STEM_TOP = 5.2F;
    static final float LEAF_X_MIN = 0.2F;
    static final float LEAF_X_MAX = 1.8F;
    static final float LEAF_BOTTOM = 4.4F;
    static final float LEAF_TOP = 4.9F;
    static final float LEAF_HALF_Z = 0.25F;

    /** 线圈离散总段数。 */
    static final int COIL_SEGMENTS = Math.round(COIL_TURNS * SEGMENTS_PER_TURN);
    /**
     * 弹簧被压到的最短长度。
     *
     * <p>取 4.0 而不是"压到 0"：3.5 圈压到 4.0 时圈距 1.14，刚好还比钢线（1.0）宽一点点，
     * 看上去是"弹簧压到底"而不是"变成一根圆柱"。物理与几何都夹在这个下限上。</p>
     */
    static final float MIN_COIL_LENGTH = 4.0F;

    // ── 16×16 色板图集里的矩形（与 Python ATLAS 一一对应，单位 = 像素）────────
    /** 像素 → 归一化 UV：{@code entityCutoutNoCull} 直接绑定贴图，UV 必须是 0..1。 */
    static final float PIXEL = 1.0F / 16.0F;
    static final Uv BRASS_TOP = new Uv(0, 0, 4, 4);
    static final Uv BRASS_SIDE = new Uv(4, 0, 8, 4);
    static final Uv STEEL_SIDE = new Uv(8, 0, 12, 4);
    static final Uv STEEL_END = new Uv(12, 0, 16, 4);
    static final Uv APPLE_SIDE = new Uv(0, 4, 8, 8);
    static final Uv APPLE_TOP = new Uv(8, 4, 12, 8);
    static final Uv APPLE_BOTTOM = new Uv(12, 4, 16, 8);
    static final Uv COLLAR_SIDE = new Uv(0, 8, 4, 12);
    static final Uv STEEL_TOP = new Uv(4, 8, 8, 12);
    static final Uv STEM_SIDE = new Uv(8, 8, 12, 12);
    static final Uv STEM_TOP_UV = new Uv(12, 8, 16, 12);
    static final Uv LEAF = new Uv(0, 12, 8, 16);

    /** 渲染线程上复用的 8 个角坐标（x,y,z 连排），避免每个盒子都分配一次数组。 */
    private static final ThreadLocal<float[]> CORNERS = ThreadLocal.withInitial(() -> new float[24]);

    private SpringHatGeometry() {
    }

    /** 图集里的一块矩形，UV 用原版模型 JSON 的 0..16 像素坐标。 */
    record Uv(float u0, float v0, float u1, float v1) {
    }

    /**
     * 发射一个「有朝向的盒子」。
     *
     * @param center 盒子中心的帽子局部坐标（Y 轴朝上）
     * @param ax     盒子局部 x 轴（单位向量，帽子局部坐标系）
     * @param ay     盒子局部 y 轴
     * @param az     盒子局部 z 轴
     * @param hx     x 方向半长；{@code hy} / {@code hz} 同理
     * @param top    顶面（+ay）色板；{@code bottom} 底面（-ay）；{@code side} 四个侧面
     */
    static void emitBox(VertexConsumer vc, PoseStack.Pose pose, Vector3f center,
            Vector3f ax, Vector3f ay, Vector3f az, float hx, float hy, float hz,
            Uv top, Uv bottom, Uv side, int light, int overlay) {
        float[] p = CORNERS.get();
        for (int i = 0; i < 8; i++) {
            float sx = (i & 1) == 0 ? -hx : hx;
            float sy = (i & 2) == 0 ? -hy : hy;
            float sz = (i & 4) == 0 ? -hz : hz;
            p[i * 3] = center.x + sx * ax.x + sy * ay.x + sz * az.x;
            // 帽子局部 Y 朝上，头部坐标系 +Y 朝下 → 发射时统一翻转 Y
            p[i * 3 + 1] = -(center.y + sx * ax.y + sy * ay.y + sz * az.y);
            p[i * 3 + 2] = center.z + sx * ax.z + sy * ay.z + sz * az.z;
        }
        // 角索引的位含义：bit0 = ±x、bit1 = ±y、bit2 = ±z。
        // 法线 = 对应基向量的 Y 翻版；渲染层用 entityCutoutNoCull（不剔除背面），
        // 所以即使绕序因 Y 翻转而镜像也不会露出破绽。
        quad(vc, pose, light, overlay, top, p, 2, 3, 7, 6, ay.x, -ay.y, ay.z);
        quad(vc, pose, light, overlay, bottom, p, 0, 1, 5, 4, -ay.x, ay.y, -ay.z);
        quad(vc, pose, light, overlay, side, p, 1, 3, 7, 5, ax.x, -ax.y, ax.z);
        quad(vc, pose, light, overlay, side, p, 0, 2, 6, 4, -ax.x, ax.y, -ax.z);
        quad(vc, pose, light, overlay, side, p, 4, 5, 7, 6, az.x, -az.y, az.z);
        quad(vc, pose, light, overlay, side, p, 0, 1, 3, 2, -az.x, az.y, -az.z);
    }

    /**
     * 写一个四边形。
     *
     * <p>UV 在 {@link Uv} 里是 0..16 的<b>像素</b>坐标（和物品模型 JSON 里的写法一致），
     * 但 {@code RenderType.entityCutoutNoCull(texture)} 是<b>直接绑定贴图</b>、不走图集，
     * 顶点 UV 必须是归一化的 0..1 —— 所以发射前统一乘 {@link #PIXEL}。
     * 早期版本漏了这一步，弹簧的每个面都会把 16×16 色板平铺 4×4 遍。</p>
     */
    private static void quad(VertexConsumer vc, PoseStack.Pose pose, int light, int overlay, Uv uv,
            float[] p, int i0, int i1, int i2, int i3, float nx, float ny, float nz) {
        Matrix4f matrix = pose.pose();
        float u0 = uv.u0() * PIXEL;
        float u1 = uv.u1() * PIXEL;
        float v0 = uv.v0() * PIXEL;
        float v1 = uv.v1() * PIXEL;
        vertex(vc, pose, matrix, p, i0, u0, v0, nx, ny, nz, light, overlay);
        vertex(vc, pose, matrix, p, i1, u1, v0, nx, ny, nz, light, overlay);
        vertex(vc, pose, matrix, p, i2, u1, v1, nx, ny, nz, light, overlay);
        vertex(vc, pose, matrix, p, i3, u0, v1, nx, ny, nz, light, overlay);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Matrix4f matrix, float[] p, int index,
            float u, float v, float nx, float ny, float nz, int light, int overlay) {
        vc.addVertex(matrix, p[index * 3], p[index * 3 + 1], p[index * 3 + 2])
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
