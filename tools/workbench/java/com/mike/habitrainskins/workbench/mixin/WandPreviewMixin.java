package com.mike.habitrainskins.workbench.mixin;
import com.mike.habitrainskins.client.wand.*;
import com.mike.habitrainskins.workbench.Workbench;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(AstralWandAnimation.class)
public abstract class WandPreviewMixin {
    @Inject(method = "pose(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/InteractionHand;F)Lcom/mike/habitrainskins/client/wand/WandTimeline$Pose;", at = @At("HEAD"), cancellable = true, remap = false)
    private static void preview(LivingEntity owner, InteractionHand hand, float partial, CallbackInfoReturnable<WandTimeline.Pose> cir) {
        if (Workbench.motion.id.equals("astral_wand") && Workbench.motion.applies(owner)) cir.setReturnValue(Workbench.motion.wand());
    }
    @Inject(method = "time", at = @At("HEAD"), cancellable = true, remap = false)
    private static void time(float partial, CallbackInfoReturnable<Float> cir) {
        if (com.mike.habitrainskins.workbench.PreviewMotion.rendering || Workbench.scene)
            cir.setReturnValue(Workbench.motion.seconds * 20);
    }
    @Inject(method = "cameraMotion", at = @At("HEAD"), cancellable = true, remap = false)
    private static void camera(Player owner,float partial,CallbackInfoReturnable<WandTimeline.CameraMotion> cir) {
        if(Workbench.motion.id.equals("astral_wand") && Workbench.motion.applies(owner)) {var motion=Workbench.motion.wand().camera();cir.setReturnValue(new WandTimeline.CameraMotion(Workbench.left?-motion.yaw():motion.yaw(),motion.pitch()));}
    }
}
