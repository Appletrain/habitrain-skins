package com.mike.habitrainskins.client.claw;

import com.habitrain.lottery.api.skin.SkinItems;
import com.mike.habitrainskins.EmeraldClawSkin;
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
public final class ClawWorldSmoke {
    private static boolean requested, started, prepared;
    private static java.util.concurrent.CompletableFuture<Void> hitCheck;
    private static int ticks, waiting;
    private static final int CYCLE_TICKS = 40 + ClawTimeline.ATTACK_TICKS + 7;
    private ClawWorldSmoke() { }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ClawWorldSmoke::tick);
        ClawMotionReview.register();
    }
    public static void start() { requested = true; }

    private static void tick(Minecraft client) {
        if (requested && !started) {
            started = true;
            GameRules rules = new GameRules();
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            client.options.setCameraType(CameraType.FIRST_PERSON);
            client.options.pauseOnLostFocus = false;
            client.options.renderDistance().set(4);
            client.options.simulationDistance().set(5);
            client.createWorldOpenFlows().createFreshLevel("claw-test-" + System.currentTimeMillis(),
                    new LevelSettings("Claw melee animation test", GameType.CREATIVE, false,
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
                com.habitrain.lottery.api.player.HabiSkinPlayerApi.unlock(player, "knife", "emerald_claw");
                com.habitrain.lottery.api.player.HabiSkinPlayerApi.equip(player, "knife", "emerald_claw");
                if (!ClawMotionReview.enabled())
                    player.setItemInHand(InteractionHand.MAIN_HAND, SkinItems.styled("knife", "emerald_claw"));
            });
            return;
        }
        if (client.screen instanceof net.minecraft.client.gui.screens.PauseScreen) client.setScreen(null);
        if (client.player.getY() < 100 || client.screen != null || client.getOverlay() != null) {
            if (++waiting > 600) throw new AssertionError("Claw smoke stalled: y=" + client.player.getY()
                    + ", screen=" + client.screen + ", overlay=" + client.getOverlay());
            return;
        }
        if (hitCheck != null && hitCheck.isDone()) {
            hitCheck.join();
            client.setScreen(new ClawRenderSmokeScreen());
            hitCheck=null;
        }
        ticks++;
        var player = client.player;
        player.setYRot(180); player.yRotO = 180;
        player.setXRot(0); player.xRotO = 0;
        player.yBodyRot = player.yBodyRotO = player.yHeadRot = player.yHeadRotO = 180;
        // Keep this disposable visual test free of the lobby text obscuring the hands.
        io.wifi.starrailexpress.client.SREClient.isInLobby = true;
        client.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
        client.getToasts().clear();
        client.gui.getChat().clearMessages(true);
        if (Boolean.getBoolean("habitrain.skins.clawStability")) {
            reviewStability(client);
            return;
        }
        if (ClawMotionReview.enabled()) {
            ClawMotionReview.tick(client, ticks);
            return;
        }
        if (Boolean.getBoolean("habitrain.skins.clawAttackReview")) {
            reviewAttackFrames(client);
            return;
        }
        if (Boolean.getBoolean("habitrain.skins.clawPoseReview")) {
            reviewPoses(client);
            return;
        }
        if (Boolean.getBoolean("habitrain.skins.clawFraming")) {
            calibrateFraming(client);
            return;
        }
        client.gui.getChat().clearMessages(true);
        int cycle = (ticks - 1) / CYCLE_TICKS;
        int phase = (ticks - 1) % CYCLE_TICKS;
        if (cycle < 4) {
            boolean left = cycle >= 2;
            boolean first = cycle % 2 == 0;
            String view = (left ? "left" : "right") + "-" + (first ? "first" : "third");
            if (cycle == 0 && Boolean.getBoolean("habitrain.skins.clawQuick")
                    && ((phase >= 112 && phase <= 119) || (phase >= 136 && phase <= 144))) {
                player.setXRot(55);
                player.xRotO = 55;
            }
            if (phase == 0) {
                player.setMainArm(left ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
                client.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
                if (cycle == 0) player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
            if (phase == 1 && cycle == 0)
                player.setItemInHand(InteractionHand.MAIN_HAND, SkinItems.styled("knife", "emerald_claw"));
            if (phase == 2 && cycle == 0 && Boolean.getBoolean("habitrain.skins.clawQuick")
                    && net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("firstperson"))
                setFirstPersonEnabled(true);
            if (cycle == 0 && phase >= 1 && phase <= 28)
                capture(client, String.format("draw-motion-%03d", phase - 1));
            if (phase == 7 && cycle == 0) capture(client, view + "-draw-lift");
            if (phase == 14 && cycle == 0) capture(client, view + "-draw-catch");
            if (phase == 28) capture(client, view + "-ready");
            if (phase == 29 && cycle == 0 && Boolean.getBoolean("habitrain.skins.clawQuick")) {
                player.yBodyRot = player.yBodyRotO = 150;
                capture(client, view + "-body-yaw-150");
            }
            if (phase == 30) {
                client.options.keyUse.setDown(true);
                client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            }
            if (phase == 38) capture(client, view + "-charge");
            if (phase == 40) {
                client.options.keyUse.setDown(false);
                client.gameMode.releaseUsingItem(player);
            }
            if (phase == 46) capture(client, view + "-strike");
            if (phase == 53) capture(client, view + "-recoil");
            if (phase == 40 + ClawTimeline.INSPECT_START + 6) capture(client, view + "-inspection-lift");
            if (phase == 40 + ClawTimeline.INSPECT_START + 13) capture(client, view + "-ring-catch");
            if (phase == 44 + ClawTimeline.INSPECT_HOLD_START || phase == 110 || phase == 145) {
                if (ClawAnimation.state(player, InteractionHand.MAIN_HAND, 1).inspectHold() < .99f)
                    throw new AssertionError("Inspection did not hold the blade: cycle=" + cycle
                            + ", phase=" + phase + ", using=" + player.isUsingItem()
                            + ", pose=" + ClawAnimation.state(player, InteractionHand.MAIN_HAND, 1));
                capture(client, view + "-inspect-" + phase);
            }
            if (phase == 125 && cycle == 0 && Boolean.getBoolean("habitrain.skins.clawQuick")
                    && net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("firstperson"))
                setFirstPersonEnabled(false);
            if (phase == 140 && cycle == 0 && Boolean.getBoolean("habitrain.skins.clawQuick"))
                capture(client, view + "-firstperson-disabled");
            if ((phase == 116 || phase == 141) && cycle == 0 && Boolean.getBoolean("habitrain.skins.clawQuick"))
                capture(client, view + (phase == 116 ? "-down-enabled" : "-down-disabled"));
            if (phase == 42 + ClawTimeline.ATTACK_TICKS) {
                if (!ClawAnimation.state(player, InteractionHand.MAIN_HAND, 1).equals(ClawTimeline.Pose.IDLE))
                    throw new AssertionError("Claw did not return to reverse guard");
                capture(client, view + "-recovered");
            }
            // Actual first-person frames for a reviewable motion preview.
            if (cycle == 0 && phase >= 40 && phase <= 42 + ClawTimeline.ATTACK_TICKS)
                capture(client, String.format("motion-%03d", phase - 40));
        }
        if (Boolean.getBoolean("habitrain.skins.clawQuick") && ticks >= CYCLE_TICKS - 2) {
            client.stop();
            return;
        }
        int followup = ticks - 4 * CYCLE_TICKS;
        if (followup == 5) {
            client.options.setCameraType(CameraType.FIRST_PERSON);
            player.setMainArm(HumanoidArm.RIGHT);
            player.swing(InteractionHand.MAIN_HAND);
        }
        if (followup == 60) {
            if (ClawAnimation.state(player, InteractionHand.MAIN_HAND, 1).inspectHold() < .99f)
                throw new AssertionError("Ordinary swing did not enter inspection");
            player.swing(InteractionHand.MAIN_HAND);
        }
        if (followup == 66 && ClawAnimation.state(player, InteractionHand.MAIN_HAND, 1).slash() < .5f)
            throw new AssertionError("New swing was blocked by the inspection");
        if (followup == 75) {
            client.options.keyUse.setDown(true);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
            player.startUsingItem(InteractionHand.OFF_HAND);
        }
        if (followup == 85) capture(client, "occupied-offhand");
        if (followup == 90) {
            client.options.keyUse.setDown(false);
            player.stopUsingItem();
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }
        if (followup == 230) {
            if (!ClawAnimation.state(player, InteractionHand.MAIN_HAND, 1).equals(ClawTimeline.Pose.IDLE))
                throw new AssertionError("Interrupted attack did not recover");
            HabitrainSkinsMod.LOGGER.info("CLAW_MELEE_WORLD_OK: video-timed draw, upward cut, ring catch, held inspection, both hands/views, reattack, occupied offhand");
            verifyHits(client);
        }
    }

    private static void reviewStability(Minecraft client) {
        if (ticks < 40) return;
        if (ticks == 40) verifyViewYaw(client);
        int sample = (ticks - 40) / 10;
        if (sample < 18) {
            boolean left = sample >= 9;
            int local = sample % 9;
            client.player.setMainArm(left ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
            client.player.yBodyRot = client.player.yBodyRotO = new float[]{180, 150, 210}[local % 3];
            client.player.setXRot(new float[]{0, 55, -35}[local / 3]);
            client.player.xRotO = client.player.getXRot();
            if ((ticks - 40) % 10 == 8) capture(client, "stable-" + sample);
            return;
        }
        client.player.setMainArm(HumanoidArm.RIGHT);
        int phase = ticks - 220;
        if (phase == 0) {
            client.options.keyUse.setDown(true);
            client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
        }
        if (phase == 30 || phase == 60 || phase == 120) {
            if (!client.player.isUsingItem()) throw new AssertionError("Long charge was interrupted");
            capture(client, "stable-charge-" + phase);
        }
        if (phase >= 10 && phase < 160) {
            var pose = ClawAnimation.state(client.player, InteractionHand.MAIN_HAND, 1);
            if (phase % 10 == 0) HabitrainSkinsMod.LOGGER.info("CLAW_CHARGE_STATE: phase={}, using={}, charge={}, slash={}, inspect={}, knife={}",
                    phase, client.player.isUsingItem(), pose.charge(), pose.slash(), pose.inspectHold(), pose.frame().knife());
            if (pose.slash() > .001f || pose.inspectHold() > .001f)
                throw new AssertionError("Held use unexpectedly started an attack at phase " + phase + ": " + pose);
        }
        if (phase == 160) {
            client.options.keyUse.setDown(false);
            client.gameMode.releaseUsingItem(client.player);
        }
        if (phase == 163) capture(client, "stable-release");
        if (phase == 190) {
            HabitrainSkinsMod.LOGGER.info("CLAW_STABILITY_WORLD_OK: camera yaw locked in both hands, third person and other items retain body yaw, long charge and release");
            client.stop();
        }
    }

    /** Invoke the transformed renderer, so a missing or mis-targeted mixin fails this check. */
    private static void verifyViewYaw(Minecraft client) {
        var player = client.player;
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        boolean previous = dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode.isFirstPersonPass();
        try {
            var method = net.minecraft.client.renderer.entity.player.PlayerRenderer.class.getDeclaredMethod(
                    "setupRotations", net.minecraft.client.player.AbstractClientPlayer.class,
                    com.mojang.blaze3d.vertex.PoseStack.class, float.class, float.class, float.class, float.class);
            method.setAccessible(true);
            var renderer = client.getEntityRenderDispatcher().getRenderer(player);
            for (int scenario = 0; scenario < 4; scenario++) {
                boolean first = scenario != 2;
                player.setItemInHand(InteractionHand.MAIN_HAND, scenario < 3 ? main : ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, scenario == 1 ? main : ItemStack.EMPTY);
                if (scenario == 1) player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode.setFirstPersonPass(first);
                org.joml.Matrix4f baseline = null;
                for (float bodyYaw : new float[]{180, 150, 210}) {
                    var poses = new com.mojang.blaze3d.vertex.PoseStack();
                    method.invoke(renderer, player, poses, 0f, bodyYaw, 1f, 1f);
                    var matrix = new org.joml.Matrix4f(poses.last().pose());
                    if (baseline == null) baseline = matrix;
                    else if (baseline.equals(matrix, 1e-5f) != (scenario < 2))
                        throw new AssertionError("Incorrect first-person root yaw, scenario " + scenario);
                }
            }
            HabitrainSkinsMod.LOGGER.info("CLAW_VIEW_YAW_OK: actual transformed PlayerRenderer passed all four scenarios");
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot verify claw camera root", failure);
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, main);
            player.setItemInHand(InteractionHand.OFF_HAND, off);
            dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode.setFirstPersonPass(previous);
        }
    }

    private static void verifyHits(Minecraft client) {
        hitCheck=new java.util.concurrent.CompletableFuture<>();
        client.options.setCameraType(CameraType.FIRST_PERSON);
        client.getSingleplayerServer().execute(() -> {
            try {
                var level=client.getSingleplayerServer().overworld();
                var player=client.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                player.setItemInHand(InteractionHand.MAIN_HAND,SkinItems.styled("knife","emerald_claw"));
                var field=com.mike.habitrainskins.effect.EmeraldClawHit.class.getDeclaredField("RECENT");
                field.setAccessible(true);
                var hits=(java.util.Map<?,?>)field.get(null);
                for(int i=0;i<3;i++) {
                    var cow=net.minecraft.world.entity.EntityType.COW.create(level);
                    cow.setPos(.5+i,101,-2);
                    cow.setNoAi(true);
                    level.addFreshEntity(cow);
                    var source=i==1?level.damageSources().indirectMagic(cow,player):level.damageSources().playerAttack(player);
                    cow.hurt(source,i==2?1000:2);
                    boolean recorded=hits.containsKey(cow.getUUID());
                    if(recorded!=(i!=1))throw new AssertionError("Incorrect hit effect, case "+i);
                }
                HabitrainSkinsMod.LOGGER.info("CLAW_HIT_WORLD_OK: actual nonlethal/lethal melee events; indirect damage excluded");
                hitCheck.complete(null);
            }catch(Throwable e){hitCheck.completeExceptionally(e);}
        });
    }

    /** Hold each pose across several renders so screenshots cannot read a previous tick's frame. */
    private static void reviewAttackFrames(Minecraft client) {
        if (ticks < 30) return;
        int sample = (ticks - 30) / 8;
        if (sample >= 86) { client.stop(); return; }
        boolean left = sample >= 43;
        int frame = sample % 43;
        client.player.setMainArm(left ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
        // Match all 30 fps source frames using the production tick interpolation.
        float age = frame * 20f / 30;
        ClawTimeline timeline = new ClawTimeline();
        for (int i = 0; i < ClawTimeline.DRAW_TICKS + 2; i++) timeline.tick(false, false, 0);
        timeline.tick(false, true, 0);
        int wholeTicks = (int) Math.ceil(age);
        for (int i = 0; i < wholeTicks; i++) timeline.tick(false, false, 0);
        holdPose(timeline.pose(1 + age - wholeTicks));
        if ((ticks - 30) % 8 == 6) capture(client,
                String.format(left ? "attack-reference-left-%03d" : "attack-reference-%03d", frame));
    }

    /** Hold each pose across several renders so screenshots cannot read a previous tick's frame. */
    private static void reviewPoses(Minecraft client) {
        if (ticks < 30) return;
        int sample = (ticks - 30) / 12;
        if (sample >= 13) { client.stop(); return; }
        float age = sample < 5 ? -1 : new float[]{2, 5, 8, 13, 16, 22, 40, 80}[sample - 5];
        var f = ClawKeyframes.sample(-1, age, 0);
        if (sample < 5) f = new ClawKeyframes.Frame(f.knife(), f.support(),
                new float[]{-90, -55, -10, 35, 80}[sample], 0, 0, f.body());
        boolean inspect = age >= 40;
        var pose = new ClawTimeline.Pose(1, 0, 0, 0, 0, 0, 0, 0,
                0, inspect ? 1 : 0, 0, inspect ? 1 : 0, f);
        holdPose(pose);
        if ((ticks - 30) % 12 == 10) capture(client, "pose-review-" + sample);
    }

    private static void holdPose(ClawTimeline.Pose pose) {
        try {
            var states = ClawAnimation.class.getDeclaredField("STATES");
            states.setAccessible(true);
            for (Object state : ((java.util.Map<?, ?>) states.get(null)).values()) {
                var from = ClawTimeline.class.getDeclaredField("transitionFrom");
                var duration = ClawTimeline.class.getDeclaredField("transitionDuration");
                var transitionAge = ClawTimeline.class.getDeclaredField("transitionAge");
                from.setAccessible(true); duration.setAccessible(true); transitionAge.setAccessible(true);
                from.set(state, pose); duration.setFloat(state, Float.MAX_VALUE); transitionAge.setInt(state, 0);
            }
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    /** Test-only camera framing sweep; never bundled in the release jar. */
    private static void calibrateFraming(Minecraft client) {
        if (ticks < 20) return;
        int sample = (ticks - 20) / 10;
        if (sample >= 12) { client.stop(); return; }
        float rx = new float[]{-5, 55, -55}[sample / 4];
        float rz = new float[]{-20, -60, -100, -140}[sample % 4];
        for (String suffix : new String[]{"", "_in_hand"}) {
            var model = client.getModelManager().getModel(net.minecraft.resources.ResourceLocation
                    .fromNamespaceAndPath("habitrain_skins", "item/skins/knife/emerald_claw" + suffix));
            var display = model.getTransforms().getTransform(net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
            display.rotation.set(rx, -28, rz);
            var offset = new org.joml.Vector3f(ClawRenderer.FIST_X/16-.5f, ClawRenderer.FIST_Y/16-.5f, 0)
                    .mul(display.scale);
            new org.joml.Quaternionf().rotationXYZ((float)Math.toRadians(rx), (float)Math.toRadians(-28),
                    (float)Math.toRadians(rz)).transform(offset);
            display.translation.set(0, -2f/16, 2f/16).sub(offset);
        }
        if ((ticks-20)%10 == 8) capture(client, "framing-" + sample);
    }

    private static void capture(Minecraft client, String name) {
        var pose = ClawAnimation.state(client.player, InteractionHand.MAIN_HAND, 1);
        if (name.contains("charge") && pose.charge() < .9f) throw new AssertionError("Did not charge: " + pose);
        if (name.contains("strike") && pose.slash() < .3f)
            throw new AssertionError("Did not strike: " + pose);
        Screenshot.grab(client.gameDirectory, "claw-" + name + ".png", client.getMainRenderTarget(), message -> {});
        HabitrainSkinsMod.LOGGER.info("CLAW_MELEE_CAPTURE: {}", name);
    }

    private static void setFirstPersonEnabled(boolean enabled) {
        try {
            Class.forName("dev.tr7zw.firstperson.api.FirstPersonAPI")
                    .getMethod("setEnabled", boolean.class).invoke(null, enabled);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("FirstPerson toggle could not be tested", e);
        }
    }
}
