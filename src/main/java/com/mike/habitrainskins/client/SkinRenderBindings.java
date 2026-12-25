package com.mike.habitrainskins.client;

import com.habitrain.lottery.api.skin.client.CustomSkinRenderPipeline;
import com.habitrain.lottery.api.skin.client.SkinVisualAttributes;
import com.mike.habitrainskins.AstralWandSkin;
import com.mike.habitrainskins.BaguetteSkin;
import com.mike.habitrainskins.ChickGrowthSkin;
import com.mike.habitrainskins.ElytraBackSkin;
import com.mike.habitrainskins.EmeraldClawSkin;
import com.mike.habitrainskins.McsKnifeSkins;
import com.mike.habitrainskins.StaticSkinSpecs;
import com.mike.habitrainskins.client.baguette.BaguetteClient;
import com.mike.habitrainskins.client.baguette.BaguetteModels;
import com.mike.habitrainskins.client.claw.ClawAnimation;
import com.mike.habitrainskins.client.claw.ClawPlayerAnimation;
import com.mike.habitrainskins.client.claw.ClawRenderer;
import com.mike.habitrainskins.client.hat.ChickGrowthModels;
import com.mike.habitrainskins.client.hat.HatAppearanceResolver;
import com.mike.habitrainskins.client.hat.HatRenderBuffers;
import com.mike.habitrainskins.client.knife.McsKnifeModels;
import com.mike.habitrainskins.client.knife.McsKnifeRenderer;
import com.mike.habitrainskins.client.pistol.ImportedPistol;
import com.mike.habitrainskins.client.spring.SpringHatRenderer;
import com.mike.habitrainskins.client.usp.UspAnimation;
import com.mike.habitrainskins.client.usp.UspGunshotSound;
import com.mike.habitrainskins.client.usp.UspPistolModels;
import com.mike.habitrainskins.client.usp.UspRenderer;
import com.mike.habitrainskins.client.wand.AstralWandAnimation;
import com.mike.habitrainskins.client.wand.AstralWandRenderer;
import com.mojang.math.Axis;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import io.wifi.starrailexpress.contract.client.ClientWeaponEffectEvents;
import io.wifi.starrailexpress.contract.client.PlayerLayerEvents;
import io.wifi.starrailexpress.contract.client.PlayerPoseRenderRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ElytraModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;

/** Stable skin keys own individual draws. Shared scopes restore each holder even on nested draws. */
final class SkinRenderBindings {
    private SkinRenderBindings() {}

