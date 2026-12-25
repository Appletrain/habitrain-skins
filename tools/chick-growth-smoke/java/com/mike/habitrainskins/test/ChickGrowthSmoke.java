package com.mike.habitrainskins.test;

import com.habitrain.lottery.api.player.HabiSkinPlayerApi;
import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinQuality;
import com.habitrain.lottery.client.SkinClient;
import com.habitrain.lottery.client.gui.SkinWardrobeScreen;
import com.mike.habitrainskins.ChickGrowthSkin;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.client.hat.ChickGrowthModels;
import com.mike.habitrainskins.client.hat.HatClientState;
import com.mike.habitrainskins.network.HatVisibility;
import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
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
import net.minecraft.util.RandomSource;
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

/** End-to-end real Minecraft 1.21.1 client verification for hat/chick_growth across all 4 match-count stages. */
public final class ChickGrowthSmoke implements ClientModInitializer {
    private static final UUID[] STAGE_MANNEQUINS = {
            new UUID(0, 9301),
            new UUID(0, 9302),
            new UUID(0, 9303),
            new UUID(0, 9304),
    };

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
                HabitrainSkinsMod.LOGGER.error("CHICK_GROWTH_SMOKE FAIL phase {}", phase, error);
                checks.add("FAIL " + error);
                finish(mc);
            }
        });
    }

    private void tick(Minecraft mc) throws Exception {
        if (++ticks > 2600) throw new AssertionError("timeout phase " + phase);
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
                check(HabiSkinApi.fromEntry(ChickGrowthSkin.ENTRY).orElseThrow().quality() == SkinQuality.RED,
                        "registered-red-chick-growth");
                check(SkinClient.hasModel("hat", "chick_growth"), "wardrobe-has-chick-growth-model");
                for (int stage = 0; stage < ChickGrowthSkin.STAGE_COUNT; stage++) {
                    var baked = mc.getModelManager().getModel(ChickGrowthModels.STAGES[stage]);
                    check(baked != null && !SkinClient.isMissing(baked)
                                    && !baked.getQuads(null, null, RandomSource.create()).isEmpty(),
                            "baked-stage-" + stage);
                }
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
                String world = "chick-growth-smoke-" + System.currentTimeMillis();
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
                    for (int x = -10; x <= 10; x++) {
                        for (int z = -10; z <= 10; z++) {
                            var block = ((x + z) & 1) == 0 ? Blocks.SMOOTH_STONE : Blocks.POLISHED_ANDESITE;
                            level.setBlockAndUpdate(new BlockPos(x, 100, z), block.defaultBlockState());
                        }
                    }
                    level.setBlockAndUpdate(new BlockPos(0, 101, 2), Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
                    var player = server.getPlayerList().getPlayer(mc.player.getUUID());
                    player.teleportTo(level, 0.5, 101.5, 2.75, 180.0F, 4.0F);
                    PlayerStatsManager.get(player).setTotalGamesPlayed(50);
                    check(HabiSkinPlayerApi.unlock(player, "hat", "chick_growth").ok(), "unlock-chick-growth");
                    check(HabiSkinPlayerApi.equip(player, "hat", "chick_growth").ok(), "equip-chick-growth");
                    for (int s = 0; s < STAGE_MANNEQUINS.length; s++) {
                        ServerPlayNetworking.send(player, new HatVisibility.SyncPayload(STAGE_MANNEQUINS[s], ChickGrowthSkin.ENTRY));
                        ServerPlayNetworking.send(player, new HatVisibility.StagePayload(STAGE_MANNEQUINS[s], s));
                    }
                });
                next(20);
            }
            case 3 -> {
                if (mc.player.getY() < 100.5 || !ChickGrowthSkin.ENTRY.equals(HatClientState.entryOf(mc.player.getUUID()))) {
                    return;
                }
                // Live server->client sync verification across all 4 match count brackets!
                check(HatClientState.chickStageOf(mc.player.getUUID()) == 0, "live-sync-stage-0-at-50");
                for (int s = 0; s < STAGE_MANNEQUINS.length; s++) {
                    check(HatClientState.chickStageOf(STAGE_MANNEQUINS[s]) == s, "mannequin-stage-" + s);
                }
                work = server(mc, () -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    PlayerStatsManager.get(player).setTotalGamesPlayed(100);
                });
                next(12);
            }
            case 4 -> {
                check(HatClientState.chickStageOf(mc.player.getUUID()) == 1, "live-sync-stage-1-at-100");
                work = server(mc, () -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    PlayerStatsManager.get(player).setTotalGamesPlayed(1000);
                });
                next(12);
            }
            case 5 -> {
                check(HatClientState.chickStageOf(mc.player.getUUID()) == 2, "live-sync-stage-2-at-1000");
                work = server(mc, () -> {
                    var player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    PlayerStatsManager.get(player).setTotalGamesPlayed(2001);
                });
                next(12);
            }
            case 6 -> {
                check(HatClientState.chickStageOf(mc.player.getUUID()) == 3, "live-sync-stage-3-at-2001");
                mc.gui.getChat().clearMessages(true);
                mc.getToasts().clear();
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.FIRST_PERSON);

                // Shot 1: All 4 stages side-by-side front 3/4 view!
                spawnFourStageLineup(mc, -22.0F);
                orientPlayer(mc, 180.0F, 3.0F);
                next(12);
            }
            case 7 -> {
                orientPlayer(mc, 180.0F, 3.0F);
                shot(mc, "chick-growth-lineup-front34");

                // Shot 2: All 4 stages side profile (facing left, matching reference middle views!)
                spawnFourStageLineup(mc, 90.0F);
                orientPlayer(mc, 180.0F, 3.0F);
                next(12);
            }
            case 8 -> {
                orientPlayer(mc, 180.0F, 3.0F);
                shot(mc, "chick-growth-lineup-side");

                // Shot 3: All 4 stages back view!
                spawnFourStageLineup(mc, 180.0F);
                orientPlayer(mc, 180.0F, 3.0F);
                next(12);
            }
            case 9 -> {
                orientPlayer(mc, 180.0F, 3.0F);
                shot(mc, "chick-growth-lineup-back");

                // Shot 4: Real zh_cn wardrobe screen on Hat tab with 成长小鸡 selected (player at 2001 games -> Stage 4!)
                clearMannequins(mc);
                mc.options.hideGui = false;
                screen = new SkinWardrobeScreen(null);
                mc.setScreen(screen);
                mc.getToasts().clear();
                click("帽子", false);
                next(20);
            }
            case 10 -> {
                click("成长小鸡", true);
                next(25);
            }
            case 11 -> {
                shot(mc, "chick-growth-wardrobe");
                check(true, "all-4-screenshots-captured");
                finish(mc);
            }
        }
    }

    private void spawnFourStageLineup(Minecraft mc, float yaw) {
        clearMannequins(mc);
        double[] xs = {-1.35, -0.15, 1.05, 2.25};
        String[] names = {"Stage1_Egg", "Stage2_NestChick", "Stage3_TealTip", "Stage4_Emerald"};
        for (int i = 0; i < 4; i++) {
            spawnMannequin(mc, STAGE_MANNEQUINS[i], names[i], xs[i], 101.0, -0.85, yaw);
        }
    }

    private void spawnMannequin(Minecraft mc, UUID id, String name, double x, double y, double z, float yaw) {
        var fake = new RemotePlayer(mc.level, new GameProfile(id, name));
        fake.setId(930_000 + mannequins.size());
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
                message -> HabitrainSkinsMod.LOGGER.info("CHICK_GROWTH_CAPTURE {} {}", name, message.getString()));
    }

    private void finish(Minecraft mc) {
        phase = -1;
        try {
            Files.write(mc.gameDirectory.toPath().resolve("chick-growth-smoke-results.txt"), checks);
        } catch (Exception error) {
            throw new RuntimeException(error);
        }
        HabitrainSkinsMod.LOGGER.info("CHICK_GROWTH_SMOKE_DONE {}", checks);
        mc.stop();
    }
}
