package com.mike.habitrainskins.workbench.mixin;
import com.mike.habitrainskins.client.knife.*;
import com.mike.habitrainskins.workbench.Workbench;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(McsKnifeAnimation.class)
public abstract class KnifePreviewMixin {
    @Inject(method = "frame", at = @At("HEAD"), cancellable = true, remap = false)
    private static void preview(AbstractClientPlayer owner, float partial, CallbackInfoReturnable<McsKnifeTimeline.Frame> cir) {
        if ((Workbench.motion.id.equals("ct_knife") || Workbench.motion.id.equals("t_knife")) && Workbench.motion.applies(owner)) cir.setReturnValue(Workbench.motion.knife());
    }
}