    static void register() {
        for (String key : StaticSkinSpecs.ownKeys()) {
            boolean elytra = key.equals(ElytraBackSkin.ENTRY);
            boolean pistol = key.equals("revolver/" + ImportedPistol.USP_S.id) || key.equals("revolver/" + ImportedPistol.DEAGLE.id);
            CustomSkinRenderPipeline.registerAttributes(key,
                    new SkinVisualAttributes(0, 0, elytra ? 0.125F : 0, elytra, true, pistol));
        }
        CustomSkinRenderPipeline.registerWeaponRenderer(AstralWandSkin.ENTRY, AstralWandRenderer::render);
        CustomSkinRenderPipeline.registerWeaponRenderer(EmeraldClawSkin.ENTRY, ClawRenderer::render);
        CustomSkinRenderPipeline.registerWeaponRenderer(BaguetteSkin.ENTRY,
                (renderer, stack, context, left, poses, buffers, light, overlay, model) ->
                        BaguetteModels.render(renderer, stack, context, left, poses, buffers, light, overlay));
        CustomSkinRenderPipeline.registerWeaponRenderer(ChickGrowthSkin.ENTRY, ChickGrowthModels::render);
        CustomSkinRenderPipeline.MESH.register(StandaloneMeshRenderDispatcher::tryRender);
        CustomSkinRenderPipeline.HOLDER.register((entity, stack, draw) -> {
            var wand = AstralWandAnimation.push(entity);
            var claw = ClawAnimation.push(entity);
            var pistol = UspAnimation.push(entity, stack);
            var bread = BaguetteClient.owner(entity);
            var chick = ChickGrowthModels.pushHolder(entity);
            try { draw.run(); }
            finally {
                ChickGrowthModels.popHolder(chick);
                BaguetteClient.owner(bread);
                UspAnimation.pop(pistol);
                ClawAnimation.pop(claw);
                AstralWandAnimation.pop(wand);
            }
        });
        // FirstPerson Model can cancel renderArmWithItem before Lottery dispatches HAND.
        PlayerPoseRenderRegistry.BEFORE_HANDS.register((partial, poses, buffers, player, light) -> {
            if (!renderPistolBeforeHands(player)) return;
            poses.pushPose();
            try {
                // Vanilla applies these rotations between renderHandsWithItems and renderArmWithItem.
                float xBob = Mth.lerp(partial, player.xBobO, player.xBob);
                float yBob = Mth.lerp(partial, player.yBobO, player.yBob);
                poses.mulPose(Axis.XP.rotationDegrees((player.getViewXRot(partial) - xBob) * 0.1F));
                poses.mulPose(Axis.YP.rotationDegrees((player.getViewYRot(partial) - yBob) * 0.1F));
                UspRenderer.firstPerson(player, poses, buffers, light);
            } finally {
                poses.popPose();
            }
        });
        // With vanilla hands enabled, FirstPerson Model may draw an extra empty offhand directly.
        CustomSkinRenderPipeline.HIDE_ARM.register(entity -> entity instanceof AbstractClientPlayer player
                && player.getOffhandItem().isEmpty() && renderPistolBeforeHands(player));
        CustomSkinRenderPipeline.HAND.register((player, partial, pitch, hand, swing, stack, equip, poses, buffers, light) -> {
            if (!player.isAlive() || player.isSpectator()) return false;
            var main = player.getMainHandItem();
            var pistol = ImportedPistol.of(main);
            if (pistol != null) {
                if (hand != InteractionHand.MAIN_HAND) return stack.isEmpty() && UspPistolModels.rig(pistol) != null;
                return renderPistolBeforeHands(player) || UspRenderer.firstPerson(player, poses, buffers, light);
            }
            var id = McsKnifeSkins.id(main);
            return id != null && (hand == InteractionHand.MAIN_HAND
                    ? McsKnifeRenderer.firstPerson(player, partial, poses, buffers, light)
                    : stack.isEmpty() && McsKnifeModels.rig(id) != null);
        });
        CustomSkinRenderPipeline.FLASH_READY.register(stack -> UspPistolModels.rig(ImportedPistol.of(stack)) != null);
        ClientWeaponEffectEvents.SHOT.register(shooter -> UspAnimation.onShotPacket(shooter.getId()));
        ClientWeaponEffectEvents.SOUND.register(sound -> {
            UspAnimation.observeSound(sound);
            var replacement = UspGunshotSound.replacement(sound);
            return replacement == null ? sound : replacement;
        });
        PlayerLayerEvents.BODY_YAW.register((player, yaw, partial) -> FirstPersonMode.isFirstPersonPass()
                && player == Minecraft.getInstance().player && ClawPlayerAnimation.isActive(player)
                ? player.getViewYRot(partial) : yaw);
        PlayerLayerEvents.HIDE_ARM_ARMOR.register(FirstPersonModelCompat::hideBodyArms);
        PlayerPoseRenderRegistry.HIDE_HELD_ITEMS.register(entity -> entity instanceof AbstractClientPlayer player
                && FirstPersonModelCompat.hideBodyArms(player));
        PlayerPoseRenderRegistry.AFTER_SETUP.register((model, entity, walk, speed, age, yaw, pitch) -> {
            if (entity instanceof AbstractClientPlayer player && FirstPersonModelCompat.hideBodyArms(player)) {
                model.leftArm.visible = model.rightArm.visible = false;
                model.leftSleeve.visible = model.rightSleeve.visible = false;
            }
        });
        CustomSkinRenderPipeline.HEAD.register((renderer, entity, stack, display, left, pose, buffers, light) -> {
            if (!HatAppearanceResolver.managedHat(stack)) return false;
            var view = HatAppearanceResolver.view(entity);
            var displayed = HatAppearanceResolver.physicalStack(entity, stack, view);
            if (!displayed.isEmpty() && !SpringHatRenderer.tryRender(entity, displayed, pose, buffers, light, view)) {
                var target = HatAppearanceResolver.managedHat(displayed) ? HatRenderBuffers.item(buffers, view.opacity()) : buffers;
                var previousOwner = ChickGrowthModels.pushDisplayedOwner(view.owner());
                try {
                    renderer.renderItem(entity, displayed, display, left, pose, target, light);
                } finally {
                    ChickGrowthModels.popDisplayedOwner(previousOwner);
                }
            }
            return true;
        });
        CustomSkinRenderPipeline.registerBackRenderer(ElytraBackSkin.ENTRY,
                (model, poses, buffers, light, player, stride, amount, partial, age, yaw, pitch) -> {
                    if (player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) return true;
                    if (elytra == null) {
                        elytra = new ElytraModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.ELYTRA));
                    }
                    model.copyPropertiesTo(elytra);
                    elytra.setupAnim(player, stride, amount, age, yaw, pitch);
                    elytra.renderToBuffer(poses, buffers.getBuffer(ELYTRA_TEXTURE), light, OverlayTexture.NO_OVERLAY);
                    return true;
                });
    }

    private static boolean renderPistolBeforeHands(AbstractClientPlayer player) {
        return FirstPersonModelCompat.enabledFor(player) && player.isAlive() && !player.isSpectator()
                && UspPistolModels.rig(ImportedPistol.of(player.getMainHandItem())) != null;
    }

    static void clearSessionCaches() {
        elytra = null;
    }

    private static ElytraModel<AbstractClientPlayer> elytra;
    private static final RenderType ELYTRA_TEXTURE = RenderType.armorCutoutNoCull(
            ResourceLocation.withDefaultNamespace("textures/entity/elytra.png"));
}
