package com.mike.habitrainskins.test;

import com.habitrain.lottery.api.player.HabiSkinPlayerApi;
import com.habitrain.lottery.api.skin.SkinItems;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.SpringHatSkin;
import com.mike.habitrainskins.TrafficConeSkin;
import com.mike.habitrainskins.client.WardrobePreviewMotion;
import com.mike.habitrainskins.client.hat.*;
import com.mike.habitrainskins.network.HatVisibility;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import java.util.UUID;

/** Actual client pipeline against the current lottery jar. Only compiled in the smoke source set. */
public final class HatCompatibilitySmoke extends Screen {
    private static final UUID SUBJECT = new UUID(0, 8101), OWNER = new UUID(0, 8102), EMPTY_OWNER = new UUID(0, 8103);
    private static boolean started, created, prepared;
    private static int waiting;
    private RemotePlayer subject;
    private int frames;
    private int checks;

    private HatCompatibilitySmoke() { super(Component.literal("Hat compatibility regression")); }
    public static void start() { started = true; }
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!started) return;
            if (!created) {
                created = true;
                var rules = new GameRules();
                rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                client.options.pauseOnLostFocus = false;
                client.createWorldOpenFlows().createFreshLevel("hat-compat-" + System.currentTimeMillis(),
                        new LevelSettings("Hat compatibility test", GameType.CREATIVE, false,
                                Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
                        new WorldOptions(3491L, false, false),
                        registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                                .getOrThrow(WorldPresets.FLAT).createWorldDimensions(), client.screen);
                return;
            }
            if (client.level == null || client.player == null || client.getSingleplayerServer() == null) return;
            if (!prepared) {
                prepared = true;
                client.getSingleplayerServer().execute(() -> {
                    var player = client.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
                    HabiSkinPlayerApi.unlock(player, "hat", "spring_hat");
                    HabiSkinPlayerApi.equip(player, "hat", "spring_hat");
                    ServerPlayNetworking.send(player, new HatVisibility.SyncPayload(SUBJECT, SpringHatSkin.ENTRY));
                    ServerPlayNetworking.send(player, new HatVisibility.SyncPayload(OWNER, TrafficConeSkin.ENTRY));
                });
                return;
            }
            if (!(client.screen instanceof HatCompatibilitySmoke)
                    && SpringHatSkin.ENTRY.equals(HatClientState.entryOf(client.player.getUUID()))
                    && TrafficConeSkin.ENTRY.equals(HatClientState.entryOf(OWNER))) {
                started = false;
                client.setScreen(new HatCompatibilitySmoke());
            } else if (++waiting > 600) throw new AssertionError("Hat smoke did not receive equipment snapshots");
        });
    }

    @Override protected void init() {
        subject = new RemotePlayer(minecraft.level, new GameProfile(SUBJECT, "HatSubject"));
        subject.setId(8101);
        subject.setPos(minecraft.player.position());
        verify();
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private void withWorldState(Runnable action) {
        var config = SREClientConfig.instance();
        boolean hide = config.hideAllHats, own = config.showOwnHatOnly;
        boolean lobby = SRE.isLobby, clientLobby = SREClient.isInLobby;
        boolean creative = minecraft.player.getAbilities().instabuild;
        var mode = minecraft.gameMode.getPlayerMode();
        var playerInfoMode = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID()).getGameMode();
        var modifiers = WorldModifierComponent.KEY.get(minecraft.level);
        try {
            config.hideAllHats = false; config.showOwnHatOnly = false;
            SRE.isLobby = false; SREClient.isInLobby = false;
            minecraft.player.getAbilities().instabuild = false;
            viewerMode(GameType.SURVIVAL);
            subject.setInvisible(false);
            subject.removeEffect(ModEffects.DISGUISE);
            subject.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            subject.getAttribute(Attributes.SCALE).setBaseValue(1);
            action.run();
        } finally {
            config.hideAllHats = hide; config.showOwnHatOnly = own;
            SRE.isLobby = lobby; SREClient.isInLobby = clientLobby;
            minecraft.player.getAbilities().instabuild = creative;
            minecraft.gameMode.setLocalMode(mode);
            playerInfoMode(playerInfoMode);
            modifiers.removeModifier(SUBJECT, SEModifiers.JEB_, false);
            NoellesrolesClient.JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.remove(SUBJECT);
            SREClient.PLAYER_PSYCHO_CACHE.remove(SUBJECT);
            subject.setInvisible(false); subject.removeEffect(ModEffects.DISGUISE);
            subject.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        }
    }

    private void viewerMode(GameType mode) {
        minecraft.gameMode.setLocalMode(mode);
        playerInfoMode(mode);
    }

    // AbstractClientPlayer reads tab-list PlayerInfo, not the local controller's mode.
    // Test-only reflection keeps both copies consistent without changing production access.
    private void playerInfoMode(GameType mode) {
        try {
            var setter = net.minecraft.client.multiplayer.PlayerInfo.class.getDeclaredMethod("setGameMode", GameType.class);
            setter.setAccessible(true);
            setter.invoke(minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID()), mode);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Cannot set smoke observer mode", error);
        }
    }

    private void shuffle(UUID owner) {
        WorldModifierComponent.KEY.get(minecraft.level).addModifier(SUBJECT, SEModifiers.JEB_, false);
        NoellesrolesClient.JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.put(SUBJECT, owner);
    }

    private Counters drawCounts() {
        var counters = new Counters();
        var renderer = (PlayerRenderer) minecraft.getEntityRenderDispatcher().getRenderer(subject);
        renderer.render(subject, 0, 0, new PoseStack(), counters, 15728880);
        return counters;
    }

    private void verify() {
        require(com.habitrain.lottery.client.SkinClient.hasModel("hat", "spring_hat"), "Spring model missing from wardrobe");
        require(com.habitrain.lottery.client.SkinClient.hasModel("hat", "traffic_cone"), "Cone model missing from wardrobe");
        for (String id : new String[]{"spring_hat", "traffic_cone"}) {
            var definition = com.habitrain.lottery.api.skin.HabiSkinApi.find("hat", id).orElseThrow();
            var model = com.habitrain.lottery.client.SkinClient.bakedModel(definition.model());
            require(model != null && !model.getQuads(null, null, net.minecraft.util.RandomSource.create()).isEmpty(),
                    "Static inventory model has no baked geometry: " + id);
        }
        withWorldState(() -> {
            require(SpringHatSkin.ENTRY.equals(HatAppearanceResolver.virtualEntry(subject)), "Missing virtual spring");
            require(drawCounts().hatVertices > 0, "Virtual spring layer emitted no geometry");
            shuffle(OWNER);
            require(TrafficConeSkin.ENTRY.equals(HatAppearanceResolver.virtualEntry(subject)), "Jeb kept subject hat");
            var spring = SkinItems.styled("hat", "spring_hat");
            require(TrafficConeSkin.matches(HatAppearanceResolver.physicalStack(subject, spring)), "Physical hat did not follow jeb");
            require(drawCounts().hatVertices > 0, "Shuffled virtual hat emitted no geometry");
            shuffle(EMPTY_OWNER);
            require(HatAppearanceResolver.virtualEntry(subject) == null, "Unknown owner leaked real virtual hat");
            require(HatAppearanceResolver.physicalStack(subject, spring).isEmpty(), "Unknown owner leaked physical hat");
            require(drawCounts().hatVertices == 0, "Unknown owner still emitted hat geometry");
        });
        withWorldState(() -> {
            var config = SREClientConfig.instance();
            config.hideAllHats = true;
            require(HatAppearanceResolver.virtualEntry(subject) == null, "Hide-all ignored by virtual layer");
            subject.setItemSlot(EquipmentSlot.HEAD, SkinItems.styled("hat", "spring_hat"));
            require(drawCounts().hatVertices == 0, "Hide-all ignored by real head layer");
            config.hideAllHats = false; config.showOwnHatOnly = true;
            require(HatAppearanceResolver.virtualEntry(subject) == null, "Own-only showed other hat");
            require(HatAppearanceResolver.virtualEntry(minecraft.player) != null, "Own-only hid own hat");
        });
        withWorldState(() -> {
            subject.addEffect(new MobEffectInstance(ModEffects.DISGUISE, 200));
            require(HatAppearanceResolver.virtualEntry(subject) == null, "Disguise leaked virtual hat");
            subject.setItemSlot(EquipmentSlot.HEAD, SkinItems.styled("hat", "traffic_cone"));
            require(drawCounts().hatVertices == 0, "Disguise leaked real cone");
            subject.removeEffect(ModEffects.DISGUISE);
            SREClient.PLAYER_PSYCHO_CACHE.put(SUBJECT, true);
            require(HatAppearanceResolver.virtualEntry(subject) == null, "Fixed appearance leaked virtual hat");
            require(drawCounts().hatVertices == 0, "Fixed appearance leaked physical hat");
        });
        withWorldState(() -> {
            var roles = SREClient.gameComponent.getRoles();
            var viewerId = minecraft.player.getUUID();
            var previousRole = roles.put(viewerId, ModRoles.AMON);
            var amon = AmonPlayerComponent.KEY.get(minecraft.player);
            var previousTarget = amon.clientPossessTarget;
            try {
                amon.clientPossessTarget = SUBJECT;
                require(!subject.isInvisible() && subject.isInvisibleTo(minecraft.player), "Amon observer-only rule was not active");
                require(HatAppearanceResolver.virtualEntry(subject) == null, "Amon target leaked virtual hat");
                subject.setItemSlot(EquipmentSlot.HEAD, SkinItems.styled("hat", "spring_hat"));
                require(drawCounts().hatVertices == 0, "Amon target leaked physical hat");
            } finally {
                amon.clientPossessTarget = previousTarget;
                if (previousRole == null) roles.remove(viewerId); else roles.put(viewerId, previousRole);
            }
        });
        withWorldState(() -> {
            for (String id : new String[]{"spring_hat", "traffic_cone"}) {
                subject.setItemSlot(EquipmentSlot.HEAD, SkinItems.styled("hat", id));
                require(drawCounts().hatVertices > 0, "Physical " + id + " was not rendered");
                subject.setInvisible(true);
                require(subject.isInvisibleTo(minecraft.player), "Forbidden observer could still see invisible body");
                require(drawCounts().hatVertices == 0, "Invisible " + id + " fell back to visible geometry");
                viewerMode(GameType.CREATIVE);
                require(!subject.isInvisibleTo(minecraft.player), "Allowed creative observer did not see body");
                require(HatAppearanceResolver.view(subject).opacity() == .15F, "Visible invisible hat did not inherit body alpha");
                var translucent = drawCounts();
                require(translucent.hatVertices > 0 && translucent.maxHatAlpha == 38, "Invisible hat alpha pipeline is incorrect");
                subject.setInvisible(false); viewerMode(GameType.SURVIVAL);
            }
            subject.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            subject.getAttribute(Attributes.SCALE).setBaseValue(1);
            float normalHeight = drawCounts().hatHeight();
            for (double scale : new double[]{.4, 1, 2}) {
                subject.getAttribute(Attributes.SCALE).setBaseValue(scale);
                var scaled = drawCounts();
                require(scaled.hatVertices > 0, "Scaled virtual spring did not render: " + scale);
                require(Math.abs(scaled.hatHeight() - normalHeight * scale) < .001,
                        "Hat geometry did not inherit body scale: " + scale);
            }
            SREClientConfig.instance().hideAllHats = true;
            subject.setItemSlot(EquipmentSlot.HEAD, SkinItems.styled("hat", "traffic_cone"));
            WardrobePreviewMotion.render(() -> {
                require(HatAppearanceResolver.virtualEntry(subject) == null, "Wardrobe overlaid equipped virtual hat");
                require(TrafficConeSkin.matches(HatAppearanceResolver.physicalStack(subject, subject.getItemBySlot(EquipmentSlot.HEAD))),
                        "Wardrobe hid selected head stack");
                require(drawCounts().hatVertices > 0, "Wardrobe selected cone emitted no geometry");
            });
        });
        HabitrainSkinsMod.LOGGER.info("HAT_COMPATIBILITY_OK: {} actual client checks", checks);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        graphics.fill(0, 0, width, height, 0xFF191E22);
        graphics.drawCenteredString(font, "HAT COMPATIBILITY / " + checks + " CHECKS PASSED", width / 2, 8, 0xFFFFDB93);
        String[] labels = {"VIRTUAL SPRING", "JEB / OWNER CONE", "HIDE ALL", "PHYSICAL SPRING", "INVISIBLE / HIDDEN",
                "INVISIBLE / ALLOWED", "SCALE 0.4", "SCALE 2.0", "WARDROBE / SELECTED"};
        for (int i = 0; i < labels.length; i++) {
            final int scene = i;
            int x = width * (2 * (i % 3) + 1) / 6;
            int y = 24 + (height - 42) * (2 * (i / 3) + 1) / 6;
            withWorldState(() -> {
                if (scene == 1) shuffle(OWNER);
                if (scene == 2) SREClientConfig.instance().hideAllHats = true;
                if (scene >= 3 && scene <= 5) subject.setItemSlot(EquipmentSlot.HEAD, SkinItems.styled("hat", "spring_hat"));
                if (scene == 4 || scene == 5) subject.setInvisible(true);
                if (scene == 5) viewerMode(GameType.CREATIVE);
                if (scene == 6) subject.getAttribute(Attributes.SCALE).setBaseValue(.4);
                if (scene == 7) subject.getAttribute(Attributes.SCALE).setBaseValue(2);
                Runnable draw = () -> InventoryScreen.renderEntityInInventory(graphics, x, y + 26,
                        Math.min(width / 15F, (height - 42) / 22F), new org.joml.Vector3f(),
                        new org.joml.Quaternionf().rotateZ((float)Math.PI), null, subject);
                if (scene == 8) {
                    SREClientConfig.instance().hideAllHats = true;
                    subject.setItemSlot(EquipmentSlot.HEAD, SkinItems.styled("hat", "traffic_cone"));
                    WardrobePreviewMotion.render(draw);
                } else draw.run();
                graphics.flush();
            });
            graphics.drawCenteredString(font, labels[i], x, y + 33, 0xFFD9BC8A);
        }
        if (++frames == 40) Screenshot.grab(minecraft.gameDirectory, "hat-compatibility.png", minecraft.getMainRenderTarget(), message -> {});
        if (frames == 65) minecraft.stop();
    }

    private static final class Counters implements MultiBufferSource {
        int hatVertices, maxHatAlpha;
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        float hatHeight() { return maxY - minY; }
        public VertexConsumer getBuffer(RenderType type) {
            boolean hat = type.toString().contains("spring_hat.png") || type.toString().contains("textures/atlas/blocks.png");
            return new VertexConsumer() {
                public VertexConsumer addVertex(float x, float y, float z) {
                    if (hat) { hatVertices++; minY = Math.min(minY, y); maxY = Math.max(maxY, y); }
                    return this;
                }
                public VertexConsumer setColor(int r, int g, int b, int a) { if (hat) maxHatAlpha = Math.max(maxHatAlpha, a); return this; }
                public VertexConsumer setUv(float u, float v) { return this; }
                public VertexConsumer setUv1(int u, int v) { return this; }
                public VertexConsumer setUv2(int u, int v) { return this; }
                public VertexConsumer setNormal(float x, float y, float z) { return this; }
            };
        }
    }
}
