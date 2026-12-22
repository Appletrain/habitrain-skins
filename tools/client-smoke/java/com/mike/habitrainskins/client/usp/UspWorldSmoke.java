package com.mike.habitrainskins.client.usp;

import com.habitrain.lottery.api.skin.SkinItems;
import com.habitrain.lottery.client.SkinClient;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.HabitrainSkinsSounds;
import com.mike.habitrainskins.client.StandaloneMeshRenderDispatcher;
import com.mike.habitrainskins.client.pistol.ImportedPistol;
import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.contract.client.ClientWeaponEffectEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.ArrayList;
import java.util.UUID;

/** Test-only disposable world: shipping models, own skin arms and actual first-person mixin. */
public final class UspWorldSmoke {
    private static final boolean DEAGLE = "deagle".equals(System.getProperty("habitrain.skins.smoke"));
    private static final String SKIN_ID = DEAGLE ? "deagle" : "usp_s";
    private static boolean requested, started, prepared;
    private static int ticks;
    private static final String[] CLIPS = {"draw","static_idle","shoot","reload_empty","reload_empty",
            "reload_empty","inspect","static_idle","inspect","static_idle","static_idle"};
    private static final float[] TIMES = {.45f,0,.0667f,.4f,.8f,1.5f,2.0f,0,3.0f,0,0};
    private static int initialDamage;
    private static int wardrobePhase, wardrobeTicks;
    private static long previewStartedAt;
    private static Object stablePreviewState;

