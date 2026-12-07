package com.mike.habitrainskins.effect;

import com.mike.habitrainskins.EmeraldClawSkin;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-authoritative green impact flash at the struck surface.
 * AFTER_DAMAGE covers surviving direct player melee; AFTER_DEATH covers lethal
 * vanilla melee; the SRE recordPlayerKill hook covers confirmed knife_stab kills.
 * Indirect attacks, blocked damage and unrelated kill reasons never trigger it.
 * The same victim is deduplicated within a tick across all three paths.
 */
public final class EmeraldClawHit {
    /** 贴身核心：小范围、慢速的深翠粉尘，把"伤口"点亮。 */
    private static final DustParticleOptions CORE = new DustParticleOptions(
            new Vector3f(.05f, .72f, .36f), 1.15f);
    /** 外层薄荷雾：范围更大、速度更快，构成向外扩散的绿光。 */
    private static final DustParticleOptions MIST = new DustParticleOptions(
            new Vector3f(.52f, 1f, .74f), .85f);

    /** 上游/本模组各版本出现过的"刀杀"死亡原因。 */
    private static final String[] KNIFE_NAMESPACES =
            {"starrailexpress", "trainmurdermystery", "wathe", "noellesroles"};

    /** 同一 tick 内同一受击者只迸发一次。 */
    private static final Map<UUID, Long> RECENT = new HashMap<>();

    private EmeraldClawHit() { }

    /** 服务端入口点注册（{@code HabitrainSkinsMod#onInitialize}）。 */
    public static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register(EmeraldClawHit::afterDamage);
        ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> meleeDamage(victim, source, true));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> RECENT.clear());
    }

    private static void afterDamage(LivingEntity victim, DamageSource source,
            float baseDamageTaken, float damageTaken, boolean blocked) {
        if (blocked || damageTaken <= 0f || victim.level().isClientSide()) return;
        meleeDamage(victim, source, false);
    }

    private static void meleeDamage(LivingEntity victim, DamageSource source, boolean lethal) {
        if (!(victim.level() instanceof ServerLevel level)) return;
        if (!(source.getEntity() instanceof Player attacker) || attacker == victim) return;
        // Holding this knife when an earlier arrow/explosion hits is not a knife hit.
        if (source.getDirectEntity() != attacker || !source.is(DamageTypes.PLAYER_ATTACK)) return;
        if (!EmeraldClawSkin.matches(attacker.getMainHandItem())) return;
        burst(level, attacker, victim, lethal);
    }

    public static boolean isKnifeReason(ResourceLocation reason) {
        if (reason == null || !"knife_stab".equals(reason.getPath())) return false;
        for (String namespace : KNIFE_NAMESPACES) {
            if (namespace.equals(reason.getNamespace())) return true;
        }
        return false;
    }

    /** 上游确认击杀的注入点（致命刀伤）。 */
    public static void confirmed(Player attacker, Player victim, ResourceLocation reason, boolean actuallyDead) {
        if (!actuallyDead || victim == null || attacker == victim
                || !(attacker instanceof ServerPlayer player) || !isKnifeReason(reason)
                || !EmeraldClawSkin.matches(player.getMainHandItem())
                || player.level() != victim.level()) return;
        burst(player.serverLevel(), player, victim, true);
    }

    /**
     * 在受击者身上迸发。
     *
     * <p>四层叠加，全部围绕受击者的胸口高度：贴身亮芯 → 向外扩散的薄荷雾 →
     * 沿刃口方向甩出的碎晶 → 一圈把爆发"框住"的环状粉尘。致命一击的层数和数量都更大。</p>
     */
    public static void burst(ServerLevel level, @Nullable Player attacker, Entity victim, boolean lethal) {
        long now = level.getGameTime();
        Long previous = RECENT.get(victim.getUUID());
        if (previous != null && previous == now) return;
        RECENT.values().removeIf(tick -> tick != now);
        RECENT.put(victim.getUUID(), now);

        double dx = attacker == null ? 1 : victim.getX() - attacker.getX();
        double dz = attacker == null ? 0 : victim.getZ() - attacker.getZ();
        double distance = Math.hypot(dx, dz);
        if (distance < .001) { dx = 1; dz = 0; distance = 1; }
        dx /= distance;
        dz /= distance;
        // Emerge on the struck surface, so the first flash is not hidden inside the torso.
        double x = victim.getX() - dx * victim.getBbWidth() * .53;
        double y = victim.getY() + victim.getBbHeight() * .58;
        double z = victim.getZ() - dz * victim.getBbWidth() * .53;
        List<ServerPlayer> viewers = collectNearbyViewers(level, x, y, z);
        if (viewers.isEmpty()) return;
        float scale = lethal ? 1.25f : 1f;

        // ① 贴身亮芯：一发大尺寸粉尘 + 一小团慢速碎晶，把命中点"点亮"。
        sendToViewers(level, viewers, CORE, x, y, z, (int) (6 * scale), .06, .08, .06, .02);

        // ② 向外扩散的薄荷雾：范围更大、速度更快。
        sendToViewers(level, viewers, MIST, x, y, z, (int) (10 * scale), .12, .16, .12, .10);

        // ③ 沿刃口方向甩出的碎晶：贴着身体横向铺开后再向外飞。
        int spokes = lethal ? 24 : 18;
        for (int i = 0; i < spokes; i++) {
            double angle = i * Math.PI * 2 / spokes;
            double spread = .08;
            double px = x - dz * Math.cos(angle) * spread + dx * Math.sin(angle) * .10;
            double pz = z + dx * Math.cos(angle) * spread + dz * Math.sin(angle) * .10;
            double py = y + .16 * Math.sin(angle) + .05 * Math.cos(angle * 1.5);
            double speed = .16 + .035 * (i % 5);
            // count=0 uses the offsets as the exact velocity, rather than a Gaussian cloud.
            sendToViewers(level, viewers, EmeraldClawParticles.EMERALD_SHARD, px, py, pz,
                    0, -dz * Math.cos(angle) * speed - dx * .08,
                    Math.sin(angle) * speed * .72 + .055,
                    dx * Math.cos(angle) * speed - dz * .08, 1);
        }

        // ④ 一圈把爆发框住的环：让"迸发"有一瞬间的边界。
        int ring = lethal ? 12 : 8;
        double radius = .34 * scale;
        for (int i = 0; i < ring; i++) {
            double angle = i * Math.PI * 2 / ring;
            sendToViewers(level, viewers, i % 2 == 0 ? MIST : CORE,
                    x - dz * Math.cos(angle) * radius, y + Math.sin(angle) * radius * .70,
                    z + dx * Math.cos(angle) * radius, 1, .01, .01, .01, .02);
        }
    }

    private static List<ServerPlayer> collectNearbyViewers(ServerLevel level, double x, double y, double z) {
        List<ServerPlayer> all = level.players();
        if (all.isEmpty()) return List.of();
        List<ServerPlayer> nearby = new ArrayList<>(Math.min(all.size(), 16));
        for (int i = 0, size = all.size(); i < size; i++) {
            ServerPlayer player = all.get(i);
            if (player.distanceToSqr(x, y, z) <= 32.0 * 32.0) {
                nearby.add(player);
            }
        }
        return nearby;
    }

    private static <T extends ParticleOptions> void sendToViewers(ServerLevel level, List<ServerPlayer> viewers,
            T particle, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        for (int i = 0, size = viewers.size(); i < size; i++) {
            level.sendParticles(viewers.get(i), particle, false, x, y, z, count, dx, dy, dz, speed);
        }
    }
}
