package com.mike.habitrainskins.test;

import com.habitrain.lottery.api.player.HabiSkinPlayerApi;
import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinQuality;
import com.habitrain.lottery.api.skin.client.SkinPreviewContext;
import com.habitrain.lottery.client.BackSkinClient;
import com.habitrain.lottery.client.SkinClient;
import com.habitrain.lottery.client.gui.SkinWardrobeScreen;
import com.habitrain.lottery.client.render.BackSkinLayer;
import com.mike.habitrainskins.ElytraBackSkin;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.model.ElytraModel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Exercises the shipping render mixins, real back packets and real wardrobe in a fresh world. */
public final class ElytraSmoke implements ClientModInitializer {
    private final List<String> checks = new ArrayList<>();
    private final UUID observerOwner = UUID.randomUUID();
    private int phase, ticks, delay;
    private SkinWardrobeScreen screen;
    private CompletableFuture<Void> work;
    private net.minecraft.server.level.ServerPlayer remote;

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.getOverlay() != null || phase < 0) return;
            try { tick(mc); }
            catch (Throwable error) {
                HabitrainSkinsMod.LOGGER.error("ELYTRA_SMOKE FAIL phase {}", phase, error);
                checks.add("FAIL " + error); finish(mc);
            }
        });
    }

    private void tick(Minecraft mc) throws Exception {
        if (++ticks > 2400) throw new AssertionError("timeout phase " + phase);
        if (delay > 0) { delay--; return; }
        if (work != null) { if (!work.isDone()) return; work.join(); work = null; }
        switch (phase) {
            case 0 -> {
                if (ticks < 40 || mc.screen == null) return;
                check(HabiSkinApi.fromEntry(ElytraBackSkin.ENTRY).orElseThrow().quality() == SkinQuality.WHITE,
                        "registered-white-back-skin");
                check(SkinClient.bakedModel(ElytraBackSkin.MODEL) != null, "baked-vanilla-icon");
                mc.options.languageCode = "zh_cn";
                mc.getLanguageManager().setSelected("zh_cn"); mc.reloadResourcePacks();
                mc.options.renderDistance().set(2); mc.options.guiScale().set(2);
                mc.options.pauseOnLostFocus = false; mc.resizeDisplay(); next(60);
            }
            case 1 -> {
                String world = "elytra-smoke-" + UUID.randomUUID();
                mc.createWorldOpenFlows().createFreshLevel(world,
                        new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.PEACEFUL, false,
                                new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(42L, false, false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                                .createWorldDimensions(), new TitleScreen()); next(0);
            }
            case 2 -> {
                if (mc.player == null || mc.getSingleplayerServer() == null) return;
                work = server(mc, () -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    check(HabiSkinPlayerApi.unlock(player, "back", "elytra").ok(), "unlock-back-api");
                    check(HabiSkinPlayerApi.equip(player, "back", "elytra").ok(), "equip-back-api");
                    player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                }); next(30);
            }
            case 3 -> {
                if (!appearance(mc)) return;
                check(mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE),
                        "chest-slot-remains-armor");
                verifyRendering(mc);
                screen = new SkinWardrobeScreen(null); mc.setScreen(screen); mc.getToasts().clear();
                click("背部", false); next(20);
            }
            case 4 -> {
                click("原版鞘翅 ·", true); next(20);
            }
            case 5 -> {
                shot(mc, "elytra-equipped-wardrobe");
                check(!equip().active, "already-equipped-button-disabled");
                click("默认外观 ·", true);
                check(equip().active, "restore-default-button-enabled"); equip().onPress(); next(20);
            }
            case 6 -> {
                if (BackSkinClient.appearanceFor(mc.player).isPresent()) return;
                check(true, "restore-default-clears-packet-cache"); shot(mc, "elytra-default-wardrobe");
                work = server(mc, () -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    check("default".equals(HabiSkinPlayerApi.equipped(player.getUUID(), "back")), "default-persisted");
                    check(HabiSkinPlayerApi.equip(player, "back", "elytra").ok(), "re-equip-before-revoke");
                    check(HabiSkinPlayerApi.lock(player, "back", "elytra").ok(), "revoke-equipped-skin");
                    remote = FakePlayer.get(player.serverLevel(), new GameProfile(observerOwner, "ElytraObserver"));
                    check(HabiSkinPlayerApi.unlock(remote.getUUID(), "back", "elytra").ok(), "observer-unlock");
                    check(HabiSkinPlayerApi.equip(remote.getUUID(), "back", "elytra").ok(), "observer-equip");
                    EntityTrackingEvents.START_TRACKING.invoker().onStartTracking(remote, player);
                }); next(20);
            }
            case 7 -> {
                check(BackSkinClient.appearanceFor(mc.player).isEmpty(), "revoke-clears-worn-back");
                click("原版鞘翅 ·", true);
                check(!equip().active, "unowned-preview-cannot-equip");
                var remoteClient = new RemotePlayer(mc.level, new GameProfile(observerOwner, "ElytraObserver"));
                check(ElytraBackSkin.matches(BackSkinClient.appearanceFor(remoteClient).orElse(null)),
                        "observer-receives-real-tracking-packet");
                work = server(mc, () -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    EntityTrackingEvents.STOP_TRACKING.invoker().onStopTracking(remote, player);
                    check(player.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "server-armor-preserved");
                }); next(20);
            }
            case 8 -> {
                var remoteClient = new RemotePlayer(mc.level, new GameProfile(observerOwner, "ElytraObserver"));
                check(BackSkinClient.appearanceFor(remoteClient).isEmpty(), "stop-tracking-clears-cache"); finish(mc);
            }
        }
    }

    private void verifyRendering(Minecraft mc) throws Exception {
        var player = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "ElytraRenderFixture")) {
            @Override public PlayerSkin getSkin() {
                var skin = mc.player.getSkin();
                return new PlayerSkin(skin.texture(), skin.textureUrl(), skin.texture(), null, skin.model(), false);
            }
            @Override public boolean isModelPartShown(PlayerModelPart part) { return true; }
        };
        var renderer = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(player);
        var layer = new BackSkinLayer(renderer);
        var cape = new CapeLayer(renderer);
        var session = new SkinPreviewContext.Session();
        int[] vertices = {0};
        var consumer = (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    if (method.getName().equals("addVertex")) vertices[0]++;
                    return method.getReturnType() == VertexConsumer.class ? proxy : null;
                });
        MultiBufferSource buffers = type -> consumer;
        Runnable draw = () -> layer.render(new PoseStack(), buffers, 15728880, player, 0, 0, 0, 0, 0, 0);
        session.render(player, ElytraBackSkin.ENTRY, draw);
        check(vertices[0] > 0, "real-elytra-model-emits-vertices");
        var field = BackSkinLayer.class.getDeclaredField("habitrain_skins$elytra"); field.setAccessible(true);
        check(field.get(layer) instanceof ElytraModel<?>, "shipping-elytra-mixin-applied");
        player.elytraRotX = player.elytraRotY = player.elytraRotZ = 0;
        player.setPose(Pose.CROUCHING);
        for (int i = 0; i < 80; i++) session.render(player, ElytraBackSkin.ENTRY, draw);
        check(Math.abs(player.elytraRotX - 0.6981317F) < 0.001F, "vanilla-crouching-pose");
        player.setPose(Pose.STANDING); player.startFallFlying();
        for (int i = 0; i < 80; i++) session.render(player, ElytraBackSkin.ENTRY, draw);
        check(Math.abs(player.elytraRotZ + (float) Math.PI / 2) < 0.001F, "vanilla-gliding-pose");
        player.stopFallFlying();
        vertices[0] = 0; session.render(player, "back/default", draw);
        check(vertices[0] == 0, "default-preview-emits-no-wings");
        player.setInvisible(true);
        vertices[0] = 0; session.render(player, ElytraBackSkin.ENTRY, draw);
        check(vertices[0] == 0, "invisibility-hides-wings"); player.setInvisible(false);
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
        vertices[0] = 0; session.render(player, ElytraBackSkin.ENTRY, draw);
        check(vertices[0] == 0, "physical-elytra-is-not-drawn-twice");
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        vertices[0] = 0;
        session.render(player, ElytraBackSkin.ENTRY,
                () -> cape.render(new PoseStack(), buffers, 15728880, player, 0, 0, 0, 0, 0, 0));
        check(vertices[0] == 0, "cosmetic-elytra-hides-cape");
        session.render(player, "back/default",
                () -> cape.render(new PoseStack(), buffers, 15728880, player, 0, 0, 0, 0, 0, 0));
        check(vertices[0] > 0, "default-restores-cape");
        check(appearance(mc), "preview-does-not-change-synced-selection");
    }

    private CompletableFuture<Void> server(Minecraft mc, Runnable operation) {
        var result = new CompletableFuture<Void>();
        mc.getSingleplayerServer().execute(() -> {
            try { operation.run(); result.complete(null); }
            catch (Throwable error) { result.completeExceptionally(error); }
        }); return result;
    }
    private static boolean appearance(Minecraft mc) {
        return ElytraBackSkin.matches(BackSkinClient.appearanceFor(mc.player).orElse(null));
    }
    private Button equip() throws Exception {
        var field = SkinWardrobeScreen.class.getDeclaredField("equip"); field.setAccessible(true);
        return (Button) field.get(screen);
    }
    private void click(String label, boolean prefix) {
        Button button = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.visible && (prefix ? b.getMessage().getString().startsWith(label)
                        : b.getMessage().getString().equals(label))).findFirst()
                .orElseThrow(() -> new AssertionError("Missing button " + label));
        check(button.active, "clickable:" + label);
        screen.mouseClicked(button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0, 0);
    }
    private void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        synchronized (checks) { checks.add("PASS " + label); }
    }
    private void next(int delay) { phase++; this.delay = delay; }
    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(),
                message -> HabitrainSkinsMod.LOGGER.info("ELYTRA_CAPTURE {} {}", name, message.getString()));
    }
    private void finish(Minecraft mc) {
        phase = -1;
        try { Files.write(mc.gameDirectory.toPath().resolve("elytra-smoke-results.txt"), checks); }
        catch (Exception error) { throw new RuntimeException(error); }
        HabitrainSkinsMod.LOGGER.info("ELYTRA_SMOKE_DONE {}", checks); mc.stop();
    }
}
