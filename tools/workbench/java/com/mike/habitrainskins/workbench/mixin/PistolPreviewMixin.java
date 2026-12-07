package com.mike.habitrainskins.workbench.mixin;
import com.mike.habitrainskins.client.usp.UspAnimation;
import com.mike.habitrainskins.workbench.Workbench;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(UspAnimation.class)
public abstract class PistolPreviewMixin {
    @Inject(method = "frame", at = @At("HEAD"), cancellable = true, remap = false)
    private static void preview(LivingEntity owner, CallbackInfoReturnable<UspAnimation.Frame> cir) {
        if ((Workbench.motion.id.equals("usp_s") || Workbench.motion.id.equals("deagle")) && Workbench.motion.applies(owner)) cir.setReturnValue(Workbench.motion.pistol());
    }
}
