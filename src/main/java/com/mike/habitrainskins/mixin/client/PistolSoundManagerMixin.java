package com.mike.habitrainskins.mixin.client;

import com.mike.habitrainskins.client.usp.UspAnimation;
import com.mike.habitrainskins.client.usp.UspGunshotSound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 根据射手装备的皮肤替换开枪声；只拦截原版手枪声音事件。 */
@Mixin(SoundManager.class)
public abstract class PistolSoundManagerMixin {
    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"), cancellable = true)
    private void habitrain_skins$replacePistolGunshot(SoundInstance sound, CallbackInfo ci) {
        UspAnimation.observeSound(sound);
        SoundInstance usp = UspGunshotSound.replacement(sound);
        if (usp != null) {
            // Our own event IDs do not match the upstream IDs, so this cannot recurse.
            ((SoundManager) (Object) this).play(usp);
            ci.cancel();
        }
    }
}
