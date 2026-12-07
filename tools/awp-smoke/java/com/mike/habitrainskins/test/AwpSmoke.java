package com.mike.habitrainskins.test;

import com.habitrain.lottery.api.player.HabiSkinPlayerApi;
import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.client.SkinPreviewContext;
import com.habitrain.lottery.client.BackSkinClient;
import com.habitrain.lottery.client.SkinClient;
import com.habitrain.lottery.client.gui.SkinWardrobeScreen;
import com.habitrain.lottery.client.render.BackSkinLayer;
import com.mike.habitrainskins.AwpBackSkins;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.client.back.AwpBackModels;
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
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Real wardrobe, atlas, torso rendering and tracking packets in an isolated flat world. */
public final class AwpSmoke implements ClientModInitializer {
    private final List<String> checks = new ArrayList<>();
    private final UUID observer = UUID.randomUUID();
    private int phase, ticks, delay, variant;
    private SkinWardrobeScreen screen;
    private CompletableFuture<Void> work;
    private net.minecraft.server.level.ServerPlayer remote;

    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.getOverlay() != null || phase < 0) return;
            try { tick(mc); }
            catch (Throwable error) {
                HabitrainSkinsMod.LOGGER.error("AWP_SMOKE FAIL phase {}", phase, error);
                checks.add("FAIL " + error); finish(mc);
            }
        });
    }

    private String id() { return AwpBackSkins.IDS.get(variant); }
    private void tick(Minecraft mc) throws Exception {
        if (++ticks > 2400) throw new AssertionError("timeout phase " + phase);
        if (delay > 0) { delay--; return; }
        if (work != null) { if (!work.isDone()) return; work.join(); work = null; }
        switch (phase) {
            case 0 -> {
                if (ticks < 40 || mc.screen == null) return;
                for (String id : AwpBackSkins.IDS) {
                    check(HabiSkinApi.find("back", id).isPresent(), "registered:" + id);
                    check(SkinClient.bakedModel(AwpBackSkins.model(id)) instanceof AwpBackModels,
                            "custom-mesh-baked:" + id);
                }
                mc.options.languageCode = "zh_cn";
                mc.getLanguageManager().setSelected("zh_cn"); mc.reloadResourcePacks();
                mc.options.renderDistance().set(2); mc.options.guiScale().set(2);
                mc.options.pauseOnLostFocus = false; mc.resizeDisplay(); next(60);
            }
            case 1 -> {
                String world = "awp-smoke-" + UUID.randomUUID();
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
                    for (String id : AwpBackSkins.IDS) {
                        check(HabiSkinPlayerApi.unlock(player, "back", id).ok(), "unlock:" + id);
                        check(HabiSkinPlayerApi.unlock(observer, "back", id).ok(), "observer-unlock:" + id);
                    }
                    check(HabiSkinPlayerApi.equip(player, "back", id()).ok(), "equip-first-variant");
                    remote = FakePlayer.get(player.serverLevel(), new GameProfile(observer, "AwpObserver"));
                    player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                }); next(30);
            }
            case 3 -> {
                if (!id().equals(BackSkinClient.appearanceFor(mc.player).orElseThrow().id())) return;
                verifyRendering(mc);
                screen = new SkinWardrobeScreen(null); mc.setScreen(screen); mc.getToasts().clear();
                click("背部", false); next(25);
            }
            case 4 -> {
                String name = switch (id()) {
                    case "awp_dragon_lore" -> "背挂 AWP · 巨龙传说";
                    case "awp_fade" -> "背挂 AWP · 渐变之色";
                    default -> "背挂 AWP";
                };
                var button = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                        .filter(b -> b.visible && b.getMessage().getString().startsWith(name + " · "))
                        .filter(b -> !id().equals("awp") || (!b.getMessage().getString().contains("巨龙传说")
                                && !b.getMessage().getString().contains("渐变之色")))
                        .findFirst().orElseThrow(() -> new AssertionError("Missing tile " + id()));
                button.onPress();
                check(SkinClient.hasModel("back", id()), "wardrobe-resource-available:" + id());
                next(20);
            }
            case 5 -> {
                shot(mc, id() + "-wardrobe");
                work = server(mc, () -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    check(HabiSkinPlayerApi.equip(player, "back", id()).ok(), "equip:" + id());
                    check(HabiSkinPlayerApi.equip(observer, "back", id()).ok(), "observer-equip:" + id());
                    EntityTrackingEvents.START_TRACKING.invoker().onStartTracking(remote, player);
                }); next(25);
            }
            case 6 -> {
                check(id().equals(BackSkinClient.appearanceFor(mc.player).orElseThrow().id()), "self-synced:" + id());
                var fixture = new RemotePlayer(mc.level, new GameProfile(observer, "AwpObserver"));
                check(id().equals(BackSkinClient.appearanceFor(fixture).orElseThrow().id()), "observer-synced:" + id());
                check(mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE), "armor-preserved:" + id());
                if (++variant < AwpBackSkins.IDS.size()) { phase = 4; delay = 20; }
                else { variant--; next(10); }
            }
            case 7 -> {
                click("默认外观 ·", true);
                var field = SkinWardrobeScreen.class.getDeclaredField("equip"); field.setAccessible(true);
                var equip = (Button) field.get(screen);
                check(equip.active, "restore-default-available"); equip.onPress(); next(25);
            }
            case 8 -> {
                check(BackSkinClient.appearanceFor(mc.player).isEmpty(), "restore-default-clears-back");
                shot(mc, "awp-default-wardrobe");
                work = server(mc, () -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    check("default".equals(HabiSkinPlayerApi.equipped(player.getUUID(), "back")), "default-persisted");
                    EntityTrackingEvents.STOP_TRACKING.invoker().onStopTracking(remote, player);
                }); next(20);
            }
            case 9 -> {
                var fixture = new RemotePlayer(mc.level, new GameProfile(observer, "AwpObserver"));
                check(BackSkinClient.appearanceFor(fixture).isEmpty(), "stop-tracking-clears-back");
                finish(mc);
            }
        }
    }

    private void verifyRendering(Minecraft mc) {
        var player = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "AwpRenderFixture"));
        var renderer = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(player);
        var layer = new BackSkinLayer(renderer);
        var session = new SkinPreviewContext.Session();
        int[] vertices = {0};
        List<Float> z = new ArrayList<>();
        var consumer = (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);
                    if (method.getName().equals("addVertex")) {
                        vertices[0]++;
                        for (int i = 0; i < 3; i++) check(Float.isFinite((float) args[i]), "finite-render-coordinate");
                        z.add((float) args[2]);
                    }
                    return method.getReturnType() == VertexConsumer.class ? proxy : null;
                });
        MultiBufferSource buffers = type -> consumer;
        Runnable draw = () -> layer.render(new PoseStack(), buffers, 15728880, player, 0, 0, 0, 0, 0, 0);
        for (String id : AwpBackSkins.IDS) {
            var model = SkinClient.bakedModel(AwpBackSkins.model(id));
            var quads = model.getQuads(null, null, RandomSource.create());
            check(quads.size() > 3000, "complete-gun-and-scope-mesh:" + id);
            check(quads.stream().noneMatch(q -> q.getSprite().contents().name().equals(MissingTextureAtlasSprite.getLocation())),
                    "all-atlas-textures-present:" + id);
            check(quads.stream().map(q -> q.getSprite().contents().name()).distinct().count() == 2,
                    "separate-gun-and-scope-textures:" + id);
            vertices[0] = 0; z.clear(); session.render(player, "back/" + id, draw);
            check(vertices[0] == quads.size() * 4, "real-back-layer-emits-full-mesh:" + id);
            check(z.stream().allMatch(p -> p > 0.2F), "mesh-behind-torso:" + id);
            renderer.getModel().body.xRot = 0.5F;
            vertices[0] = 0; session.render(player, "back/" + id, draw);
            check(vertices[0] == quads.size() * 4, "crouched-torso-render:" + id);
            renderer.getModel().body.xRot = 0;
        }
        vertices[0] = 0; session.render(player, "back/default", draw);
        check(vertices[0] == 0, "default-preview-hides-gun");
        player.setInvisible(true);
        session.render(player, "back/awp", draw);
        check(vertices[0] == 0, "invisible-player-hides-gun");
        check(id().equals(BackSkinClient.appearanceFor(mc.player).orElseThrow().id()), "preview-does-not-equip");
    }

    private CompletableFuture<Void> server(Minecraft mc, Runnable operation) {
        var result = new CompletableFuture<Void>();
        mc.getSingleplayerServer().execute(() -> {
            try { operation.run(); result.complete(null); }
            catch (Throwable error) { result.completeExceptionally(error); }
        }); return result;
    }
    private void click(String label, boolean prefix) {
        Button button = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.visible && (prefix ? b.getMessage().getString().startsWith(label)
                        : b.getMessage().getString().equals(label))).findFirst()
                .orElseThrow(() -> new AssertionError("Missing button " + label));
        check(button.active, "clickable:" + label); button.onPress();
    }
    private void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        if (!label.equals("finite-render-coordinate")) synchronized (checks) { checks.add("PASS " + label); }
    }
    private void next(int delay) { phase++; this.delay = delay; }
    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(),
                message -> HabitrainSkinsMod.LOGGER.info("AWP_CAPTURE {} {}", name, message.getString()));
    }
    private void finish(Minecraft mc) {
        phase = -1;
        try { Files.write(mc.gameDirectory.toPath().resolve("awp-smoke-results.txt"), checks); }
        catch (Exception error) { throw new RuntimeException(error); }
        HabitrainSkinsMod.LOGGER.info("AWP_SMOKE_DONE {}", checks); mc.stop();
    }
}
