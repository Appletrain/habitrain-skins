package com.mike.habitrainskins.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe the authoritative shot before Fabric dispatches/cancels the custom payload. */
// Later-applied HEAD injections precede Fabric's existing cancellable HEAD handler.
@Mixin(value = ClientCommonPacketListenerImpl.class, priority = 900)
public abstract class PistolClientPacketListenerMixin {
    @Inject(method = "handleCustomPayload(Lnet/minecraft/network/protocol/common/ClientboundCustomPayloadPacket;)V",
            at = @At("HEAD"))
    private void habitrain_skins$shot(ClientboundCustomPayloadPacket packet, CallbackInfo ci) {
        if (!((Object) this instanceof ClientPacketListener listener)
                || !(packet.payload() instanceof PistolShotPayloadAccessor shot)) return;
        int shooterId = shot.habitrain_skins$shooterId();
        Minecraft client = Minecraft.getInstance();
        if (client.isSameThread()) {
            if (client.getConnection() == listener) {
                com.mike.habitrainskins.client.usp.UspAnimation.onShotPacket(shooterId);
            }
            return;
        }
        client.execute(() -> {
            if (client.getConnection() == listener) {
                com.mike.habitrainskins.client.usp.UspAnimation.onShotPacket(shooterId);
            }
        });
    }
}
