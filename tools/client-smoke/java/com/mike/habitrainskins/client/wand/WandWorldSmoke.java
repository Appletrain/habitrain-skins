package com.mike.habitrainskins.client.wand;

import com.habitrain.lottery.api.skin.SkinItems;
import com.mike.habitrainskins.AstralWandSkin;
import com.mike.habitrainskins.HabitrainSkinsMod;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Disposable world, real player model/Animator/item pipeline in both camera modes. */
public final class WandWorldSmoke {
    private static boolean requested, started, prepared;
    private static int ticks, waiting;
    private WandWorldSmoke() { }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(WandWorldSmoke::tick);
        WandMotionReview.register();
    }

    private static boolean review() { return Boolean.getBoolean("habitrain.skins.wandReview"); }
    public static void start() { requested = true; }

    private static void tick(Minecraft client) {
        if (requested && !started) {
            started = true;
            GameRules rules = new GameRules();
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            client.options.setCameraType(CameraType.FIRST_PERSON);
            client.options.pauseOnLostFocus = false;
            client.options.renderDistance().set(4);
            client.options.simulationDistance().set(4);
            client.createWorldOpenFlows().createFreshLevel("wand-test-" + System.currentTimeMillis(),
                    new LevelSettings("Wand melee animation test", GameType.CREATIVE, false,
                            Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(3491L, false, false),
                    registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                            .getOrThrow(WorldPresets.FLAT).createWorldDimensions(), client.screen);
            return;
        }
        if (!started || client.level == null || client.player == null || client.getSingleplayerServer() == null) return;
        if (!prepared) {
            prepared = true;
            client.getSingleplayerServer().execute(() -> {
                var server = client.getSingleplayerServer();
                var level = server.overworld();
                level.setDayTime(6000);
                for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++)
                    level.setBlockAndUpdate(new BlockPos(x, 100, z), Blocks.SMOOTH_STONE.defaultBlockState());
                var player = server.getPlayerList().getPlayers().getFirst();
                player.teleportTo(level, .5, 101, .5, 180, 0);
                com.habitrain.lottery.api.player.HabiSkinPlayerApi.unlock(player, "knife", "astral_wand");
                com.habitrain.lottery.api.player.HabiSkinPlayerApi.equip(player, "knife", "astral_wand");
                if (!review()) player.setItemInHand(InteractionHand.MAIN_HAND, SkinItems.styled("knife", "astral_wand"));
            });
            return;
        }
        if (client.screen instanceof net.minecraft.client.gui.screens.PauseScreen) client.setScreen(null);
        if (client.player.getY() < 100 || client.screen != null || client.getOverlay() != null) {
            if (++waiting > 600) throw new AssertionError("Wand smoke stalled: y=" + client.player.getY()
                    + ", screen=" + client.screen + ", overlay=" + client.getOverlay());
            return;
        }
        ticks++;
        var player = client.player;
        player.setYRot(180); player.yRotO = 180;
        player.setXRot(0); player.xRotO = 0;
        player.yBodyRot = player.yBodyRotO = player.yHeadRot = player.yHeadRotO = 180;
        if (review()) {
            io.wifi.starrailexpress.client.SREClient.isInLobby = true;
            client.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            client.getToasts().clear();
            WandMotionReview.tick(client, ticks);
            return;
        }
        if (ticks == 30) client.gui.getChat().clearMessages(true);
        if (ticks == 45) capture(client, "right-ready-first");
        if (ticks == 50 || ticks == 130 || ticks == 205) {
            client.options.keyUse.setDown(true);
            player.startUsingItem(InteractionHand.MAIN_HAND);
        }
        if (ticks == 58) capture(client, "right-charge-first");
        if (ticks == 60 || ticks == 140 || ticks == 215) {
            client.options.keyUse.setDown(false);
            player.stopUsingItem();
        }
        if (ticks == 63) capture(client, "right-strike-first");
        if (ticks == 105) client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if (ticks == 125) {
            capture(client, "right-ready-third");
            var pose = AstralWandAnimation.pose(player, InteractionHand.MAIN_HAND, 1);
            if (pose.equip() != 1 || WandMotionReview.timeline(player).clip() != WandTimeline.Clip.IDLE)
                throw new AssertionError("Wand did not recover");
            if (!AstralWandSkin.matches(player.getMainHandItem())) throw new AssertionError("Missing equipped wand");
        }
        if (ticks == 138) capture(client, "right-charge-third");
        if (ticks == 143) capture(client, "right-strike-third");
        if (ticks == 180) player.setMainArm(HumanoidArm.LEFT);
        if (ticks == 200) capture(client, "left-ready-third");
        if (ticks == 213) capture(client, "left-charge-third");
        if (ticks == 218) capture(client, "left-strike-third");
        if (ticks == 250) client.options.setCameraType(CameraType.FIRST_PERSON);
        if (ticks == 270) capture(client, "left-ready-first");
        if (ticks == 280) {
            client.options.keyUse.setDown(true);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
            player.startUsingItem(InteractionHand.OFF_HAND);
        }
        if (ticks == 295) capture(client, "occupied-offhand");
        if (ticks == 300) {
            client.options.keyUse.setDown(false);
            player.stopUsingItem();
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.swing(InteractionHand.MAIN_HAND);
        }
        if (ticks == 303) {
            if (WandMotionReview.timeline(player).clip() != WandTimeline.Clip.SWEEP)
                throw new AssertionError("Ordinary swing did not drive the sweep");
        }
        if (ticks == 330) {
            if (WandMotionReview.timeline(player).clip() != WandTimeline.Clip.IDLE)
                throw new AssertionError("Ordinary swing did not recover");
            HabitrainSkinsMod.LOGGER.info("ASTRAL_MELEE_WORLD_OK: both hands/views, charge/smash, occupied offhand, ordinary sweep/recovery");
            client.setScreen(new WandRenderSmokeScreen());
        }
    }

    private static void capture(Minecraft client, String name) {
        var pose = AstralWandAnimation.pose(client.player, InteractionHand.MAIN_HAND, 1);
        if (name.contains("charge") && pose.charge() < .9f) throw new AssertionError("Did not charge: " + pose);
        if (name.contains("strike") && (WandMotionReview.timeline(client.player).clip() != WandTimeline.Clip.SMASH
                || pose.burst() < .3f))
            throw new AssertionError("Did not strike and burst: " + pose);
        Screenshot.grab(client.gameDirectory, "wand-" + name + ".png", client.getMainRenderTarget(), message -> {});
        HabitrainSkinsMod.LOGGER.info("ASTRAL_MELEE_CAPTURE: {}", name);
    }
}
