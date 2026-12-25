package com.mike.habitrainskins.network;

import com.habitrain.lottery.api.player.HabiSkinPlayerApi;
import com.mike.habitrainskins.ChickGrowthSkin;
import com.mike.habitrainskins.HabitrainSkinsMod;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Synchronizes server-authoritative equipped hat cosmetics across online clients
 * with zero per-tick set allocations and deferred post-account-load join snapshots.
 */
public final class HatVisibility {

    private static final String HAT_TYPE = "hat";
    private static final int POLL_INTERVAL_TICKS = 5;
    private static final boolean SRE_LOADED = FabricLoader.getInstance().isModLoaded("starrailexpress");

    private static final Map<UUID, String> LAST_ENTRY = new HashMap<>();
    private static final Map<UUID, Integer> LAST_STAGE = new HashMap<>();
    private static final Map<String, String> ENTRY_STRINGS = new ConcurrentHashMap<>();
    private static boolean registered;

    private HatVisibility() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        PayloadTypeRegistry.playS2C().register(SyncPayload.TYPE, SyncPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(StagePayload.TYPE, StagePayload.CODEC);

        ServerTickEvents.END_SERVER_TICK.register(HatVisibility::syncChangedPlayers);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
            ServerPlayer receiver = handler.player;
            if (receiver == null || receiver.hasDisconnected() || receiver instanceof FakePlayer
                    || server.getPlayerList().getPlayer(receiver.getUUID()) != receiver) {
                return;
            }
            for (ServerPlayer subject : server.getPlayerList().getPlayers()) {
                if (!(subject instanceof FakePlayer)) {
                    send(receiver, subject.getUUID(), entryOf(subject));
                    sendStage(receiver, subject.getUUID(), stageOf(subject));
                }
            }
            String joinedEntry = entryOf(receiver);
            int joinedStage = stageOf(receiver);
            LAST_ENTRY.put(receiver.getUUID(), joinedEntry);
            LAST_STAGE.put(receiver.getUUID(), joinedStage);
            broadcast(server, receiver.getUUID(), joinedEntry);
            broadcastStage(server, receiver.getUUID(), joinedStage);
        }));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer left = handler.player;
            if (left == null || left instanceof FakePlayer || server == null || server.getPlayerList() == null) {
                return;
            }
            UUID playerId = left.getUUID();
            LAST_ENTRY.remove(playerId);
            LAST_STAGE.remove(playerId);
            broadcast(server, playerId, "");
            broadcastStage(server, playerId, -1);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            LAST_ENTRY.clear();
            LAST_STAGE.clear();
        });
    }

    private static void syncChangedPlayers(MinecraftServer server) {
        if (server.getTickCount() % POLL_INTERVAL_TICKS != 0) {
            return;
        }
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        int activeRealPlayers = 0;
        for (int i = 0, size = players.size(); i < size; i++) {
            ServerPlayer player = players.get(i);
            if (player instanceof FakePlayer || player.hasDisconnected()) {
                continue;
            }
            activeRealPlayers++;
            UUID playerId = player.getUUID();
            String entry = entryOf(player);
            String previous = LAST_ENTRY.put(playerId, entry);
            if (!entry.equals(previous)) {
                broadcast(server, playerId, entry);
            }
            int stage = stageOf(player);
            Integer previousStage = LAST_STAGE.put(playerId, stage);
            if (previousStage == null || previousStage.intValue() != stage) {
                broadcastStage(server, playerId, stage);
            }
        }
        if (LAST_ENTRY.size() > activeRealPlayers) {
            LAST_ENTRY.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        }
        if (LAST_STAGE.size() > activeRealPlayers) {
            LAST_STAGE.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
        }
    }

    private static String entryOf(ServerPlayer player) {
        String skin = HabiSkinPlayerApi.equipped(player.getUUID(), HAT_TYPE);
        if (skin == null || HabiSkinPlayerApi.DEFAULT_SKIN.equals(skin)) {
            return "";
        }
        return ENTRY_STRINGS.computeIfAbsent(skin, id -> HAT_TYPE + "/" + id);
    }

    private static int stageOf(ServerPlayer player) {
        if (!SRE_LOADED) {
            return 0;
        }
        try {
            return ChickGrowthSkin.stageForGames(UpstreamStatsBridge.totalGamesPlayed(player.getUUID()));
        } catch (RuntimeException | LinkageError ignored) {
            return 0;
        }
    }

    private static void broadcast(MinecraftServer server, UUID playerId, String entry) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        for (int i = 0, size = players.size(); i < size; i++) {
            ServerPlayer receiver = players.get(i);
            if (!(receiver instanceof FakePlayer)) {
                send(receiver, playerId, entry);
            }
        }
    }

    private static void broadcastStage(MinecraftServer server, UUID playerId, int stage) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        for (int i = 0, size = players.size(); i < size; i++) {
            ServerPlayer receiver = players.get(i);
            if (!(receiver instanceof FakePlayer)) {
                sendStage(receiver, playerId, stage);
            }
        }
    }

    private static void send(ServerPlayer receiver, UUID playerId, String entry) {
        if (ServerPlayNetworking.canSend(receiver, SyncPayload.TYPE)) {
            ServerPlayNetworking.send(receiver, new SyncPayload(playerId, entry));
        }
    }

    private static void sendStage(ServerPlayer receiver, UUID playerId, int stage) {
        if (ServerPlayNetworking.canSend(receiver, StagePayload.TYPE)) {
            ServerPlayNetworking.send(receiver, new StagePayload(playerId, stage));
        }
    }

    /** Isolate optional upstream SRE API linkage from vanilla-only and workbench loads. */
    private static final class UpstreamStatsBridge {
        private static int totalGamesPlayed(UUID playerId) {
            return io.wifi.starrailexpress.contract.match.PlayerMatchStats.totalGamesPlayed(playerId);
        }
    }

    public record SyncPayload(UUID playerId, String entry) implements CustomPacketPayload {
        public static final Type<SyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
                HabitrainSkinsMod.MOD_ID, "hat_visibility"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncPayload> CODEC = StreamCodec.of(
                (buffer, payload) -> {
                    buffer.writeUUID(payload.playerId);
                    buffer.writeUtf(payload.entry == null ? "" : payload.entry, 64);
                },
                buffer -> new SyncPayload(buffer.readUUID(), buffer.readUtf(64)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Optional S2C evolution stage sync ({@code 0..3}, or {@code -1} to evict on disconnect). */
    public record StagePayload(UUID playerId, int stage) implements CustomPacketPayload {
        public static final Type<StagePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
                HabitrainSkinsMod.MOD_ID, "hat_stage"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StagePayload> CODEC = StreamCodec.of(
                (buffer, payload) -> {
                    buffer.writeUUID(payload.playerId);
                    buffer.writeVarInt(payload.stage);
                },
                buffer -> new StagePayload(buffer.readUUID(), buffer.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
