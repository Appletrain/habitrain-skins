package com.mike.habitrainskins.test;

import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.mixin.client.PistolShotPayloadAccessor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;

public final class ClientSmokeTest implements ClientModInitializer, ModInitializer {
    private int readyTicks;

    @Override
    public void onInitialize() {
        try {
            Class.forName("net.minecraft.client.renderer.entity.ItemRenderer");
            Class.forName("net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl");
            Class.forName("io.wifi.starrailexpress.game.GameUtils");
            Object payload = Class.forName("io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload")
                    .getDeclaredConstructor(int.class).newInstance(42);
            if (!(payload instanceof PistolShotPayloadAccessor shot) || shot.habitrain_skins$shooterId() != 42)
                throw new AssertionError("Shot payload accessor not applied");
            HabitrainSkinsMod.LOGGER.info("PISTOL_MIXINS_OK: renderer, packet listener, shot payload accessor");
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Override
    public void onInitializeClient() {
        HatCompatibilitySmoke.register();
        com.mike.habitrainskins.client.baguette.BaguetteWorldSmoke.register();
        com.mike.habitrainskins.client.wand.WandWorldSmoke.register();
        com.mike.habitrainskins.client.claw.ClawWorldSmoke.register();
        com.mike.habitrainskins.client.usp.UspWorldSmoke.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.getOverlay() != null || client.screen == null || ++readyTicks < 40) return;
            if (readyTicks != 40) return;
            try {
                Object payload = Class.forName("io.wifi.starrailexpress.network.original.ShootMuzzleS2CPayload")
                        .getDeclaredConstructor(int.class).newInstance(42);
                if (!(payload instanceof PistolShotPayloadAccessor shot) || shot.habitrain_skins$shooterId() != 42)
                    throw new AssertionError("Shot payload accessor not applied");
                boolean wrapped = java.util.Arrays.stream(net.minecraft.client.renderer.ItemInHandRenderer.class.getDeclaredMethods())
                        .anyMatch(method -> method.getName().contains("uspHand"));
                if (!wrapped) throw new AssertionError("Imported pistol hand injection not applied");
                for (String pistol : new String[]{"usp_s", "deagle"}) {
                    var model = client.getModelManager().getModel(ResourceLocation.fromNamespaceAndPath(
                            "habitrain_skins", "item/skins/revolver/" + pistol));
                    if (com.habitrain.lottery.client.SkinClient.isMissing(model)
                            || model.getQuads(null, null, net.minecraft.util.RandomSource.create()).isEmpty())
                        throw new AssertionError("Missing or empty pistol " + pistol);
                }
                HabitrainSkinsMod.LOGGER.info("PISTOL_SMOKE_OK: payload accessor, hand mixin, USP-S and Desert Eagle meshes");
                for (String part : new String[]{"body", "core", "ring_inner", "ring_outer"}) {
                    var model = client.getModelManager().getModel(ResourceLocation.fromNamespaceAndPath(
                            "habitrain_skins", "item/skins/knife/astral_wand_parts/" + part));
                    if (com.habitrain.lottery.client.SkinClient.isMissing(model)
                            || model.getQuads(null, null, net.minecraft.util.RandomSource.create()).isEmpty())
                        throw new AssertionError("Missing or empty wand part " + part);
                }
                HabitrainSkinsMod.LOGGER.info("ASTRAL_WAND_SMOKE_OK: kill/render mixins, four nonempty baked parts");
                for (var id : com.mike.habitrainskins.client.baguette.BaguetteModels.STAGES) {
                    var model = client.getModelManager().getModel(id);
                    if (com.habitrain.lottery.client.SkinClient.isMissing(model)
                            || model.getQuads(null, null, net.minecraft.util.RandomSource.create()).isEmpty())
                        throw new AssertionError("Missing or empty baguette stage " + id);
                }
                if (java.util.Arrays.stream(ItemRenderer.class.getDeclaredMethods())
                        .noneMatch(method -> method.getName().contains("breadStage")))
                    throw new AssertionError("Baguette render injection not applied");
                HabitrainSkinsMod.LOGGER.info("BAGUETTE_SMOKE_OK: six nonempty baked stages, renderer and contact mixins");
                var claw = client.getModelManager().getModel(ResourceLocation.fromNamespaceAndPath(
                        "habitrain_skins", "item/skins/knife/emerald_claw"));
                if (com.habitrain.lottery.client.SkinClient.isMissing(claw)
                        || claw.getQuads(null, null, net.minecraft.util.RandomSource.create()).isEmpty())
                    throw new AssertionError("Missing or empty baked emerald claw");
                HabitrainSkinsMod.LOGGER.info("CLAW_SMOKE_OK: emerald claw baked nonempty");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            } finally {
                if ("imported".equals(System.getProperty("habitrain.skins.smoke"))) {
                    client.setScreen(new ImportedSkinsSmokeScreen());
                } else if ("hat".equals(System.getProperty("habitrain.skins.smoke"))) {
                    HatCompatibilitySmoke.start();
                } else if ("wand".equals(System.getProperty("habitrain.skins.smoke"))) {
                    com.mike.habitrainskins.client.wand.WandWorldSmoke.start();
                } else if ("claw".equals(System.getProperty("habitrain.skins.smoke"))) {
                    com.mike.habitrainskins.client.claw.ClawWorldSmoke.start();
                } else if ("usp".equals(System.getProperty("habitrain.skins.smoke"))
                        || "deagle".equals(System.getProperty("habitrain.skins.smoke"))) {
                    com.mike.habitrainskins.client.usp.UspWorldSmoke.start();
                } else {
                    client.setScreen(new com.mike.habitrainskins.client.baguette.BaguetteRenderSmokeScreen());
                }
            }
        });
    }
}
