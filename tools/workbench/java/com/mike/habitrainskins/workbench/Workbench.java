package com.mike.habitrainskins.workbench;

import com.google.gson.*;
import com.habitrain.lottery.api.player.HabiSkinPlayerApi;
import com.habitrain.lottery.api.skin.*;
import com.mike.habitrainskins.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.lwjgl.glfw.GLFW;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class Workbench implements ClientModInitializer {
    public static final PreviewMotion motion = new PreviewMotion();
    public static boolean scene;
    public static AssetWorkspace assets;
    public static List<SkinDefinition> skins = List.of();
    public static int selected;
    public static boolean left, offhand, autoReload = true;
    public static volatile String status = "准备资源…";
    public static volatile int revision;
    private static boolean started, worldRequested, worldPrepared;
    private static boolean showWorkbenchAfterWorld=true;
    private static final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "skin-workbench-resources"); t.setDaemon(true); return t;
    });
    private static volatile boolean reloading;
    private static Map<String, String> synchronizedFiles = Map.of();
    private static KeyMapping open;
    private static WorkbenchScreen screen;
    private static long lastTime;
    private int readyTicks;

    @Override public void onInitializeClient() {
        try {
            assets = new AssetWorkspace(Path.of(System.getProperty("habitrain.workbench.project")));
            synchronizedFiles = assets.fingerprint();
        } catch (Exception e) { throw new IllegalStateException("工作台资源目录不可用", e); }
        open = KeyBindingHelper.registerKeyBinding(new KeyMapping("打开皮肤开发工作台", GLFW.GLFW_KEY_F8, "皮肤开发工作台"));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client) -> {
            worldRequested=false;worldPrepared=false;showWorkbenchAfterWorld=true;scene=false;
            client.options.hideGui=false;
            if(screen!=null)screen.applyView(0);
        });
        WorldRenderEvents.START.register(context -> { if (scene) advance(); });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if(Boolean.getBoolean("habitrain.workbench.smoke")) WorkbenchSmoke.cleanup();
            saveSession(); worker.shutdownNow();
            client.options.keyUse.setDown(false);
        });
        worker.scheduleWithFixedDelay(() -> {
            if (started && autoReload && !reloading) reload(false);
        }, 2, 1, TimeUnit.SECONDS);
    }
    private void tick(Minecraft client) {
        if (!started && client.getOverlay() == null && ++readyTicks >= 40) {
            started = true;
            skins = HabitrainSkinsRegistry.ownDefinitions().stream()
                    .sorted(Comparator.comparing(SkinDefinition::type).thenComparing(SkinDefinition::id)).toList();
            if (skins.isEmpty()) throw new IllegalStateException("没有注册皮肤");
            client.options.guiScale().set(2);
            client.options.pauseOnLostFocus = false;
            client.options.renderDistance().set(4); client.options.simulationDistance().set(5);
            client.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            boolean changeLanguage=!client.getLanguageManager().getSelected().equals("zh_cn");
            if(changeLanguage) {client.options.languageCode="zh_cn";client.getLanguageManager().setSelected("zh_cn");}
            screen = new WorkbenchScreen(); select(selected); loadSession();
            client.setScreen(screen); status = "就绪 · " + skins.size() + " 款皮肤";
            screen.applyView(screen.view);
            lastTime = System.nanoTime();
            if(changeLanguage) reload(true);
        }
        if (!started) return;
        if(client.getOverlay()==null && !worldRequested && client.screen instanceof TitleScreen) client.setScreen(screen);
        while (open.consumeClick()) { client.setScreen(screen); screen.applyView(screen.view); }
        if (worldRequested && !worldPrepared && client.level != null && client.player != null
                && client.getSingleplayerServer() != null) {
            worldPrepared = true;
            var server = client.getSingleplayerServer();
            server.execute(() -> {
                var level = server.overworld(); level.setDayTime(6000);
                for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++)
                    level.setBlockAndUpdate(new BlockPos(x, 100, z), Blocks.SMOOTH_STONE.defaultBlockState());
                var player = server.getPlayerList().getPlayers().getFirst();
                player.teleportTo(level, .5, 101, .5, 180, 0);
                client.execute(() -> { equip(); client.setScreen(showWorkbenchAfterWorld?screen:null); });
            });
        }
        if (client.player != null && scene) {
            client.options.hideGui = true;
            client.player.setDeltaMovement(0, 0, 0);
            io.wifi.starrailexpress.client.SREClient.isInLobby = true;
        }
        if(client.screen==screen) client.getToasts().clear();
        if (Boolean.getBoolean("habitrain.workbench.smoke")) WorkbenchSmoke.tick(client, screen);
    }
    public static void advance() {
        Minecraft client = Minecraft.getInstance();
        long now = System.nanoTime();
        float delta = Math.min(.1f, (now - lastTime) / 1e9f); lastTime = now;
        if ((client.screen == screen || scene) && !reloading && motion.playing && !screen.exporting()) {
            float next = motion.seconds + delta * motion.speed;
            if (next > motion.duration) { if (motion.loop) next %= motion.duration; else { next = motion.duration; motion.playing = false; } }
            motion.seek(next);
        }
    }
    public static SkinDefinition skin() { return skins.get(Math.floorMod(selected, skins.size())); }
    public static void select(int index) {
        selected = Math.floorMod(index, skins.size()); motion.id = skin().id(); motion.rawClip=""; motion.seek(0);
        if (screen != null) screen.selectionChanged();
        equip();
    }
    public static void equip() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.getSingleplayerServer() == null) return;
        SkinDefinition skin = skin();
        boolean isLeft = left, occupied = offhand;
        client.player.setMainArm(isLeft ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
        client.player.setItemInHand(InteractionHand.MAIN_HAND,
                skin.type().equals("hat") || skin.type().equals("back") ? ItemStack.EMPTY : SkinItems.styled(skin.type(), skin.id()));
        client.player.setItemInHand(InteractionHand.OFF_HAND, occupied ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);
        var server = client.getSingleplayerServer();
        server.execute(() -> {
            if (server.getPlayerList().getPlayers().isEmpty()) return;
            var player = server.getPlayerList().getPlayers().getFirst();
            for (String type : SkinDefinition.SUPPORTED_TYPES) HabiSkinPlayerApi.clearEquipped(player.getUUID(), type);
            HabiSkinPlayerApi.unlock(player, skin.type(), skin.id()); HabiSkinPlayerApi.equip(player, skin.type(), skin.id());
            player.setMainArm(isLeft ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    skin.type().equals("hat") || skin.type().equals("back") ? ItemStack.EMPTY : SkinItems.styled(skin.type(), skin.id()));
            player.setItemInHand(InteractionHand.OFF_HAND, occupied ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);
        });
    }
    public static void world() {
        var client = Minecraft.getInstance();
        if (client.level != null) { client.setScreen(screen); return; }
        if (worldRequested) return;
        worldRequested = true; status = "准备本地预览场景…";
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        if (Files.isDirectory(client.gameDirectory.toPath().resolve("saves/skin-workbench"))) {
            client.createWorldOpenFlows().openWorld("skin-workbench", () -> { worldRequested=false; client.setScreen(screen); });
            return;
        }
        client.createWorldOpenFlows().createFreshLevel("skin-workbench",
                new LevelSettings("皮肤开发工作台", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                        rules, WorldDataConfiguration.DEFAULT), new WorldOptions(42, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions(), screen);
    }
    public static void freeWorld() {
        var client=Minecraft.getInstance();
        if(client.level!=null) client.setScreen(null);
        else {showWorkbenchAfterWorld=false;world();}
    }
    public static synchronized void reload(boolean force) {
        if (reloading) return;
        try {
            Map<String, String> next = assets.fingerprint();
            if (!force && next.equals(synchronizedFiles)) return;
            reloading = true;
            worker.execute(() -> {
                try {
                    assets.synchronize(synchronizedFiles, next);
                    status = "重载资源…";
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().reloadResourcePacks().whenComplete((unused, error) -> {
                        Minecraft.getInstance().execute(() -> {
                            if (error == null) { synchronizedFiles = next; revision++; motion.seek(motion.seconds); status = "重载完成 · 第 " + revision + " 次"; }
                            else {
                                status = "重载失败，恢复上次资源: " + error.getMessage();
                                try { assets.rollback(); } catch (Exception restore) { status += " / 恢复失败: " + restore.getMessage(); }
                                Minecraft.getInstance().reloadResourcePacks().whenComplete((restored,restoreError) -> {
                                    if(restoreError!=null) status="恢复资源失败: "+restoreError.getMessage();
                                    reloading=false;
                                });
                            }
                            if(error==null) reloading = false;
                        });
                    }));
                } catch (Exception e) { status = "资源错误: " + e.getMessage(); reloading = false; }
            });
        } catch (Exception e) { status = "资源读取失败: " + e.getMessage(); reloading = false; }
    }
    public static boolean reloading() { return reloading; }
    public static void saveSession() {
        if (!started || screen == null) return;
        try {
            JsonObject json = screen.settings();
            json.addProperty("skin", skin().type() + "/" + skin().id());
            json.addProperty("left", left); json.addProperty("offhand", offhand); json.addProperty("autoReload", autoReload);
            AssetWorkspace.atomic(assets.project.resolve("build/workbench-session.json"), AssetWorkspace.JSON.toJson(json).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) { status = "保存会话失败: " + e.getMessage(); }
    }
    private static void loadSession() {
        try {
            Path path = assets.project.resolve("build/workbench-session.json");
            if (!Files.exists(path)) return;
            var json = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            if (json.has("skin")) for (int i = 0; i < skins.size(); i++)
                if ((skins.get(i).type() + "/" + skins.get(i).id()).equals(json.get("skin").getAsString())) selected = i;
            left = json.has("left") && json.get("left").getAsBoolean(); offhand = json.has("offhand") && json.get("offhand").getAsBoolean();
            if (json.has("autoReload")) autoReload = json.get("autoReload").getAsBoolean();
            select(selected);
            screen.restore(json);
        } catch (Exception e) { status = "旧会话不可用，已使用默认设置"; }
    }
}
