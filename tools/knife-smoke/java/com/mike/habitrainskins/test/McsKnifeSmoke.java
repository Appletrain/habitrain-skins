package com.mike.habitrainskins.test;

import com.habitrain.lottery.api.player.HabiSkinPlayerApi;
import com.habitrain.lottery.api.skin.HabiSkinApi;
import com.habitrain.lottery.api.skin.SkinItems;
import com.habitrain.lottery.client.SkinClient;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.McsKnifeSkins;
import com.mike.habitrainskins.client.knife.McsKnifeAnimation;
import com.mike.habitrainskins.client.knife.McsKnifeModels;
import com.mike.habitrainskins.client.knife.McsKnifeTimeline;
import com.mike.habitrainskins.client.knife.McsKnifePlayerAnimation;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.IAnimatedPlayer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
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

/** Disposable world verifies actual use/release, swings, chaining and hand rendering. */
public final class McsKnifeSmoke implements ClientModInitializer {
    private int readyTicks, ticks, skinIndex;
    private boolean started, prepared;
    private int damage;

    @Override public void onInitializeClient() { ClientTickEvents.END_CLIENT_TICK.register(this::tick); }

    private void tick(Minecraft client) {
        if (!started) {
            if (client.getOverlay() != null || ++readyTicks < 40) return;
            client.setScreen(new TitleScreen());
            verifyModels(client);
            client.options.pauseOnLostFocus = false;
            client.options.renderDistance().set(4);
            client.options.simulationDistance().set(5);
            client.options.setCameraType(CameraType.FIRST_PERSON);
            var rules = new GameRules();
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            started = true;
            client.createWorldOpenFlows().createFreshLevel("mcs-knives-" + System.currentTimeMillis(),
                    new LevelSettings("MCS2 knives", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                            rules, WorldDataConfiguration.DEFAULT), new WorldOptions(42, false, false),
                    registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                            .getOrThrow(WorldPresets.FLAT).createWorldDimensions(), client.screen);
            return;
        }
        if (client.level == null || client.player == null || client.getSingleplayerServer() == null) return;
        String id = McsKnifeSkins.IDS.get(skinIndex);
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
                HabiSkinPlayerApi.unlock(player, "knife", id);
                HabiSkinPlayerApi.equip(player, "knife", id);
                player.setItemInHand(InteractionHand.MAIN_HAND, SkinItems.styled("knife", id));
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            });
            return;
        }
        if (!id.equals(McsKnifeSkins.id(client.player.getMainHandItem())) || client.player.getY() < 100
                || client.getOverlay() != null) return;
        if (client.screen instanceof net.minecraft.client.gui.screens.PauseScreen) client.setScreen(null);
        if (client.screen != null) return;
        client.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
        client.getToasts().clear(); client.gui.getChat().clearMessages(true);
        client.player.setYRot(180); client.player.yRotO = 180;
        client.player.setXRot(0); client.player.xRotO = 0;
        client.player.yBodyRot = client.player.yBodyRotO = client.player.yHeadRot = client.player.yHeadRotO = 180;
        io.wifi.starrailexpress.client.SREClient.isInLobby = true;
        ++ticks;
        if (Boolean.getBoolean("habitrain.skins.knifeThirdPersonSmoke")) {
            thirdPerson(client, id);
            return;
        }
        if (ticks == 1) damage = client.player.getMainHandItem().getDamageValue();
        if (ticks == 35 || ticks == 105 || ticks == 155) client.player.swing(InteractionHand.MAIN_HAND);
        if (ticks == 62 || ticks == 185) require(
                McsKnifeAnimation.frame(client.player, 0).clip().equals("inspect"), "attack must automatically enter inspect");
        if (ticks == 108) require(McsKnifeAnimation.frame(client.player, 0).clip().equals("melee_push"),
                "new attack must interrupt inspect");
        if (ticks == 120) client.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
        if (ticks == 130) { client.player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY); client.player.setMainArm(HumanoidArm.LEFT); }
        if (ticks == 210) client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if (ticks == 10 || ticks == 30 || ticks == 38 || ticks == 100 || ticks == 108 || ticks == 125
                || ticks == 140 || ticks == 185 || ticks == 220)
            Screenshot.grab(client.gameDirectory, id + "-" + ticks + "-" + McsKnifeAnimation.frame(client.player, 0).clip() + ".png",
                    client.getMainRenderTarget(), message -> HabitrainSkinsMod.LOGGER.info("MCS_KNIFE_CAPTURE: {}", message.getString()));
        {
            if (ticks == 235) {
                client.player.setMainArm(HumanoidArm.RIGHT);
                client.options.setCameraType(CameraType.FIRST_PERSON);
            }
            if (ticks == 260 || ticks == 310 || ticks == 330 || ticks == 440) {
                client.options.keyUse.setDown(true);
                client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
                require(client.player.isUsingItem(), "real upstream knife use must begin");
            }
            if (ticks == 274 || ticks == 312 || ticks == 355 || ticks == 465) {
                client.options.keyUse.setDown(false);
                client.gameMode.releaseUsingItem(client.player);
            }
            if (ticks == 270 || ticks == 350 || ticks == 460) {
                var frame = McsKnifeAnimation.frame(client.player, 1);
                require(frame.clip().equals("charge") && frame.seconds() == 1,
                        "full charge must stay held: " + frame + ", using=" + client.player.isUsingItem()
                                + ", useTicks=" + client.player.getTicksUsingItem());
            }
            if (ticks == 276) client.player.swing(InteractionHand.MAIN_HAND); // Delayed server confirmation.
            if (ticks == 278) {
                var frame = McsKnifeAnimation.frame(client.player, 0);
                require(frame.clip().equals(McsKnifeTimeline.CHARGED_ATTACK_CLIP) && frame.seconds() > .1f,
                        "release must attack without a target and ignore its delayed confirmation swing");
            }
            if (ticks == 300 || ticks == 380 || ticks == 490)
                require(McsKnifeAnimation.frame(client.player, 0).clip().equals("inspect"), "release must finish into inspection");
            if (ticks == 320)
                require(McsKnifeAnimation.frame(client.player, 0).clip().equals("static_idle"), "short use must cancel to idle");
            if (ticks == 340) client.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
            if (ticks == 360) client.player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            if (ticks == 410) client.player.setMainArm(HumanoidArm.LEFT);
            if ((ticks >= 261 && ticks <= 270) || (ticks >= 275 && ticks <= 287) || ticks == 300 || ticks == 350
                    || ticks == 460 || ticks == 468 || ticks == 490)
                Screenshot.grab(client.gameDirectory, id + "-" + ticks + "-" + McsKnifeAnimation.frame(client.player, 0).clip() + ".png",
                        client.getMainRenderTarget(), message -> HabitrainSkinsMod.LOGGER.info("MCS_KNIFE_CAPTURE: {}", message.getString()));
            if (ticks < 620) return;
            require(McsKnifeAnimation.frame(client.player, 0).clip().equals("static_idle"), "complete charge cycle must end in idle");
            HabitrainSkinsMod.LOGGER.info("MCS_KNIFE_CHARGE_WORLD_OK: {} actual upstream use/release, held charge, source strike, delayed swing, short cancel, occupied offhand, left hand, inspect -> idle", id);
        }
        require(client.player.getMainHandItem().getDamageValue() == damage, "visual timeline changed item damage");
        HabitrainSkinsMod.LOGGER.info("MCS_KNIFE_WORLD_OK: {} draw, swing -> inspect, interruption, left/right, occupied offhand, third-person", id);
        if (++skinIndex == McsKnifeSkins.IDS.size()) { client.stop(); return; }
        ticks = 0; prepared = false;
        client.player.setMainArm(HumanoidArm.RIGHT);
        client.options.setCameraType(CameraType.FIRST_PERSON);
    }

    private static void verifyModels(Minecraft client) {
        for (String id : McsKnifeSkins.IDS) {
            var skin = HabiSkinApi.find("knife", id).orElseThrow();
            require(McsKnifeModels.rig(id) != null, "source rig missing: " + id);
            require(!SkinItems.styled("knife", id).isEmpty(), "knife substrate missing: " + id);
            for (boolean hand : new boolean[]{false, true}) {
                var model = client.getModelManager().getModel(skin.model(hand));
                require(!SkinClient.isMissing(model), "model missing: " + skin.model(hand));
                require(model.getQuads(null, null, RandomSource.create()).size() == (id.equals("t_knife") ? 810 : 1560),
                        "model lost source faces: " + id);
            }
        }
        require(java.util.Arrays.stream(net.minecraft.client.renderer.ItemInHandRenderer.class.getDeclaredMethods())
                .anyMatch(method -> method.getName().contains("mcsKnife")), "first-person injection missing");
        HabitrainSkinsMod.LOGGER.info("MCS_KNIFE_MODELS_OK: two skin entries, four atlas-backed complete meshes, first-person mixin");
    }

    private void thirdPerson(Minecraft client, String id) {
        if (ticks == 1) {
            damage = client.player.getMainHandItem().getDamageValue();
            // A client-only torch from the previous skin is invisible to server inventory sync.
            client.player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (ticks == 25 || ticks == 195 || ticks == 360) client.player.swing(InteractionHand.MAIN_HAND);
        if (ticks == 80 || ticks == 140 || ticks == 240) {
            client.options.keyUse.setDown(true);
            client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
            require(client.player.isUsingItem(), "third-person actual upstream use must begin");
        }
        if (ticks == 102 || ticks == 142 || ticks == 262) {
            client.options.keyUse.setDown(false);
            client.gameMode.releaseUsingItem(client.player);
        }
        if (ticks == 104) client.player.swing(InteractionHand.MAIN_HAND);
        if (ticks == 170) client.player.setMainArm(HumanoidArm.LEFT);
        if (ticks == 230) client.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
        if (ticks == 310) client.options.keyShift.setDown(true);
        if (ticks == 340) {
            client.options.keyShift.setDown(false);
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (ticks == 350) {
            client.options.keyUp.setDown(true);
            client.options.keySprint.setDown(true);
        }
        if (ticks == 370) {
            client.options.keyUp.setDown(false);
            client.options.keySprint.setDown(false);
        }
        if (ticks == 385) {
            client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (ticks == 90 || ticks == 250) {
            require(McsKnifePlayerAnimation.active(client.player), "world animation layer inactive");
            require(McsKnifeAnimation.frame(client.player, 1).clip().equals("charge"), "charge missing in world");
            var animation = ((IAnimatedPlayer) client.player).playerAnimator_getAnimation();
            animation.setTickDelta(1);
            require(animation.getFirstPersonMode() == FirstPersonMode.NONE, "world layer replaced source camera renderer");
            String side = ticks == 90 ? "right" : "left";
            Vec3f arm = animation.get3DTransform(side + "Arm", TransformType.ROTATION, Vec3f.ZERO);
            Vec3f item = animation.get3DTransform(side + "Item", TransformType.ROTATION, Vec3f.ZERO);
            require(arm.getX() < -2 && Math.abs(item.getX()) > 3, "shoulder windup/reverse grip missing: " + arm + " " + item);
            if (ticks == 250) {
                Vec3f offhand = new Vec3f(.3f, .2f, .1f);
                require(animation.get3DTransform("rightArm", TransformType.ROTATION, offhand).equals(offhand),
                        "world layer moved the occupied offhand");
            }
        }
        if (ticks == 300) {
            client.player.startUsingItem(InteractionHand.OFF_HAND);
            require(client.player.getUsedItemHand() == InteractionHand.OFF_HAND,
                    "test must start offhand use after the main-hand charge has ended");
            require(!McsKnifePlayerAnimation.active(client.player), "world layer steals offhand use");
            client.player.stopUsingItem();
        }
        if (ticks == 107) require(McsKnifeAnimation.frame(client.player, 0).clip().equals("charge_release"),
                "third-person delayed confirmation restarted release");
        if (ticks == 147) require(McsKnifeAnimation.frame(client.player, 0).clip().equals("static_idle"),
                "third-person short charge failed to cancel");
        if (ticks == 10 || ticks == 23 || ticks == 27 || ticks == 30 || ticks == 39 || ticks == 69
                || ticks == 83 || ticks == 90 || ticks == 105 || ticks == 108 || ticks == 114 || ticks == 147
                || ticks == 183 || ticks == 193 || ticks == 200 || ticks == 222 || ticks == 243 || ticks == 250
                || ticks == 265 || ticks == 268 || ticks == 282 || ticks == 325 || ticks == 355 || ticks == 366 || ticks == 385)
            Screenshot.grab(client.gameDirectory, id + "-third-" + ticks + "-"
                            + McsKnifeAnimation.frame(client.player, 0).clip() + ".png", client.getMainRenderTarget(),
                    message -> HabitrainSkinsMod.LOGGER.info("MCS_KNIFE_THIRD_CAPTURE: {}", message.getString()));
        if (ticks < 405) return;
        require(client.player.getMainHandItem().getDamageValue() == damage, "world animation changed item damage");
        HabitrainSkinsMod.LOGGER.info("MCS_KNIFE_THIRD_WORLD_OK: {} right/left draw, attack, held charge, reverse grip, "
                + "delayed swing, short cancel, inspection interruption, occupied offhand/use, crouch, sprint", id);
        if (++skinIndex == McsKnifeSkins.IDS.size()) { client.stop(); return; }
        ticks = 0; prepared = false;
        client.player.setMainArm(HumanoidArm.RIGHT);
        client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
    }

    private static void require(boolean result, String message) { if (!result) throw new AssertionError(message); }
}
