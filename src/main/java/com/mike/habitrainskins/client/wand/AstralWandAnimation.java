package com.mike.habitrainskins.client.wand;

import com.mike.habitrainskins.AstralWandSkin;
import com.mike.habitrainskins.client.PoseMath;
import com.mike.habitrainskins.network.AstralWandEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class AstralWandAnimation {
    private record Key(UUID player, InteractionHand hand) { }
    private static final DustParticleOptions KILL_RING_DUST =
            new DustParticleOptions(new Vector3f(0.25f, 0.72f, 1.0f), 0.7f);
    private static final Map<Key, WandTimeline> STATES = new HashMap<>();
    private static final ThreadLocal<LivingEntity> RENDERING = new ThreadLocal<>();
    private static ClientLevel level;
    private AstralWandAnimation() { }

    public static void register() {
        AstralWandPlayerAnimation.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != level) { clear(); level = client.level; }
            if (level == null || client.isPaused()) return;
            Set<Key> active = new HashSet<>();
            for (Player player : level.players()) {
                if (!player.isAlive() || player.isSpectator()) continue;
                for (InteractionHand hand : PoseMath.HANDS) {
                    if (!AstralWandSkin.matches(player.getItemInHand(hand))) continue;
                    Key key = new Key(player.getUUID(), hand);
                    active.add(key);
                    STATES.computeIfAbsent(key, unused -> new WandTimeline()).tick(
                            player.isUsingItem() && player.getUsedItemHand() == hand,
                            player.swinging && player.swingingArm == hand, player.swingTime);
                }
            }
            STATES.keySet().retainAll(active);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientPlayNetworking.registerGlobalReceiver(AstralWandEvents.KillPayload.TYPE, (event, context) ->
                context.client().execute(() -> killed(event)));
    }

    public static LivingEntity push(LivingEntity entity) {
        LivingEntity previous = RENDERING.get();
        if (entity == null) RENDERING.remove();
        else RENDERING.set(entity);
        return previous;
    }

    public static void pop(LivingEntity previous) {
        if (previous == null) RENDERING.remove();
        else RENDERING.set(previous);
    }

    public static void begin(LivingEntity entity) { push(entity); }
    public static void end(LivingEntity entity) { RENDERING.remove(); }
    public static LivingEntity entity() { return RENDERING.get(); }

    public static WandTimeline.Pose pose(ItemStack stack, float partial) {
        LivingEntity entity = entity();
        if (entity == null) return WandTimeline.Pose.IDLE;
        InteractionHand hand = entity.getOffhandItem() == stack ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        return pose(entity, hand, partial);
    }

    public static WandTimeline.Pose pose(ItemStack stack, boolean left, float partial) {
        LivingEntity entity = entity();
        if (entity == null) return WandTimeline.Pose.IDLE;
        return pose(entity, resolveHand(entity, stack, left), partial);
    }

    private static InteractionHand resolveHand(LivingEntity owner, ItemStack stack, boolean left) {
        if (owner.getMainHandItem() == stack) return InteractionHand.MAIN_HAND;
        if (owner.getOffhandItem() == stack) return InteractionHand.OFF_HAND;
        boolean mainIsLeft = owner.getMainArm() == HumanoidArm.LEFT;
        return left == mainIsLeft ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    public static WandTimeline.Pose pose(LivingEntity entity, InteractionHand hand, float partial) {
        WandTimeline state = STATES.get(new Key(entity.getUUID(), hand));
        return state == null ? WandTimeline.Pose.UNEQUIPPED : state.pose(partial);
    }

    /** Impact kick for the local camera; the strongest staff wins, yaw mirrored for a left hand. */
    public static WandTimeline.CameraMotion cameraMotion(Player player, float partial) {
        WandTimeline.CameraMotion strongest = WandTimeline.CameraMotion.ZERO;
        float strength = 0;
        for (InteractionHand hand : PoseMath.HANDS) {
            if (!AstralWandSkin.matches(player.getItemInHand(hand))) continue;
            WandTimeline state = STATES.get(new Key(player.getUUID(), hand));
            if (state == null) continue;
            var motion = state.pose(partial).camera();
            float next = Math.abs(motion.yaw()) + Math.abs(motion.pitch());
            if (next <= strength) continue;
            boolean right = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
            strongest = new WandTimeline.CameraMotion(right ? motion.yaw() : -motion.yaw(), motion.pitch());
            strength = next;
        }
        return strongest;
    }

    public static float time(float partial) {
        LivingEntity entity = entity();
        return entity == null ? partial : entity.tickCount + partial;
    }

    private static void killed(AstralWandEvents.KillPayload event) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        if (level != client.level) { clear(); level = client.level; }
        Player killer = level.getPlayerByUUID(event.killer());
        if (killer != null && AstralWandSkin.matches(killer.getMainHandItem())) {
            STATES.computeIfAbsent(new Key(event.killer(), InteractionHand.MAIN_HAND), unused -> new WandTimeline()).killed();
        }
        // 一次有界的冰蓝星环。
        for (int i = 0; i < 48; i++) {
            double angle = Math.PI * 2 * i / 48;
            double radius = 0.45 + (i % 3) * 0.13;
            level.addParticle(KILL_RING_DUST,
                    event.x() + Math.cos(angle) * radius, event.y(), event.z() + Math.sin(angle) * radius,
                    Math.cos(angle) * 0.06, 0.03 + (i % 4) * 0.012, Math.sin(angle) * 0.06);
        }
        level.playLocalSound(event.x(), event.y(), event.z(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.65f, 1.25f, false);
    }

    private static void clear() { STATES.clear(); RENDERING.remove(); level = null; }
}