    public static void register() { ClientTickEvents.END_CLIENT_TICK.register(UspWorldSmoke::tick); }
    public static void start() { requested = true; }
    private static void tick(Minecraft client) {
        if (requested && !started) {
            started = true;
            client.options.pauseOnLostFocus = false;
            client.options.renderDistance().set(4);
            client.options.simulationDistance().set(5);
            client.options.setCameraType(CameraType.FIRST_PERSON);
            var rules = new GameRules();
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false,null);
            client.createWorldOpenFlows().createFreshLevel(SKIN_ID+"-test-"+System.currentTimeMillis(),
                    new LevelSettings(SKIN_ID+" visual port test",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,
                            rules,WorldDataConfiguration.DEFAULT),new WorldOptions(7812,false,false),
                    registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                            .getOrThrow(WorldPresets.FLAT).createWorldDimensions(),client.screen);
            return;
        }
        if (!started || client.level == null || client.player == null || client.getSingleplayerServer() == null) return;
        if (!prepared) {
            prepared = true;
            verifyModels(client);
            client.getSingleplayerServer().execute(() -> {
                var server=client.getSingleplayerServer(); var level=server.overworld();
                level.setDayTime(6000);
                for(int x=-8;x<=8;x++)for(int z=-8;z<=8;z++)
                    level.setBlockAndUpdate(new BlockPos(x,100,z),Blocks.SMOOTH_STONE.defaultBlockState());
                var player=server.getPlayerList().getPlayers().getFirst();
                player.teleportTo(level,.5,101,.5,180,0);
                com.habitrain.lottery.api.player.HabiSkinPlayerApi.unlock(player,"revolver",SKIN_ID);
                com.habitrain.lottery.api.player.HabiSkinPlayerApi.equip(player,"revolver",SKIN_ID);
                player.setItemInHand(InteractionHand.MAIN_HAND,SkinItems.styled("revolver",SKIN_ID));
            });
            return;
        }
        if (wardrobePhase > 0) { tickWardrobe(client); return; }
        if (client.screen instanceof net.minecraft.client.gui.screens.PauseScreen) client.setScreen(null);
        if (client.player.getY()<100 || client.screen!=null || client.getOverlay()!=null
                || ImportedPistol.of(client.player.getMainHandItem()) == null) return;
        if (++ticks==1) {
            verifyGunshots(client);
            initialDamage=client.player.getMainHandItem().getDamageValue();
            ClientWeaponEffectEvents.SHOT.invoker().fired(client.player);
            if (!UspAnimation.frame(client.player).action().equals("shoot")) throw new AssertionError("Authoritative shot ignored");
        }
        client.player.setYRot(180); client.player.yRotO=180;
        client.player.setXRot(0); client.player.xRotO=0;
        client.player.yBodyRot=client.player.yBodyRotO=client.player.yHeadRot=client.player.yHeadRotO=180;
        io.wifi.starrailexpress.client.SREClient.isInLobby=true;
        client.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
        client.getToasts().clear(); client.gui.getChat().clearMessages(true);
        int stage=(ticks-1)/20;
        if(stage>=CLIPS.length) {
            if(client.player.getMainHandItem().getDamageValue()!=initialDamage)throw new AssertionError("Visual state changed ammo");
            HabitrainSkinsMod.LOGGER.info((DEAGLE ? "DEAGLE_" : "USP_")+"WORLD_OK: source mesh, standalone textures, shared hand renderer, "
                    +"draw/shoot/reload/inspect, both hands, occupied offhand, third-person, "
                    +"suppressed local/remote gunshots, ordinary pistol unchanged, unchanged pistol damage");
            wardrobePhase = 1;
            client.options.setCameraType(CameraType.FIRST_PERSON);
            client.getSingleplayerServer().execute(() -> {
                var player = client.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                player.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                com.habitrain.lottery.api.player.HabiSkinPlayerApi.lock(player, "revolver", SKIN_ID);
                com.habitrain.lottery.skin.SkinNetwork.open(player);
            });
            return;
        }
        client.player.setMainArm(stage>=7 ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
        client.options.setCameraType(stage>=9 ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
        if(stage==10) client.player.setItemInHand(InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(Items.TORCH));
        freeze(client,CLIPS[stage],TIMES[stage]);
        if (ticks % 20 == 19 && (stage == 1 || stage == 7)) verifyVisibleHands(client);
        if(ticks%20==19) Screenshot.grab(client.gameDirectory,SKIN_ID+"-"+stage+"-"+CLIPS[stage]+".png",
                client.getMainRenderTarget(),message -> HabitrainSkinsMod.LOGGER.info((DEAGLE ? "DEAGLE_" : "USP_")+"CAPTURE: {}",message.getString()));
    }

    // The flat test world has a symmetric sky and floor. Compare mirrored pixels above the HUD
    // so a missing viewmodel fails even when the inventory icon and baked meshes are correct.
    private static void verifyVisibleHands(Minecraft client) {
        try (var image = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
            int width = image.getWidth(), height = image.getHeight();
            int different = 0, sampled = 0;
            for (int y = height / 2; y < height * 7 / 8; y += 3) {
                for (int x = width / 10; x < width * 9 / 20; x += 3) {
                    int a = image.getPixelRGBA(x, y), b = image.getPixelRGBA(width - 1 - x, y);
                    int delta = Math.abs((a & 255) - (b & 255)) + Math.abs((a >> 8 & 255) - (b >> 8 & 255))
                            + Math.abs((a >> 16 & 255) - (b >> 16 & 255));
                    if (delta > 120) different++;
                    sampled++;
                }
            }
            if (different < sampled / 20)
                throw new AssertionError("Empty first-person view: " + SKIN_ID + " " + client.player.getMainArm());
            HabitrainSkinsMod.LOGGER.info("PISTOL_VIEW_OK: {} {} {}/{}", SKIN_ID, client.player.getMainArm(), different, sampled);
        }
    }

    /** Exercise the real SoundManager mixin and observe only events reaching the audio engine. */
    private static void verifyGunshots(Minecraft client) {
        var manager = client.getSoundManager();
        client.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1.0);
        client.options.getSoundSourceOptionInstance(SoundSource.PLAYERS).set(1.0);
        var heard = new ArrayList<SoundInstance>();
        SoundEventListener listener = (sound, event, range) -> heard.add(sound);
        manager.addListener(listener);
        var remote = new RemotePlayer(client.level, new GameProfile(UUID.randomUUID(), "UspAudioTest"));
        remote.setId(-123456);
        remote.setPos(client.player.getX() + .75, client.player.getY(), client.player.getZ());
        remote.setItemInHand(InteractionHand.MAIN_HAND, SkinItems.styled("revolver", SKIN_ID));
        client.level.addEntity(remote);
        int damage = client.player.getMainHandItem().getDamageValue();
        try {
            assertGunshot(client, heard, client.player, (DEAGLE ? HabitrainSkinsSounds.DEAGLE_SHOT_ID : HabitrainSkinsSounds.USP_SHOT_ID));
            assertGunshot(client, heard, remote, (DEAGLE ? HabitrainSkinsSounds.DEAGLE_SHOT_3P_ID : HabitrainSkinsSounds.USP_SHOT_3P_ID));
            // Each shooter carries their own preference; a disabled remote does not mute the local skin.
            remote.getMainHandItem().set(com.habitrain.lottery.skin.SkinComponents.CUSTOM_SOUND, false);
            assertGunshot(client, heard, remote, ResourceLocation.parse("starrailexpress:item.revolver.shoot"));
            assertGunshot(client, heard, client.player, (DEAGLE ? HabitrainSkinsSounds.DEAGLE_SHOT_ID : HabitrainSkinsSounds.USP_SHOT_ID));
            remote.getMainHandItem().remove(com.habitrain.lottery.skin.SkinComponents.CUSTOM_SOUND);
            String otherSkin = SKIN_ID.equals("deagle") ? "usp_s" : "deagle";
            remote.setItemInHand(InteractionHand.MAIN_HAND, SkinItems.styled("revolver", otherSkin));
            var otherPistol = ImportedPistol.of(remote.getMainHandItem());
            assertGunshot(client, heard, remote, otherPistol.distantShot);
            remote.getMainHandItem().set(com.habitrain.lottery.skin.SkinComponents.CUSTOM_SOUND, false);
            ClientWeaponEffectEvents.SHOT.invoker().fired(remote);
            if (!UspAnimation.frame(remote).action().equals("shoot"))
                throw new AssertionError("Disabled skin sound suppressed its shot animation");
            assertGunshot(client, heard, remote, ResourceLocation.parse("starrailexpress:item.revolver.shoot"));
            // The unskinned shooter is next to a skinned player: do not replace this shot.
            remote.setItemInHand(InteractionHand.MAIN_HAND,
                    new net.minecraft.world.item.ItemStack(client.player.getMainHandItem().getItem()));
            assertGunshot(client, heard, remote, ResourceLocation.parse("starrailexpress:item.revolver.shoot"));
            if (client.player.getMainHandItem().getDamageValue() != damage)
                throw new AssertionError("Audio replacement changed pistol damage");
            HabitrainSkinsMod.LOGGER.info((DEAGLE ? "DEAGLE_" : "USP_")+"AUDIO_OK: actual sound engine received one local suppressed shot, "
                    +"one remote suppressed shot and one ordinary shot; coordinates, volume, pitch and ammo preserved");
        } finally {
            manager.removeListener(listener);
            client.level.removeEntity(remote.getId(), Entity.RemovalReason.DISCARDED);
        }
    }

