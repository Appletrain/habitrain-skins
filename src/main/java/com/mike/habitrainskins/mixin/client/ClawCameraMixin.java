package com.mike.habitrainskins.mixin.client;

import com.mike.habitrainskins.client.claw.ClawAnimation;
import com.mike.habitrainskins.client.wand.AstralWandAnimation;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class ClawCameraMixin {
    @Unique
    private static final boolean habitrain_skins$sreLoaded =
            FabricLoader.getInstance().isModLoaded("starrailexpress");

    @Shadow private float xRot;
    @Shadow private float yRot;
    @Shadow private void setRotation(float yRot, float xRot) { throw new AssertionError(); }

    @Inject(method = "setup", at = @At("TAIL"))
    private void habitrain_skins$clawCut(BlockGetter level, Entity entity, boolean detached,
            boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (detached || entity != client.player || client.player == null || client.isPaused()
                || habitrain_skins$screenShakeDisabled()) return;
        var motion = ClawAnimation.cameraMotion(client.player, partialTick);
        var wand = AstralWandAnimation.cameraMotion(client.player, partialTick);
        float yaw = motion.yaw() + wand.yaw(), pitch = motion.pitch() + wand.pitch();
        if (yaw != 0 || pitch != 0) {
            setRotation(yRot + yaw, Mth.clamp(xRot + pitch, -90.0F, 90.0F));
        }
    }

    @Unique
    private static boolean habitrain_skins$screenShakeDisabled() {
        if (!habitrain_skins$sreLoaded) return false;
        try {
            return UpstreamCameraPrefs.isScreenShakeDisabled();
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    private static final class UpstreamCameraPrefs {
        private static boolean isScreenShakeDisabled() {
            return io.wifi.starrailexpress.contract.client.ClientCosmetics.current().disableScreenShake();
        }
    }
}
