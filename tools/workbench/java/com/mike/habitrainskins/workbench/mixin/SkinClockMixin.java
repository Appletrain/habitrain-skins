package com.mike.habitrainskins.workbench.mixin;
import com.habitrain.lottery.client.SkinAnimationModels;
import com.mike.habitrainskins.workbench.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(SkinAnimationModels.class)
public abstract class SkinClockMixin {
    @Inject(method="clockTicks",at=@At("HEAD"),cancellable=true,remap=false)
    private static void clock(CallbackInfoReturnable<Float> cir){if(PreviewMotion.rendering||Workbench.scene)cir.setReturnValue(Workbench.motion.seconds*20);}
}
