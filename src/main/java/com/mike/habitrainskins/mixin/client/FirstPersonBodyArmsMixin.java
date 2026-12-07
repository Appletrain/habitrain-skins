package com.mike.habitrainskins.mixin.client;

import com.mike.habitrainskins.client.FirstPersonModelCompat;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PlayerModel.class, priority = 3000)
public abstract class FirstPersonBodyArmsMixin<T extends LivingEntity> extends HumanoidModel<T> {
    @Shadow @Final public ModelPart rightSleeve;
    @Shadow @Final public ModelPart leftSleeve;

    protected FirstPersonBodyArmsMixin(ModelPart root) { super(root); }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void habitrain_skins$hideExtraArms(T entity, float limbSwing, float limbSwingAmount,
            float age, float yaw, float pitch, CallbackInfo ci) {
        if (entity instanceof AbstractClientPlayer player && FirstPersonModelCompat.hideBodyArms(player)) {
            rightArm.visible = false;
            leftArm.visible = false;
            rightSleeve.visible = false;
            leftSleeve.visible = false;
        }
    }
}
