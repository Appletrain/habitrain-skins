package com.mike.habitrainskins.client.usp;

import com.habitrain.lottery.api.skin.client.SkinPreviewContext;
import com.mike.habitrainskins.client.pistol.ImportedPistol;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Client-only visual state. Never writes ammo, item data, cooldowns or attack input. */
public final class UspAnimation {
    public record RenderScope(LivingEntity owner, ItemStack stack) { }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static State previewState;
    private static SkinPreviewContext.Preview previewContext;
    private static ClientLevel level;
    private static KeyMapping inspect, reload;
    private static final ThreadLocal<RenderScope> RENDER_SCOPE = new ThreadLocal<>();

    private UspAnimation() { }

    public static void register() {
        inspect = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.habitrain_skins.pistol_inspect",
                GLFW.GLFW_KEY_I, "key.categories.habitrain_skins"));
        reload = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.habitrain_skins.pistol_reload",
                GLFW.GLFW_KEY_R, "key.categories.habitrain_skins"));
        UspPlayerAnimation.register();
        ClientTickEvents.END_CLIENT_TICK.register(UspAnimation::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    public static RenderScope push(LivingEntity entity, ItemStack stack) {
        RenderScope previous = RENDER_SCOPE.get();
        if (entity == null && (stack == null || stack.isEmpty())) {
            RENDER_SCOPE.remove();
        } else {
            RENDER_SCOPE.set(new RenderScope(entity, stack == null ? ItemStack.EMPTY : stack));
        }
        return previous;
    }

    public static void pop(RenderScope previous) {
        if (previous == null) RENDER_SCOPE.remove();
        else RENDER_SCOPE.set(previous);
    }

    public static void begin(LivingEntity entity) {
        push(entity, entity == null ? ItemStack.EMPTY : entity.getMainHandItem());
    }

    public static void end() { RENDER_SCOPE.remove(); }

    public static LivingEntity owner() {
        RenderScope scope = RENDER_SCOPE.get();
        return scope == null ? null : scope.owner();
    }

    public static ItemStack renderedStack() {
        RenderScope scope = RENDER_SCOPE.get();
        return scope == null ? ItemStack.EMPTY : scope.stack();
    }

    private static boolean active(AbstractClientPlayer player) {
        return player.isAlive() && !player.isSpectator() && ImportedPistol.of(player.getMainHandItem()) != null;
    }

    public static void onShotPacket(int shooterId) {
        var client = Minecraft.getInstance();
        if (client.level != null && client.level.getEntity(shooterId) instanceof AbstractClientPlayer player)
            shot(player);
    }

    private static void shot(AbstractClientPlayer player) {
        if (!active(player)) return;
        State state = state(player);
        long now = Util.getMillis();
        if (now - state.shotAt < 30) return;
        state.shotAt = now;
        state.action = "shoot";
        state.startedAt = now;
    }

    /** Legacy sound fallback observes the original sound without replacing or cancelling it. */
    public static void observeSound(SoundInstance sound) {
        if (FabricLoader.getInstance().isModLoaded("starrailexpress")) return;
        if (!UspGunshotSound.isUpstreamShot(sound)) return;
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        AbstractClientPlayer closest = null;
        double distance = 4;
        for (var player : client.level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            double d = player.getEyePosition().distanceToSqr(sound.getX(), sound.getY(), sound.getZ());
            if (d < distance) { closest = player; distance = d; }
        }
        if (closest != null) shot(closest);
    }

    private static State state(AbstractClientPlayer player) {
        var preview = SkinPreviewContext.currentFor(player);
        if (preview != null) {
            if (previewState == null || previewContext.session() != preview.session()
                    || previewContext.revision() != preview.revision() || previewContext.player() != player
                    || !previewState.matches(player)) {
                previewState = new State(player);
                previewState.startedAt = preview.startedAt();
                previewContext = preview;
            }
            return previewState;
        }
        State state = STATES.get(player.getUUID());
        if (state == null || !state.matches(player)) {
            state = new State(player);
            STATES.put(player.getUUID(), state);
        }
        return state;
    }

    public static Frame frame(LivingEntity owner) {
        if (!(owner instanceof AbstractClientPlayer player) || !active(player)) return Frame.IDLE;
        State state = state(player);
        UspRig rig = UspPistolModels.rig(state.pistol);
        if (rig == null) return Frame.IDLE;
        float seconds = (Util.getMillis() - state.startedAt) / 1000f;
        String action = state.action;
        // Upstream's pistol fires and enters its own cooldown; this is only the visual
        // magazine exchange. A new authoritative shot always interrupts immediately.
        if (action.equals("shoot") && seconds > rig.duration("shoot")) {
            seconds -= rig.duration("shoot");
            action = "reload_empty";
        }
        if (seconds > rig.duration(action)) { action = "static_idle"; seconds = 0; }
        String movement = "";
        float movementSeconds = (Util.getMillis() - state.movementAt) / 1000f;
        if (action.equals("static_idle")) {
            movement = state.movement;
            if (!movement.isEmpty()) {
                float moveLen = rig.duration(movement);
                if (moveLen <= 0f) movementSeconds = 0f;
                else if (movement.equals("run") || movement.startsWith("walk_")) movementSeconds %= moveLen;
                else movementSeconds = Math.min(movementSeconds, moveLen);
            }
        }
        if (movement.isEmpty()) movementSeconds=0;
        float shotSeconds=state.shotAt < 0 ? -1 : (Util.getMillis()-state.shotAt)/1000f;
        if (shotSeconds>1) shotSeconds=-1;
        return new Frame(action, Math.max(0, seconds), movement, movementSeconds,
                shotSeconds);
    }

    public static void gesture(String clip) {
        var client = Minecraft.getInstance();
        if (client.screen != null || client.player == null || !active(client.player)) return;
        State state = state(client.player);
        Frame frame = frame(client.player);
        if (frame.action.equals("shoot") || frame.action.startsWith("reload")) return;
        state.action = clip;
        state.startedAt = Util.getMillis();
    }

    private static void tick(Minecraft client) {
        if (client.level != level) { clear(); level = client.level; }
        while (inspect.consumeClick()) gesture("inspect");
        while (reload.consumeClick()) gesture("reload_tactical");
        if (level == null || client.isPaused()) return;
        STATES.entrySet().removeIf(entry -> level.getPlayerByUUID(entry.getKey())
                instanceof AbstractClientPlayer p ? !active(p) : true);
        for (var player : level.players()) {
            if (!active(player)) continue;
            State state = state(player);
            double dx = player.getX()-player.xo, dz = player.getZ()-player.zo;
            boolean moving = dx*dx+dz*dz > .0001;
            float yaw = player.getYRot()*net.minecraft.util.Mth.DEG_TO_RAD;
            double forward = -dx*Math.sin(yaw)+dz*Math.cos(yaw);
            double sideways = dx*Math.cos(yaw)+dz*Math.sin(yaw);
            String walking = !moving ? "" : Math.abs(sideways)>Math.abs(forward) ? "walk_sideway"
                    : forward<0 ? "walk_backward" : "walk_forward";
            boolean running = player.isSprinting() && moving;
            String movement;
            UspRig rig = UspPistolModels.rig(state.pistol);
            long now = Util.getMillis();
            if (running && !state.running) movement = "run_start";
            else if (!running && state.running) movement = "run_end";
            else if (running) movement = state.movement.equals("run_start") && rig!=null
                    && now-state.movementAt < rig.duration("run_start")*1000 ? "run_start" : "run";
            else if (state.movement.equals("run_end") && rig!=null
                    && now-state.movementAt < rig.duration("run_end")*1000) movement="run_end";
            else movement = walking;
            state.running = running;
            if (!movement.equals(state.movement)) { state.movement = movement; state.movementAt = now; }
        }
    }

    private static void clear() {
        STATES.clear(); previewState = null; previewContext = null; RENDER_SCOPE.remove(); level = null;
    }

    public record Frame(String action, float seconds, String movement, float movementSeconds, float shotSeconds) {
        public static final Frame IDLE = new Frame("static_idle", 0, "", 0, -1);
    }

    private static final class State {
        final Item item;
        final ImportedPistol pistol;
        final int slot;
        final boolean right;
        boolean running;
        String action = "draw", movement = "";
        long startedAt = Util.getMillis(), movementAt = startedAt, shotAt = -1000;
        State(AbstractClientPlayer player) {
            item = player.getMainHandItem().getItem();
            pistol = ImportedPistol.of(player.getMainHandItem());
            slot = player.getInventory().selected;
            right = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        }
        boolean matches(AbstractClientPlayer player) {
            return pistol == ImportedPistol.of(player.getMainHandItem())
                    && item == player.getMainHandItem().getItem() && slot == player.getInventory().selected
                    && right == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
        }
    }
}