    /** Real wardrobe with an empty actual hand and a locked USP-S; exercise the server-backed button. */
    private static void tickWardrobe(Minecraft client) {
        if (++wardrobeTicks > 500) throw new AssertionError("Wardrobe sound/preview smoke timed out, phase " + wardrobePhase);
        if (!(client.screen instanceof com.habitrain.lottery.client.gui.SkinWardrobeScreen screen)) return;
        try {
            if (wardrobePhase == 1) {
                client.options.guiScale().set(2); client.resizeDisplay();
                setField(screen, "typeIndex", 1); setField(screen, "selected", SKIN_ID);
                var refresh = screen.getClass().getDeclaredMethod("refreshCatalog"); refresh.setAccessible(true); refresh.invoke(screen);
                for (var child : screen.children())
                    if (child instanceof net.minecraft.client.gui.components.AbstractWidget widget) widget.setTooltip(null);
                wardrobePhase = 2; wardrobeTicks = 0;
            } else if (wardrobePhase == 2) {
                if (!client.player.getMainHandItem().isEmpty()) throw new AssertionError("Wardrobe fixture unexpectedly has a gun");
                var stateField = UspAnimation.class.getDeclaredField("previewState"); stateField.setAccessible(true);
                Object state = stateField.get(null);
                if (state == null) return;
                var time = state.getClass().getDeclaredField("startedAt"); time.setAccessible(true);
                if (stablePreviewState == null) { stablePreviewState = state; previewStartedAt = time.getLong(state); }
                else if (stablePreviewState != state || previewStartedAt != time.getLong(state))
                    throw new AssertionError("Empty-hand wardrobe restarted USP draw on a game tick");
                if (wardrobeTicks < 50) return;
                if (Util.getMillis() - previewStartedAt < UspPistolModels.rig(ImportedPistol.of(SkinItems.styled("revolver", SKIN_ID))).duration("draw") * 1000)
                    throw new AssertionError("Wardrobe animation never advanced through draw");
                Screenshot.grab(client.gameDirectory, SKIN_ID+"-wardrobe-empty-hand.png", client.getMainRenderTarget(),
                        message -> HabitrainSkinsMod.LOGGER.info((DEAGLE ? "DEAGLE_" : "USP_")+"CAPTURE: {}", message.getString()));
                var sound = (net.minecraft.client.gui.components.Button) getField(screen, "sound");
                if (!sound.visible || !sound.active) throw new AssertionError("Locked skin's sound preference cannot be changed");
                sound.onPress(); wardrobePhase = 3; wardrobeTicks = 0;
            } else if (wardrobePhase == 3) {
                if (getField(screen, "pendingSoundId") != null) return;
                if (com.habitrain.lottery.api.skin.client.SkinSoundPreferences.isEnabled("revolver", SKIN_ID))
                    throw new AssertionError("Server did not confirm disabled skin sound");
                client.getSingleplayerServer().execute(() -> {
                    var player = client.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                    if (com.habitrain.lottery.api.player.HabiSkinPlayerApi.isCustomSoundEnabled(player.getUUID(), "revolver", SKIN_ID))
                        throw new AssertionError("Sound button did not persist shooter preference");
                    com.habitrain.lottery.api.player.HabiSkinPlayerApi.unlock(player, "revolver", SKIN_ID);
                    com.habitrain.lottery.api.player.HabiSkinPlayerApi.equip(player, "revolver", SKIN_ID);
                    player.setItemInHand(InteractionHand.MAIN_HAND, SkinItems.styled("revolver", SKIN_ID));
                });
                wardrobePhase = 4; wardrobeTicks = 0;
            } else if (wardrobePhase == 4) {
                if (!Boolean.FALSE.equals(client.player.getMainHandItem().get(com.habitrain.lottery.skin.SkinComponents.CUSTOM_SOUND))) return;
                if (com.habitrain.lottery.api.skin.SkinSounds.isEnabled(client.player.getMainHandItem()))
                    throw new AssertionError("Server preference was not delivered through the held stack");
                Screenshot.grab(client.gameDirectory, SKIN_ID+"-wardrobe-sound-off.png", client.getMainRenderTarget(),
                        message -> HabitrainSkinsMod.LOGGER.info((DEAGLE ? "DEAGLE_" : "USP_")+"CAPTURE: {}", message.getString()));
                var sound = (net.minecraft.client.gui.components.Button) getField(screen, "sound");
                if (!sound.active) return;
                sound.onPress(); wardrobePhase = 5; wardrobeTicks = 0;
            } else if (wardrobePhase == 5) {
                if (getField(screen, "pendingSoundId") != null
                        || client.player.getMainHandItem().has(com.habitrain.lottery.skin.SkinComponents.CUSTOM_SOUND)) return;
                if (!com.habitrain.lottery.api.skin.SkinSounds.isEnabled(client.player.getMainHandItem()))
                    throw new AssertionError("Re-enabled skin did not restore custom gunshot");
                // Minimum standard viewport: the sound and equip controls must both fit.
                screen.init(client, 320, 240);
                var sound = (net.minecraft.client.gui.components.Button) getField(screen, "sound");
                var equip = (net.minecraft.client.gui.components.Button) getField(screen, "equip");
                if (sound.getX() < equip.getX() + equip.getWidth() || sound.getWidth() < 40
                        || sound.getX() + sound.getWidth() > 312) throw new AssertionError("Wardrobe buttons overlap at 320x240");
                wardrobePhase = 6; wardrobeTicks = 0;
            } else if (wardrobePhase == 6 && wardrobeTicks > 3) {
                Screenshot.grab(client.gameDirectory, SKIN_ID+"-wardrobe-small.png", client.getMainRenderTarget(),
                        message -> HabitrainSkinsMod.LOGGER.info((DEAGLE ? "DEAGLE_" : "USP_")+"CAPTURE: {}", message.getString()));
                HabitrainSkinsMod.LOGGER.info((DEAGLE ? "DEAGLE_" : "USP_")+"WARDROBE_OK: empty actual hand, locked skin, continuous draw clock, "
                        + "real sound button and server acknowledgement, persisted preference, vanilla held-stack sync, 320x240 controls");
                client.stop();
            }
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static Object getField(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(target);
    }
    private static void setField(Object target, String name, Object value) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target, value);
    }

