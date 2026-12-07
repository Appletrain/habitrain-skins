package com.mike.habitrainskins.client.claw;

import com.habitrain.lottery.api.skin.SkinItems;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Test-only slow-motion review: the server runs at 2 ticks/s, the client keeps
 * interpolating every frame, and a frame is captured every 100 ms. The camera shows
 * the real first-person claw plus two synchronised world models (side and front).
 * Script: draw, ordinary swing, charge held long enough to strain, charged release.
 */
final class ClawMotionReview {
    static final int START = 40;
    static final int SWING = 32, CHARGE = 58, RELEASE = 88;
    private static final int END = START + 118;
    private static final long FRAME_NANOS = 100_000_000L;
    private static final List<RemotePlayer> FAKES = new ArrayList<>();
    private static final List<String> LOG = new ArrayList<>();
    private static boolean recording;
    private static long lastCapture;
    private static int frame, scriptTick;

    private ClawMotionReview() { }

    static boolean enabled() { return Boolean.getBoolean("habitrain.skins.clawReview"); }

    static void register() {
        WorldRenderEvents.END.register(context -> {
            if (!recording) return;
            long now = System.nanoTime();
            if (now - lastCapture < FRAME_NANOS) return;
            lastCapture = now;
            Minecraft client = Minecraft.getInstance();
            float partial = client.getTimer().getGameTimeDeltaPartialTick(false);
            String name = String.format("claw-review-%04d.png", frame++);
            LOG.add(String.format("%s,%d,%.3f,%s", name, scriptTick, partial, phase(scriptTick)));
            Screenshot.grab(client.gameDirectory, name, client.getMainRenderTarget(), message -> {});
        });
    }

    private static String phase(int tick) {
        if (tick < SWING) return "draw";
        if (tick < CHARGE) return "swing";
        if (tick < RELEASE) return "charge";
        return "release";
    }

    static void tick(Minecraft client, int ticks) {
        scriptTick = ticks - START;
        var player = client.player;
        client.options.hideGui = true;
        if (ticks == 5) spawnFakes(client);
        if (ticks == 20) command(client, "tick rate 2");
        for (RemotePlayer fake : FAKES) {
            float yaw = fake.getYRot();
            fake.yRotO = yaw; fake.yBodyRot = fake.yBodyRotO = yaw; fake.yHeadRot = fake.yHeadRotO = yaw;
            fake.setXRot(0); fake.xRotO = 0;
        }
        if (ticks == START - 1) recording = true;
        if (ticks == START) {
            // Client and server together, so all three timelines begin on the same tick.
            player.setItemInHand(InteractionHand.MAIN_HAND, SkinItems.styled("knife", "emerald_claw"));
            var server = client.getSingleplayerServer();
            server.execute(() -> server.getPlayerList().getPlayers().getFirst()
                    .setItemInHand(InteractionHand.MAIN_HAND, SkinItems.styled("knife", "emerald_claw")));
            for (RemotePlayer fake : FAKES)
                fake.setItemInHand(InteractionHand.MAIN_HAND, SkinItems.styled("knife", "emerald_claw"));
        }
        if (ticks == START + SWING) {
            player.swing(InteractionHand.MAIN_HAND);
            FAKES.forEach(fake -> fake.swing(InteractionHand.MAIN_HAND));
        }
        if (ticks == START + CHARGE) use(client, true);
        if (ticks == START + RELEASE) use(client, false);
        if (ticks == END) {
            recording = false;
            command(client, "tick rate 20");
            try {
                Files.write(Path.of(client.gameDirectory.getPath(), "screenshots", "claw-review.csv"), LOG);
            } catch (IOException e) { throw new AssertionError(e); }
            HabitrainSkinsMod.LOGGER.info("CLAW_REVIEW_OK: {} frames", frame);
        }
        if (ticks == END + 20) client.stop();
    }

    private static void spawnFakes(Minecraft client) {
        // Side view: faces east so its right (knife) arm is toward the camera.
        FAKES.add(fake(client, "ClawSide", -1.7, -2.6, -90));
        // Front view: faces the camera.
        FAKES.add(fake(client, "ClawFront", -.2, -3.6, 0));
    }

    private static RemotePlayer fake(Minecraft client, String name, double x, double z, float yaw) {
        RemotePlayer fake = new RemotePlayer(client.level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
        fake.setId(910_000 + FAKES.size());
        fake.moveTo(x, 101, z, yaw, 0);
        fake.setYHeadRot(yaw);
        client.level.addEntity(fake);
        return fake;
    }

    private static void use(Minecraft client, boolean start) {
        var player = client.player;
        client.options.keyUse.setDown(start);
        if (start) client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
        else client.gameMode.releaseUsingItem(player);
        for (RemotePlayer fake : FAKES) {
            try {
                var flag = LivingEntity.class.getDeclaredMethod("setLivingEntityFlag", int.class, boolean.class);
                flag.setAccessible(true);
                flag.invoke(fake, 1, start);
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        }
    }

    private static void command(Minecraft client, String command) {
        var server = client.getSingleplayerServer();
        server.execute(() -> server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), command));
    }
}
