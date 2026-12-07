package com.mike.habitrainskins.network;

import com.mike.habitrainskins.HabitrainSkinsMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.UUID;

/** 击杀演出只接受服务端已经确认的死亡；不接受客户端申报。 */
public final class AstralWandEvents {
    private AstralWandEvents() { }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(KillPayload.TYPE, KillPayload.CODEC);
    }

    public static void killed(Player killer, Player victim) {
        if (!(killer instanceof ServerPlayer serverKiller) || victim == null || killer == victim
                || serverKiller.level() != victim.level()
                || !(victim.level() instanceof ServerLevel victimLevel)) return;
        KillPayload payload = new KillPayload(killer.getUUID(), victim.getX(), victim.getY() + 0.7, victim.getZ());
        for (ServerPlayer viewer : victimLevel.players()) {
            if (viewer.distanceToSqr(victim) <= 96 * 96 && ServerPlayNetworking.canSend(viewer, KillPayload.TYPE)) {
                ServerPlayNetworking.send(viewer, payload);
            }
        }
    }

    public record KillPayload(UUID killer, double x, double y, double z) implements CustomPacketPayload {
        public static final Type<KillPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
                HabitrainSkinsMod.MOD_ID, "astral_wand_kill"));
        public static final StreamCodec<RegistryFriendlyByteBuf, KillPayload> CODEC = StreamCodec.of(
                (buf, value) -> {
                    buf.writeUUID(value.killer());
                    buf.writeDouble(value.x()); buf.writeDouble(value.y()); buf.writeDouble(value.z());
                }, buf -> new KillPayload(buf.readUUID(), buf.readDouble(), buf.readDouble(), buf.readDouble()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
