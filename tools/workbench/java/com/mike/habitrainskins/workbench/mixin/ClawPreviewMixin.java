package com.mike.habitrainskins.workbench.mixin;
import com.mike.habitrainskins.client.claw.*;
import com.mike.habitrainskins.workbench.Workbench;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(ClawAnimation.class)
public abstract class ClawPreviewMixin {
    @Inject(method = "state", at = @At("HEAD"), cancellable = true, remap = false)
    private static void preview(LivingEntity owner, InteractionHand hand, float partial, CallbackInfoReturnable<ClawTimeline.Pose> cir) {
        if (Workbench.motion.id.equals("emerald_claw") && Workbench.motion.applies(owner)) cir.setReturnValue(Workbench.motion.claw());
    }
    @Inject(method = "cameraMotion", at = @At("HEAD"), cancellable = true, remap = false)
    private static void camera(Player owner,float partial,CallbackInfoReturnable<ClawTimeline.CameraMotion> cir) {
        if(Workbench.motion.id.equals("emerald_claw") && Workbench.motion.applies(owner)) {var motion=Workbench.motion.clawCamera();cir.setReturnValue(new ClawTimeline.CameraMotion(Workbench.left?-motion.yaw():motion.yaw(),motion.pitch()));}
    }
}
