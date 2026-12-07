package com.mike.habitrainskins.mixin.client;

import com.habitrain.lottery.client.BackSkinClient;
import com.habitrain.lottery.client.render.BackSkinLayer;
import com.mike.habitrainskins.ElytraBackSkin;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ElytraModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Uses the provider's synced selection and preview context, with vanilla wing geometry. */
@Mixin(BackSkinLayer.class)
public abstract class ElytraBackLayerMixin extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    @Unique private static final ResourceLocation habitrain_skins$elytraTexture =
            ResourceLocation.withDefaultNamespace("textures/entity/elytra.png");
    @Unique private static final RenderType habitrain_skins$elytraRenderType =
            RenderType.armorCutoutNoCull(habitrain_skins$elytraTexture);
    @Unique private ElytraModel<AbstractClientPlayer> habitrain_skins$elytra;

    protected ElytraBackLayerMixin(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void habitrain_skins$renderElytra(PoseStack pose, MultiBufferSource buffers, int light,
            AbstractClientPlayer player, float limbSwing, float limbSwingAmount, float partialTick,
            float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!ElytraBackSkin.matches(BackSkinClient.appearanceFor(player).orElse(null))) return;
        ci.cancel();
        var viewer = Minecraft.getInstance().player;
        if (player.isInvisible() || player.isSpectator()
                || (viewer != null && player.isInvisibleTo(viewer))
                || player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) return;
        if (habitrain_skins$elytra == null) {
            habitrain_skins$elytra = new ElytraModel<>(
                    Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.ELYTRA));
        }
        pose.pushPose();
        try {
            // Match ElytraLayer's origin. ElytraModel handles crouching and gliding itself;
            // applying BackSkinLayer's torso transform would apply those offsets twice.
            pose.translate(0.0F, 0.0F, 0.125F);
            getParentModel().copyPropertiesTo(habitrain_skins$elytra);
            habitrain_skins$elytra.setupAnim(player, limbSwing, limbSwingAmount, ageInTicks,
                    netHeadYaw, headPitch);
            habitrain_skins$elytra.renderToBuffer(pose,
                    buffers.getBuffer(habitrain_skins$elytraRenderType),
                    light, OverlayTexture.NO_OVERLAY);
        } finally {
            pose.popPose();
        }
    }
}
