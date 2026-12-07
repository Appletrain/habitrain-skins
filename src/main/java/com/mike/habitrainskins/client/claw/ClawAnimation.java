package com.mike.habitrainskins.client.claw;

import com.mike.habitrainskins.EmeraldClawSkin;
import com.mike.habitrainskins.client.PoseMath;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 每个可见玩家、每只手各一条攻击时间轴；不依赖墙钟，不会和 tick 漂移。 */
public final class ClawAnimation {
    private record Key(UUID player, InteractionHand hand) { }
    private static final Map<Key, ClawTimeline> STATES = new HashMap<>();
    private static final ThreadLocal<LivingEntity> RENDERING = new ThreadLocal<>();
    private static ClientLevel level;

    private ClawAnimation() { }

    public static void register() {
        ClawPlayerAnimation.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != level) { clear(); level = client.level; }
            if (level == null || client.isPaused()) return;
            Set<Key> active = new HashSet<>();
            for (Player player : level.players()) {
                if (!player.isAlive() || player.isSpectator()) continue;
                for (InteractionHand hand : PoseMath.HANDS) {
                    if (!EmeraldClawSkin.matches(player.getItemInHand(hand))) continue;
                    Key key = new Key(player.getUUID(), hand);
                    active.add(key);
                    STATES.computeIfAbsent(key, unused -> new ClawTimeline()).tick(
                            player.isUsingItem() && player.getUsedItemHand() == hand,
                            player.swinging && player.swingingArm == hand, player.swingTime,
                            player == client.player && client.options.keyUse.isDown()
                                    && (!player.isUsingItem() || player.getUsedItemHand() == hand));
                }
            }
            STATES.keySet().retainAll(active);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    /** 正在渲染的实体；用于隐身判断与"没拿到实体"时的兜底姿态。 */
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

    public static ClawTimeline.Pose pose(ItemStack stack, float partial) {
        LivingEntity owner = entity();
        if (owner == null) return ClawTimeline.Pose.IDLE;
        InteractionHand hand = owner.getOffhandItem() == stack
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ClawTimeline.Pose motion = state(owner, hand, partial);
        return motion == null ? ClawTimeline.Pose.IDLE : motion;
    }

    public static ClawTimeline.Pose pose(ItemStack stack, boolean left, float partial) {
        LivingEntity owner = entity();
        if (owner == null) return ClawTimeline.Pose.IDLE;
        InteractionHand hand = resolveHand(owner, stack, left);
        ClawTimeline.Pose motion = state(owner, hand, partial);
        return motion == null ? ClawTimeline.Pose.IDLE : motion;
    }

    private static InteractionHand resolveHand(LivingEntity owner, ItemStack stack, boolean left) {
        if (owner.getMainHandItem() == stack) return InteractionHand.MAIN_HAND;
        if (owner.getOffhandItem() == stack) return InteractionHand.OFF_HAND;
        boolean mainIsLeft = owner.getMainArm() == HumanoidArm.LEFT;
        return left == mainIsLeft ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    /** 这条轴还没建立时返回 null，调用方保持原版姿态。 */
    public static ClawTimeline.Pose state(LivingEntity owner, InteractionHand hand, float partial) {
        ClawTimeline timeline = STATES.get(new Key(owner.getUUID(), hand));
        return timeline == null ? null : timeline.pose(partial);
    }

    /** Camera movement belongs only to the local player's currently equipped claw. */
    public static ClawTimeline.CameraMotion cameraMotion(Player player, float partial) {
        ClawTimeline.CameraMotion strongest = ClawTimeline.CameraMotion.ZERO;
        float strength = 0;
        for (InteractionHand hand : PoseMath.HANDS) {
            if (!EmeraldClawSkin.matches(player.getItemInHand(hand))) continue;
            ClawTimeline timeline = STATES.get(new Key(player.getUUID(), hand));
            if (timeline == null) continue;
            var motion = timeline.cameraMotion(partial);
            float nextStrength = Math.abs(motion.yaw()) + Math.abs(motion.pitch());
            if (nextStrength <= strength) continue;
            boolean right = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT);
            strongest = new ClawTimeline.CameraMotion(right ? motion.yaw() : -motion.yaw(), motion.pitch());
            strength = nextStrength;
        }
        return strongest;
    }

    private static void clear() { STATES.clear(); RENDERING.remove(); level = null; }
}
