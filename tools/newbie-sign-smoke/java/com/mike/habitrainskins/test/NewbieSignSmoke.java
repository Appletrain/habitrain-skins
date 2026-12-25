package com.mike.habitrainskins.test;

import com.habitrain.lottery.api.player.HabiSkinPlayerApi;
import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinQuality;
import com.habitrain.lottery.client.SkinClient;
import com.habitrain.lottery.client.gui.SkinWardrobeScreen;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.NewbieSignSkin;
import com.mike.habitrainskins.client.hat.HatClientState;
import com.mike.habitrainskins.network.HatVisibility;
import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Launches a real Minecraft 1.21.1 client world to verify and capture hat/newbie_sign screenshots. */
public final class NewbieSignSmoke implements ClientModInitializer {
    private static final UUID MODEL_LEFT = new UUID(0, 9201);
    private static final UUID MODEL_CENTER = new UUID(0, 9202);
    private static final UUID MODEL_RIGHT = new UUID(0, 9203);
    private static final UUID DETAIL_HERO = new UUID(0, 9204);
    private static final UUID DETAIL_SIDE = new UUID(0, 9205);

    private final List<String> checks = new ArrayList<>();
    private final List<RemotePlayer> mannequins = new ArrayList<>();
    private int phase, ticks, delay;
    private SkinWardrobeScreen screen;
    private CompletableFuture<Void> work;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.getOverlay() != null || phase < 0) return;
            if (mc.screen instanceof PauseScreen) mc.setScreen(null);
            try {
                tick(mc);
            } catch (Throwable error) {
                HabitrainSkinsMod.LOGGER.error("NEWBIE_SIGN_SMOKE FAIL phase {}", phase, error);
                checks.add("FAIL " + error);
                finish(mc);
            }
        });
    }

    private void tick(Minecraft mc) throws Exception {
        if (++ticks > 2400) throw new AssertionError("timeout phase " + phase);
        keepMannequinsSteady();
        if (delay > 0) {
            delay--;
            return;
        }
        if (work != null) {
            if (!work.isDone()) return;
            work.join();
            work = null;
        }

        switch (phase) {
            case 0 -> {
                if (ticks < 40 || mc.screen == null) return;
                check(HabiSkinApi.fromEntry(NewbieSignSkin.ENTRY).orElseThrow().quality() == SkinQuality.PURPLE,
                        "registered-purple-newbie-sign");
                check(SkinClient.hasModel("hat", "newbie_sign"), "wardrobe-has-newbie-sign-model");
                var baked = SkinClient.bakedModel(NewbieSignSkin.MODEL);
                check(baked != null && !baked.getQuads(null, null, net.minecraft.util.RandomSource.create()).isEmpty(),
                        "baked-nonempty-newbie-sign");
                mc.options.languageCode = "zh_cn";
                mc.getLanguageManager().setSelected("zh_cn");
                mc.reloadResourcePacks();
                mc.options.renderDistance().set(4);
                mc.options.simulationDistance().set(4);
                mc.options.guiScale().set(2);
                mc.options.fov().set(60);
                mc.options.pauseOnLostFocus = false;
                mc.getTutorial().setStep(TutorialSteps.NONE);
                mc.resizeDisplay();
                next(60);
            }
            case 1 -> {
                var rules = new GameRules();
                rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
                rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
                String world = "newbie-sign-smoke-" + System.currentTimeMillis();
                mc.createWorldOpenFlows().createFreshLevel(world,
                        new LevelSettings(world, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                                rules, WorldDataConfiguration.DEFAULT),
                        new WorldOptions(42L, false, false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                                .createWorldDimensions(), new TitleScreen());
                next(0);
            }
            case 2 -> {
                if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
                SRE.isLobby = false;
                SREClient.isInLobby = false;
                SREClientConfig.instance().hideAllHats = false;
                SREClientConfig.instance().showOwnHatOnly = false;
                work = server(mc, () -> {
                    var server = mc.getSingleplayerServer();
                    var level = server.overworld();
                    level.setDayTime(5500L);
                    level.setWeatherParameters(100000, 0, false, false);
                    // Build a clean bright stone & quartz showcase terrace at y=100
                    for (int x = -10; x <= 10; x++) {
                        for (int z = -10; z <= 10; z++) {
                            var block = ((x + z) & 1) == 0 ? Blocks.SMOOTH_STONE : Blocks.POLISHED_ANDESITE;
                            level.setBlockAndUpdate(new BlockPos(x, 100, z), block.defaultBlockState());
                        }
                    }
                    // Subtle wooden rail backdrop far behind mannequins for depth contrast
                    for (int x = -8; x <= 8; x++) {
                        level.setBlockAndUpdate(new BlockPos(x, 101, -9), Blocks.SPRUCE_FENCE.defaultBlockState());
                    }
                    // Half-block viewing step so first-person camera eye height aligns straight with head+sign
                    level.setBlockAndUpdate(new BlockPos(0, 101, 2), Blocks.SMOOTH_STONE_SLAB.defaultBlockState());

                    var player = server.getPlayerList().getPlayer(mc.player.getUUID());
                    player.teleportTo(level, 0.5, 101.5, 2.5, 180.0F, 2.0F);
                    check(HabiSkinPlayerApi.unlock(player, "hat", "newbie_sign").ok(), "unlock-newbie-sign");
                    check(HabiSkinPlayerApi.equip(player, "hat", "newbie_sign").ok(), "equip-newbie-sign");
                    // Sync mannequin virtual hats over the real HatVisibility S2C channel
                    for (UUID id : new UUID[]{MODEL_LEFT, MODEL_CENTER, MODEL_RIGHT, DETAIL_HERO, DETAIL_SIDE}) {
                        ServerPlayNetworking.send(player, new HatVisibility.SyncPayload(id, NewbieSignSkin.ENTRY));
                    }
                });
                next(25);
            }
            case 3 -> {
                if (mc.player.getY() < 100.5 || !NewbieSignSkin.ENTRY.equals(HatClientState.entryOf(mc.player.getUUID()))) {
                    return;
                }
                check(NewbieSignSkin.ENTRY.equals(HatClientState.entryOf(MODEL_CENTER)), "mannequin-hat-synced");
                mc.gui.getChat().clearMessages(true);
                mc.getToasts().clear();
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.FIRST_PERSON);

                // Shot 1: 3-angle lineup (front 3/4, dead-on front, back 3/4)
                clearMannequins(mc);
                spawnMannequin(mc, MODEL_LEFT, "FrontThreeQuarter", -0.85, 101.0, -0.55, -28.0F);
                spawnMannequin(mc, MODEL_CENTER, "FrontView", 0.50, 101.0, -0.80, 0.0F);
                spawnMannequin(mc, MODEL_RIGHT, "BackThreeQuarter", 1.85, 101.0, -0.55, 152.0F);
                orientPlayer(mc, 180.0F, 0.0F);
                next(12);
            }
            case 4 -> {
                orientPlayer(mc, 180.0F, 0.0F);
                shot(mc, "newbie-sign-lineup");

                // Shot 2: Close-up hero pair (close front 3/4 + close side profile)
                clearMannequins(mc);
                spawnMannequin(mc, DETAIL_HERO, "HeroClose", -0.10, 101.0, 0.45, -26.0F);
                spawnMannequin(mc, DETAIL_SIDE, "SideClose", 1.20, 101.0, 0.55, 86.0F);
                orientPlayer(mc, 180.0F, -2.0F);
                next(12);
            }
            case 5 -> {
                orientPlayer(mc, 180.0F, -2.0F);
                shot(mc, "newbie-sign-closeup");

                // Shot 3: Local player third-person front
                clearMannequins(mc);
                work = server(mc, () -> {
                    var server = mc.getSingleplayerServer();
                    var player = server.getPlayerList().getPlayer(mc.player.getUUID());
                    player.teleportTo(server.overworld(), 0.5, 101.0, 0.5, 180.0F, 0.0F);
                });
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                next(15);
            }
            case 6 -> {
                orientPlayer(mc, 180.0F, 0.0F);
                shot(mc, "newbie-sign-third-front");

                // Shot 4: Local player third-person back
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                next(12);
            }
            case 7 -> {
                orientPlayer(mc, 180.0F, 0.0F);
                shot(mc, "newbie-sign-third-back");

                // Shot 5: Real zh_cn wardrobe screen on Hat tab with 新人牌 selected
                mc.options.hideGui = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                screen = new SkinWardrobeScreen(null);
                mc.setScreen(screen);
                mc.getToasts().clear();
                click("帽子", false);
                next(20);
            }
            case 8 -> {
                click("新人牌", true);
                next(25);
            }
            case 9 -> {
                shot(mc, "newbie-sign-wardrobe");
                check(true, "all-5-screenshots-captured");
                finish(mc);
            }
        }
    }

    private void spawnMannequin(Minecraft mc, UUID id, String name, double x, double y, double z, float yaw) {
        var fake = new RemotePlayer(mc.level, new GameProfile(id, name));
        fake.setId(920_000 + mannequins.size());
        fake.moveTo(x, y, z, yaw, 0.0F);
        fake.yRotO = yaw;
        fake.yBodyRot = fake.yBodyRotO = yaw;
        fake.yHeadRot = fake.yHeadRotO = yaw;
        fake.setXRot(0.0F);
        fake.xRotO = 0.0F;
        mc.level.addEntity(fake);
        mannequins.add(fake);
    }

    private void clearMannequins(Minecraft mc) {
        if (mc.level != null) {
            for (RemotePlayer fake : mannequins) {
                mc.level.removeEntity(fake.getId(), net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }
        }
        mannequins.clear();
    }

    private void keepMannequinsSteady() {
        for (RemotePlayer fake : mannequins) {
            float yaw = fake.getYRot();
            fake.yRotO = yaw;
            fake.yBodyRot = fake.yBodyRotO = yaw;
            fake.yHeadRot = fake.yHeadRotO = yaw;
            fake.setXRot(0.0F);
            fake.xRotO = 0.0F;
        }
    }

    private static void orientPlayer(Minecraft mc, float yaw, float pitch) {
        var p = mc.player;
        if (p == null) return;
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.yBodyRot = p.yBodyRotO = yaw;
        p.yHeadRot = p.yHeadRotO = yaw;
        p.setXRot(pitch);
        p.xRotO = pitch;
    }

    private void click(String label, boolean prefix) {
        Button button = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.visible && (prefix ? b.getMessage().getString().startsWith(label)
                        : b.getMessage().getString().equals(label)))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing button " + label));
        check(button.active, "clickable:" + label);
        screen.mouseClicked(button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0, 0);
    }

    private CompletableFuture<Void> server(Minecraft mc, Runnable operation) {
        var result = new CompletableFuture<Void>();
        mc.getSingleplayerServer().execute(() -> {
            try {
                operation.run();
                result.complete(null);
            } catch (Throwable error) {
                result.completeExceptionally(error);
            }
        });
        return result;
    }

    private void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        synchronized (checks) {
            checks.add("PASS " + label);
        }
    }

    private void next(int delayTicks) {
        phase++;
        this.delay = delayTicks;
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(),
                message -> HabitrainSkinsMod.LOGGER.info("NEWBIE_SIGN_CAPTURE {} {}", name, message.getString()));
    }

    private void finish(Minecraft mc) {
        phase = -1;
        try {
            Files.write(mc.gameDirectory.toPath().resolve("newbie-sign-smoke-results.txt"), checks);
        } catch (Exception error) {
            throw new RuntimeException(error);
        }
        HabitrainSkinsMod.LOGGER.info("NEWBIE_SIGN_SMOKE_DONE {}", checks);
        mc.stop();
    }
}
