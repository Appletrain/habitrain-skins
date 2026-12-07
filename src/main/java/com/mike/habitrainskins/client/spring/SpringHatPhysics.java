package com.mike.habitrainskins.client.spring;

import com.mike.habitrainskins.SpringHatSkin;
import com.mike.habitrainskins.client.hat.HatAppearanceResolver;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * 弹簧帽的物理：一个「质点挂在弹簧上」的阻尼谐振子，按实体逐个模拟。
 *
 * <h2>模型</h2>
 * <p>把顶端绿苹果当成质量 1 的质点 {@code q}，锚点是头顶（{@code anchor}），
 * 静止位置 {@code rest = anchor + (0, REST_LENGTH, 0)}：</p>
 * <pre>
 *   a = -k·(q - rest) - c·q' + g
 *   k = ω²（ω = 18 rad/s ≈ 2.9 Hz），c = 2ζω（ζ = 0.26），g = 8 格/s²
 * </pre>
 * <p>关键在 {@code rest} <b>会跟着玩家动</b>：锚点一移动，静止位置就跟着移动，
 * 于是质点在惯性与阻尼下自然被"甩"在后面 —— 走路拖尾、急停回弹、起跳下沉、
 * 落地压缩全都是这个方程的直接结果，不需要任何手写的动画曲线。</p>
 *
 * <p>稳态拖尾量 {@code |d| = c·v/k}：潜行 0.038 格、走路 0.124 格、疾跑 0.162 格；
 * 落地冲击会被 {@link #MAX_OFFSET}（0.24 格 ≈ 3.8 单位）硬限位夹住，
 * 既不会把线圈拉穿，也正好表现出"弹簧被压到底"的手感。</p>
 *
 * <h2>为什么在客户端 tick 里算，而不是渲染时算</h2>
 * <ul>
 *   <li>渲染时拿到的 {@code PoseStack} 是<b>相机相对</b>的（衣柜预览里甚至是屏幕空间），
 *       在里面做世界系积分会被相机移动注入假加速度；</li>
 *   <li>衣柜的 3D 预览会临时改写本地玩家的朝向与头部旋转，
 *       渲染时取样会污染物理状态；</li>
 *   <li>tick 里 {@code entity.getX()/getEyeY()/getZ()} 是唯一的权威世界坐标，
 *       与相机、界面、渲染距离都无关，状态也因此只更新一次（不会一帧多写）。</li>
 * </ul>
 * <p>渲染端只做两件事：按 {@code partialTick} 在上一 tick / 本 tick 的位移之间插值，
 * 再用头部姿态矩阵把它转进帽子局部坐标系。</p>
 *
 * <p><b>参数来源</b>：{@code tools/preview_spring_hat.py} 里有一份数值相同的副本
 * （离线预览用它把物理状态画出来），改动时必须两处一起改。</p>
 */
@Environment(EnvType.CLIENT)
public final class SpringHatPhysics {

    /** 自然角频率（rad/s）→ 约 2.9 Hz。 */
    private static final float OMEGA = 18.0F;
    /** 阻尼比；0.26 大约 0.8 秒收敛，既"弹"又不至于晃个不停。 */
    private static final float ZETA = 0.26F;
    private static final float STIFFNESS = OMEGA * OMEGA;
    private static final float DAMPING = 2.0F * ZETA * OMEGA;
    /** 重力（格/s²）；弹簧很硬，所以只带来约 0.03 格的轻微下垂。 */
    private static final float GRAVITY = 8.0F;
    /** 位移硬上限（格）：约 3.8 个模型单位。 */
    private static final float MAX_OFFSET = 0.24F;
    /** 越过上限后的附加刚度，把"超出的部分"顶回去，避免极快移动时弹簧被拉成直线。 */
    private static final float LIMIT_STIFFNESS = 2400.0F;
    /** 静止时苹果连接点到锚点的距离（格）= 线圈静止长度。 */
    private static final float REST_LENGTH = SpringHatGeometry.COIL_LENGTH / 16.0F;
    /** 子步长上限（秒）：ω=18 时显式欧拉需要 h ≪ 2/ω≈0.11s，这里保守到 4ms。 */
    private static final float MAX_STEP_SECONDS = 0.004F;
    private static final int MAX_SUBSTEPS = 8;
    /** 单次 tick 的最大时长，防止卡顿/暂停后一帧跳太远。 */
    private static final float MAX_DT_SECONDS = 0.1F;
    /**
     * 锚点一步跳这么远就当成传送 / 重生 / 换维度，直接归位。
     *
     * <p>取 4 格是为了不和"高速载具"混淆：哈比列车的列车在客户端一 tick 可能移动 1~2 格，
     * 那是持续速度而不是瞬移，弹簧应该被甩到限位而不是被重置（重置阈值太小会导致
     * 坐车时弹簧彻底不动）。真正的 `/tp`、重生、换维度都远超 4 格。</p>
     */
    private static final float TELEPORT_DISTANCE = 4.0F;
    /** 连续这么多 tick 没被更新过的状态就丢弃（实体离开视野、被卸载等）。 */
    private static final int STALE_TICKS = 40;

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long tickCounter;
    private static boolean registered;

    private SpringHatPhysics() {
    }

    /** 在客户端入口点调用一次。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientTickEvents.END_CLIENT_TICK.register(SpringHatPhysics::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> STATES.clear());
    }

    /**
     * 每个客户端 tick 更新一次「戴着弹簧帽的实体」的状态。
     *
     * <p>遍历的是客户端的渲染实体列表（不是全部实体），并且对每个实体只做一次
     * “真实头顶堆叠带不带本皮肤 / 玩家是否在衣柜装备本皮肤”的判定 —— 两者都为假
     * 就直接去掉状态，因此卸下皮肤后再装备会从静止重新开始，不会残留上一次的甩尾。</p>
     */
    private static void tick(Minecraft client) {
        tickCounter++;
        ClientLevel level = client.level;
        if (level == null) {
            STATES.clear();
            return;
        }
        long now = Util.getMillis();
        if (client.isPaused()) {
            for (State state : STATES.values()) {
                state.lastMillis = now;
                state.lastTick = tickCounter;
            }
            return;
        }
        for (Entity entity : level.entitiesForRendering()) {
            update(entity, now);
        }
        // 保险：本地玩家恰恰是最需要物理的那一个，而不同版本的 entitiesForRendering()
        // 是否包含它并不由我们决定。用 lastTick 去重，绝不会一个 tick 算两次。
        if (client.player != null) {
            State state = STATES.get(client.player.getId());
            if (state == null || state.lastTick != tickCounter) {
                update(client.player, now);
            }
        }
        STATES.values().removeIf(state -> tickCounter - state.lastTick > STALE_TICKS);
    }

    /** 更新一个实体的状态；头顶不是弹簧帽就直接清掉它的状态。 */
    private static void update(Entity entity, long now) {
        if (!(entity instanceof LivingEntity living)) {
            return;
        }
        int id = living.getId();
        var head = living.getItemBySlot(EquipmentSlot.HEAD);
        boolean physicalHat = SpringHatSkin.matches(HatAppearanceResolver.physicalStack(living, head));
        boolean virtualHat = living instanceof AbstractClientPlayer player
                && !HatAppearanceResolver.usesPhysicalHeadModel(head)
                && SpringHatSkin.ENTRY.equals(HatAppearanceResolver.virtualEntry(player));
        if (!physicalHat && !virtualHat) {
            STATES.remove(id);
            return;
        }
        STATES.computeIfAbsent(id, key -> new State()).step(living, now);
    }

    /**
     * 取某实体「苹果相对静止位置的世界位移（格）」，并按 {@code partialTick} 插值。
     *
     * @return {@code false} 表示这个实体还没有状态（例如只被渲染、还没被 tick 过，
     *         或者刚加入视野），此时 {@code dest} 写成零位移，调用方按"静止"渲染即可
     */
    public static boolean worldOffset(int entityId, float partialTick, Vector3f dest) {
        State state = STATES.get(entityId);
        if (state == null) {
            dest.set(0.0F, 0.0F, 0.0F);
            return false;
        }
        dest.set(state.prevOffset).lerp(state.offset, Mth.clamp(partialTick, 0.0F, 1.0F));
        return true;
    }

    /** 单个实体的弹簧状态（世界坐标系，单位：格）。 */
    private static final class State {
        /** 苹果连接点当前世界坐标。 */
        private final Vector3f pos = new Vector3f();
        /** 苹果连接点世界速度（格/s）。 */
        private final Vector3f vel = new Vector3f();
        /** 本 tick / 上一 tick 的位移（相对静止位置），渲染时插值用。 */
        private final Vector3f offset = new Vector3f();
        private final Vector3f prevOffset = new Vector3f();

        private float anchorX;
        private float anchorY;
        private float anchorZ;
        private long lastMillis;
        private long lastTick;
        private boolean primed;

        private void step(LivingEntity entity, long now) {
            float dt = lastMillis == 0L ? 1.0F / 20.0F : (now - lastMillis) / 1000.0F;
            lastMillis = now;
            lastTick = tickCounter;

            // 锚点用「眼睛高度」就够：物理只关心锚点的"运动"，
            // 恒定的高度误差会同时平移静止位置与质点，对位移没有影响。
            float x = (float) entity.getX();
            float y = (float) entity.getEyeY();
            float z = (float) entity.getZ();
            boolean teleported = primed
                    && (Math.abs(x - anchorX) > TELEPORT_DISTANCE
                    || Math.abs(y - anchorY) > TELEPORT_DISTANCE
                    || Math.abs(z - anchorZ) > TELEPORT_DISTANCE);
            anchorX = x;
            anchorY = y;
            anchorZ = z;

            if (!primed || teleported) {
                reset();
                primed = true;
                return;
            }
            if (dt <= 0.0F) {
                return;
            }
            // 子步进让离散积分与帧率/卡顿无关：ω=18 时 4ms 的步长非常保守
            int steps = Mth.clamp(Mth.ceil(Math.min(dt, MAX_DT_SECONDS) / MAX_STEP_SECONDS), 1, MAX_SUBSTEPS);
            float h = Math.min(dt, MAX_DT_SECONDS) / steps;
            for (int i = 0; i < steps; i++) {
                integrate(h);
            }
            prevOffset.set(offset);
            offset.set(pos.x - anchorX, pos.y - (anchorY + REST_LENGTH), pos.z - anchorZ);
        }

        private void reset() {
            pos.set(anchorX, anchorY + REST_LENGTH, anchorZ);
            vel.set(0.0F, 0.0F, 0.0F);
            offset.set(0.0F, 0.0F, 0.0F);
            prevOffset.set(0.0F, 0.0F, 0.0F);
        }

        /** 半隐式欧拉积分一步。 */
        private void integrate(float h) {
            float restX = anchorX;
            float restY = anchorY + REST_LENGTH;
            float restZ = anchorZ;

            float dx = pos.x - restX;
            float dy = pos.y - restY;
            float dz = pos.z - restZ;
            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

            float ax = -STIFFNESS * dx - DAMPING * vel.x;
            float ay = -STIFFNESS * dy - DAMPING * vel.y - GRAVITY;
            float az = -STIFFNESS * dz - DAMPING * vel.z;
            if (dist > MAX_OFFSET) {
                float over = (dist - MAX_OFFSET) / dist;
                ax -= LIMIT_STIFFNESS * dx * over;
                ay -= LIMIT_STIFFNESS * dy * over;
                az -= LIMIT_STIFFNESS * dz * over;
            }

            vel.x += ax * h;
            vel.y += ay * h;
            vel.z += az * h;
            pos.x += vel.x * h;
            pos.y += vel.y * h;
            pos.z += vel.z * h;

            // 位置夹在球内，并吸收"继续往外"的速度分量 —— 相当于弹簧被压到底后的硬止挡
            dx = pos.x - restX;
            dy = pos.y - restY;
            dz = pos.z - restZ;
            dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > MAX_OFFSET) {
                float scale = MAX_OFFSET / dist;
                dx *= scale;
                dy *= scale;
                dz *= scale;
                pos.set(restX + dx, restY + dy, restZ + dz);
                float nx = dx / MAX_OFFSET;
                float ny = dy / MAX_OFFSET;
                float nz = dz / MAX_OFFSET;
                float outward = vel.x * nx + vel.y * ny + vel.z * nz;
                if (outward > 0.0F) {
                    vel.x -= outward * nx;
                    vel.y -= outward * ny;
                    vel.z -= outward * nz;
                }
            }
        }
    }
}
