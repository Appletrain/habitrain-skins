package com.mike.habitrainskins.client.knife;

import com.mike.habitrainskins.McsKnifeSkins;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Observes item use/release and existing swings; never changes input, cooldown or damage. */
public final class McsKnifeAnimation {
    private static final boolean SRE_LOADED = FabricLoader.getInstance().isModLoaded("starrailexpress");
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static ClientLevel level;

    private McsKnifeAnimation() { }

    public static void register() {
        McsKnifePlayerAnimation.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != level) { STATES.clear(); level = client.level; }
            if (level == null || client.isPaused()) return;
            STATES.entrySet().removeIf(entry -> !(level.getPlayerByUUID(entry.getKey()) instanceof AbstractClientPlayer p)
                    || !active(p));
            for (var player : level.players()) {
                if (!active(player)) continue;
                State state = state(player);
                if (state != null) {
                    boolean using = player.isUsingItem()
                            && player.getUsedItemHand() == InteractionHand.MAIN_HAND;
                    state.timeline.tick(using, using ? player.getTicksUsingItem() : 0,
                            using ? chargeDuration(player) : McsKnifeTimeline.CHARGE_TICKS,
                            player.swinging && player.swingingArm == InteractionHand.MAIN_HAND, player.swingTime);
                }
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { STATES.clear(); level = null; });
    }

    private static boolean active(AbstractClientPlayer player) {
        return player.isAlive() && !player.isSpectator() && McsKnifeSkins.id(player.getMainHandItem()) != null;
    }

    private static int chargeDuration(AbstractClientPlayer player) {
        if (!SRE_LOADED) return McsKnifeTimeline.CHARGE_TICKS;
        try {
            return UpstreamCharge.duration(player);
        } catch (RuntimeException | LinkageError ignored) {
            return McsKnifeTimeline.CHARGE_TICKS;
        }
    }

    /** Isolated so the optional upstream API is only resolved when SRE is installed. */
    private static final class UpstreamCharge {
        static int duration(AbstractClientPlayer player) {
            var chargeable = io.wifi.starrailexpress.api.ChargeableItemRegistry
                    .getChargeable(player.getMainHandItem().getItem());
            return chargeable == null ? McsKnifeTimeline.CHARGE_TICKS
                    : Math.max(1, chargeable.getMaxChargeTime(player.getMainHandItem(), player));
        }
    }

    public static McsKnifeTimeline.Frame frame(AbstractClientPlayer player, float partial) {
        if (!active(player)) return McsKnifeTimeline.Frame.IDLE;
        State state = state(player);
        return state == null ? McsKnifeTimeline.Frame.IDLE : state.timeline.frame(partial);
    }

    private static State state(AbstractClientPlayer player) {
        String id = McsKnifeSkins.id(player.getMainHandItem());
        McsKnifeRig rig = McsKnifeModels.rig(id);
        if (rig == null) return null;
        State state = STATES.get(player.getUUID());
        if (state == null || !state.matches(player, id)) {
            state = new State(player, id, rig);
            STATES.put(player.getUUID(), state);
        }
        return state;
    }

    private static final class State {
        final String skin;
        final Item item;
        final int slot;
        final HumanoidArm arm;
        final McsKnifeRig rig;
        final McsKnifeTimeline timeline;

        State(AbstractClientPlayer player, String skin, McsKnifeRig rig) {
            this.skin = skin; this.rig = rig;
            item = player.getMainHandItem().getItem(); slot = player.getInventory().selected; arm = player.getMainArm();
            timeline = new McsKnifeTimeline(rig.source().duration("draw"), rig.source().duration("melee_push"),
                    rig.source().duration("inspect"));
        }

        boolean matches(AbstractClientPlayer player, String id) {
            return skin.equals(id) && item == player.getMainHandItem().getItem()
                    && slot == player.getInventory().selected && arm == player.getMainArm() && rig == McsKnifeModels.rig(id);
        }
    }
}
