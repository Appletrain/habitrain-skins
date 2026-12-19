package com.mike.habitrainskins.client;

import com.mike.habitrainskins.client.claw.ClawAnimation;
import com.mike.habitrainskins.client.wand.AstralWandAnimation;
import io.wifi.starrailexpress.api.registry.RoleClientBootstrap;
import io.wifi.starrailexpress.contract.client.ClientCameraCutRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

public final class SkinCameraBootstrap implements RoleClientBootstrap {
    @Override public void register(Context context) {
        ClientCameraCutRegistry.registerImpulse(ResourceLocation.fromNamespaceAndPath("habitrain_skins", "hand_motion"),
                (entity, tick) -> {
                    var client = Minecraft.getInstance();
                    if (client.player == null || entity != client.player || client.isPaused()) return null;
                    var claw = ClawAnimation.cameraMotion(client.player, tick);
                    var wand = AstralWandAnimation.cameraMotion(client.player, tick);
                    float yaw = claw.yaw() + wand.yaw(), pitch = claw.pitch() + wand.pitch();
                    return yaw == 0 && pitch == 0 ? null : new ClientCameraCutRegistry.Rotation(yaw, pitch);
                });
    }
}