    private static void assertGunshot(Minecraft client, ArrayList<SoundInstance> heard,
                                      net.minecraft.client.player.AbstractClientPlayer shooter,
                                      ResourceLocation expected) {
        heard.clear();
        var original = new SimpleSoundInstance(ResourceLocation.parse("starrailexpress:item.revolver.shoot"),
                SoundSource.PLAYERS, 5, 1.025f, SoundInstance.createUnseededRandom(), false, 0,
                SoundInstance.Attenuation.LINEAR, shooter.getX(), shooter.getEyeY(), shooter.getZ(), false);
        original.resolve(client.getSoundManager());
        float volume = original.getVolume(), pitch = original.getPitch();
        client.getSoundManager().play(original);
        if (heard.size() != 1 || !heard.getFirst().getLocation().equals(expected))
            throw new AssertionError("Expected only " + expected + ", heard "
                    + heard.stream().map(SoundInstance::getLocation).toList());
        var sound = heard.getFirst();
        if (sound.getX() != shooter.getX() || sound.getY() != shooter.getEyeY() || sound.getZ() != shooter.getZ()
                || sound.getVolume() != volume || sound.getPitch() != pitch
                || sound.getSource() != original.getSource() || sound.getAttenuation() != original.getAttenuation()
                || sound.isRelative() != original.isRelative())
            throw new AssertionError("Gunshot playback properties changed");
    }

