package com.mike.habitrainskins.client;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.impl.IAnimatedPlayer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Keeps FirstPerson Model's body pass from drawing a second pair of animated arms. */
public final class FirstPersonModelCompat {
    private static final boolean FIRSTPERSON_LOADED = FabricLoader.getInstance().isModLoaded("firstperson");
    private static final MethodHandle ENABLED = apiHandle("isEnabled");
    private static final MethodHandle RENDERING_PLAYER = apiHandle("isRenderingPlayer");

    private FirstPersonModelCompat() { }

    static boolean enabledFor(AbstractClientPlayer player) {
        return FIRSTPERSON_LOADED && player != null && player == Minecraft.getInstance().player
                && Minecraft.getInstance().options.getCameraType().isFirstPerson() && active(ENABLED);
    }

    /**
     * The animation mode is the registration point: every current and future skin
     * that supplies a Player Animator third-person-model first-person pose is covered.
     * The other mod is optional and its F6 toggle is checked for each render pass.
     */
    public static boolean hideBodyArms(AbstractClientPlayer player) {
        if (!enabledFor(player) || !active(RENDERING_PLAYER)) return false;
        if (com.mike.habitrainskins.client.usp.UspPistolModels.rig(
                com.mike.habitrainskins.client.pistol.ImportedPistol.of(player.getMainHandItem())) != null) return true;
        if (com.mike.habitrainskins.client.knife.McsKnifeModels.rig(
                com.mike.habitrainskins.McsKnifeSkins.id(player.getMainHandItem())) != null) return true;
        if (!(player instanceof IAnimatedPlayer animated)) return false;
        var animation = animated.playerAnimator_getAnimation();
        return animation.isActive()
                && animation.getFirstPersonMode() == FirstPersonMode.THIRD_PERSON_MODEL;
    }

    private static MethodHandle apiHandle(String name) {
        if (!FIRSTPERSON_LOADED) return null;
        try {
            Class<?> api = Class.forName("dev.tr7zw.firstperson.api.FirstPersonAPI");
            return MethodHandles.publicLookup().findStatic(api, name, MethodType.methodType(boolean.class));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static boolean active(MethodHandle handle) {
        if (handle == null) return false;
        try {
            return (boolean) handle.invokeExact();
        } catch (Throwable ignored) {
            return false;
        }
    }
}
