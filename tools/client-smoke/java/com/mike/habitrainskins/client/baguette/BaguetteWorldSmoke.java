package com.mike.habitrainskins.client.baguette;

import com.habitrain.lottery.api.skin.SkinItems;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.effect.BaguetteEffects;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.particle.Particle;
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
import java.lang.reflect.Field;

/** Disposable flat world: real client collision and actual first/third person emission. */
public final class BaguetteWorldSmoke {
    private static boolean started;
    private static boolean requested;
    private static boolean prepared;
    private static int ticks;
    private static Particle[] probes;
    private static int initialHandCount;
    private BaguetteWorldSmoke() { }

    public static void register() { ClientTickEvents.END_CLIENT_TICK.register(BaguetteWorldSmoke::tick); }
    public static void start(Minecraft client) {
        requested = true;
    }
    private static void createWorld(Minecraft client) {
        started = true;
        client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        client.createWorldOpenFlows().createFreshLevel("baguette-test-"+System.currentTimeMillis(),
                new LevelSettings("Baguette collision test", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                        true, rules, WorldDataConfiguration.DEFAULT), new WorldOptions(3491L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                        .createWorldDimensions(), client.screen);
    }

    private static void tick(Minecraft client) {
        if (requested && !started) { createWorld(client); return; }
        if (!started || client.level == null || client.player == null || client.getSingleplayerServer() == null) return;
        if (!prepared) {
            prepared = true;
            client.getSingleplayerServer().execute(() -> {
                var server = client.getSingleplayerServer();
                var level = server.overworld();
                for (int x = -4; x <= 5; x++) for (int z = -4; z <= 4; z++)
                    level.setBlockAndUpdate(new BlockPos(x, 100, z), Blocks.SMOOTH_STONE.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(2, 101, 0), Blocks.OAK_SLAB.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(3, 101, 0), Blocks.OAK_STAIRS.defaultBlockState());
                var player = server.getPlayerList().getPlayers().getFirst();
                player.teleportTo(level, .5, 101, 2.5, 180, 22);
                com.habitrain.lottery.api.player.HabiSkinPlayerApi.unlock(player, "bat", "baguette");
                com.habitrain.lottery.api.player.HabiSkinPlayerApi.equip(player, "bat", "baguette");
                player.getInventory().setItem(player.getInventory().selected, SkinItems.styled("bat", "baguette"));
                player.getInventory().setChanged();
            });
            client.options.renderDistance().set(4);
            client.options.simulationDistance().set(4);
            return;
        }
        if (client.player.getY() < 100 || client.screen != null || client.getOverlay() != null) return;
        ticks++;
        try {
            if (ticks == 30) client.gui.getChat().clearMessages(true);
            if (ticks == 40) {
                probes = new Particle[3];
                double[] x = {.5, 2.5, 3.5};
                for (int i = 0; i < 3; i++) probes[i] = client.particleEngine.createParticle(
                        BaguetteEffects.CRUMB, x[i], 103.0, .5, 0, 0, 0);
                for (Particle particle : probes) if (particle == null) throw new AssertionError("No crumb factory");
            }
            if (ticks == 65) {
                double[] expected = {101.006, 101.506, 102.006};
                for (int i = 0; i < 3; i++) {
                    double y = field(Particle.class, "y").getDouble(probes[i]);
                    if (!field(BreadCrumbParticle.class, "settled").getBoolean(probes[i])
                            || Math.abs(expected[i]-y) > .04)
                        throw new AssertionError("Crumb did not settle on shape " + i + ": " + y);
                }
                HabitrainSkinsMod.LOGGER.info("BAGUETTE_COLLISION_OK: floor, bottom slab and stair top");
                var particles = (java.util.Collection<?>)field(BaguetteClient.class, "PARTICLES").get(null);
                initialHandCount = particles.size();
                var anchors = (java.util.Map<?, ?>)field(BaguetteClient.class, "ANCHORS").get(null);
                if (anchors.isEmpty() || initialHandCount <= 3) throw new AssertionError("No first-person hand shedding");
                Screenshot.grab(client.gameDirectory, "baguette-hand.png", client.getMainRenderTarget(), message -> {});
                HabitrainSkinsMod.LOGGER.info("BAGUETTE_FIRST_PERSON_OK: real hand transform emits world crumbs");
                client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            }
            if (ticks == 120) {
                for (Particle particle : probes) if (particle.isAlive()) throw new AssertionError("Ground crumb did not expire");
                var anchors = (java.util.Map<?, ?>)field(BaguetteClient.class, "ANCHORS").get(null);
                if (anchors.isEmpty()) throw new AssertionError("No third-person hand anchor");
                Screenshot.grab(client.gameDirectory, "baguette-third-person.png", client.getMainRenderTarget(), message -> {});
                HabitrainSkinsMod.LOGGER.info("BAGUETTE_WORLD_OK: hand emission in both views and settled-crumb expiry");
                client.stop();
            }
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name); field.setAccessible(true); return field;
    }
}