    private static void verifyModels(Minecraft client) {
        for(String suffix:new String[]{"","_in_hand"}) {
            var model=client.getModelManager().getModel(ResourceLocation.fromNamespaceAndPath("habitrain_skins",
                    "item/skins/revolver/"+SKIN_ID+suffix));
            if(SkinClient.isMissing(model))throw new AssertionError("USP model missing");
            var quads=model.getQuads(null,null,RandomSource.create());
            if(quads.size()<(DEAGLE ? 1700 : 3000))throw new AssertionError("USP detail lost: "+quads.size());
            if (!(StandaloneMeshRenderDispatcher.unwrap(model) instanceof UspPistolModels))
                throw new AssertionError("Missing standalone pistol mesh " + SKIN_ID + suffix);
        }
        var pistol = DEAGLE ? ImportedPistol.DEAGLE : ImportedPistol.USP_S;
        var resources = client.getResourceManager();
        if (resources.getResource(pistol.texture).isEmpty()
                || !DEAGLE && resources.getResource(pistol.attachment).isEmpty())
            throw new AssertionError("Missing standalone pistol textures for " + SKIN_ID);
    }

    /** Freeze only the test fixture's clocks; this code is excluded from release jars. */
    private static void freeze(Minecraft client,String clip,float seconds) {
        try {
            UspAnimation.frame(client.player);
            Field states=UspAnimation.class.getDeclaredField("STATES"); states.setAccessible(true);
            Object state=((Map<?,?>)states.get(null)).get(client.player.getUUID());
            Field action=state.getClass().getDeclaredField("action"); action.setAccessible(true); action.set(state,clip);
            Field time=state.getClass().getDeclaredField("startedAt"); time.setAccessible(true);
            time.setLong(state,Util.getMillis()-(long)(seconds*1000));
            Field shot=state.getClass().getDeclaredField("shotAt");shot.setAccessible(true);
            shot.setLong(state,clip.equals("shoot") ? Util.getMillis()-20 : -1000);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
}
