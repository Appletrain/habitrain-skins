package com.mike.habitrainskins.client.usp;

import com.habitrain.lottery.api.skin.SkinSounds;
import com.habitrain.lottery.api.skin.client.CustomSkinRenderPipeline;
import com.mike.habitrainskins.client.pistol.ImportedPistol;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;

import java.util.Set;

/** Replaces only the sound of an upstream pistol shot; never triggers a shot itself. */
public final class UspGunshotSound {
    private static final Set<ResourceLocation> UPSTREAM_SHOTS = Set.of(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "item.revolver.shoot"),
            ResourceLocation.fromNamespaceAndPath("trainmurdermystery", "item.revolver.shoot"),
            ResourceLocation.fromNamespaceAndPath("wathe", "item.revolver.shoot"));

    private UspGunshotSound() { }

    static boolean isUpstreamShot(SoundInstance sound) {
        return UPSTREAM_SHOTS.contains(sound.getLocation());
    }

    public static SoundInstance replacement(SoundInstance sound) {
        if (!isUpstreamShot(sound)) return null;
        var client = Minecraft.getInstance();
        if (client.level == null) return null;

        // Locate the shooter among all players first. A nearby skinned bystander
        // must not change the sound of another player's ordinary pistol.
        AbstractClientPlayer shooter = null;
        double distance = 4;
        for (var player : client.level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            double d = player.getEyePosition().distanceToSqr(sound.getX(), sound.getY(), sound.getZ());
            if (d < distance) { shooter = player; distance = d; }
        }
        if (shooter == null || !SkinSounds.isEnabled(shooter.getMainHandItem())) return null;
        if (!CustomSkinRenderPipeline.client().resolve(shooter).allowsOwnSkinFor("revolver")) return null;
        ImportedPistol pistol = ImportedPistol.of(shooter.getMainHandItem());
        if (pistol == null) return null;

        var manager = client.getSoundManager();
        // Resolve first so AbstractSoundInstance populates #sound (falling back to
        // SoundManager.EMPTY_SOUND with 1.0x volume/pitch if upstream audio is absent).
        sound.resolve(manager);
        float volume = safeVolume(sound);
        float pitch = safePitch(sound);
        ResourceLocation id = shooter == client.player ? pistol.shot : pistol.distantShot;
        var replacement = new SimpleSoundInstance(id, sound.getSource(), volume, pitch,
                SoundInstance.createUnseededRandom(), sound.isLooping(), sound.getDelay(), sound.getAttenuation(),
                sound.getX(), sound.getY(), sound.getZ(), sound.isRelative());
        // Preserve the original sound if an external resource pack removes ours.
        return isPlayable(replacement, manager) ? replacement : null;
    }

    static float safeVolume(SoundInstance sound) {
        if (sound.getSound() == null) return 1.0f;
        try {
            return sound.getVolume();
        } catch (RuntimeException ignored) {
            return 1.0f;
        }
    }

    static float safePitch(SoundInstance sound) {
        if (sound.getSound() == null) return 1.0f;
        try {
            return sound.getPitch();
        } catch (RuntimeException ignored) {
            return 1.0f;
        }
    }

    static boolean isPlayable(SoundInstance sound, SoundManager manager) {
        return sound.resolve(manager) != null
                && sound.getSound() != null
                && sound.getSound() != SoundManager.EMPTY_SOUND;
    }
}
