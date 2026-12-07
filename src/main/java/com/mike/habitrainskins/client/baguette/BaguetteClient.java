package com.mike.habitrainskins.client.baguette;

import com.mike.habitrainskins.BaguetteSkin;
import com.mike.habitrainskins.client.WardrobePreviewMotion;
import com.mike.habitrainskins.effect.BaguetteEffects;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** Client-local particles: no dropped items, server entities, or per-tick network traffic. */
public final class BaguetteClient {
    private record Hand(int entityId, boolean left) { }
    private record Anchor(Player player, ItemStack stack, Vec3 point, long tick) { }
    private static final Map<Hand, Anchor> ANCHORS = new HashMap<>();
    private static final ArrayDeque<BreadCrumbParticle> PARTICLES = new ArrayDeque<>();
    private static final CrumbBudget BUDGET = new CrumbBudget();
    private static final ThreadLocal<LivingEntity> OWNER = new ThreadLocal<>();
    private static final ThreadLocal<Vector3f> SCRATCH_POINT = ThreadLocal.withInitial(Vector3f::new);
    private static ClientLevel currentLevel;
    private static boolean worldRendering;
    private BaguetteClient() { }

    public static LivingEntity owner(LivingEntity entity) {
        LivingEntity previous = OWNER.get();
        if (entity == null) OWNER.remove();
        else OWNER.set(entity);
        return previous;
    }

    public static void register() {
        ParticleFactoryRegistry.getInstance().register(BaguetteEffects.CRUMB, sprites ->
                (type, level, x, y, z, vx, vy, vz) -> {
                    ensureLevel(level);
                    Minecraft client = Minecraft.getInstance();
                    if (client.gameRenderer.getMainCamera().getPosition().distanceToSqr(x, y, z) > 32 * 32)
                        return null;
                    PARTICLES.removeIf(p -> !p.isAlive());
                    if (!BUDGET.admit(level.getGameTime(), PARTICLES.size(), client.options.particles().get().getId()))
                        return null;
                    BreadCrumbParticle particle = new BreadCrumbParticle(level, x, y, z, vx, vy, vz, sprites);
                    PARTICLES.addLast(particle);
                    return particle;
                });
        WorldRenderEvents.START.register(context -> worldRendering = true);
        WorldRenderEvents.END.register(context -> worldRendering = false);
        ClientTickEvents.END_CLIENT_TICK.register(BaguetteClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ensureLevel(null));
        net.fabricmc.fabric.api.resource.ResourceManagerHelper.get(net.minecraft.server.packs.PackType.CLIENT_RESOURCES)
                .registerReloadListener(new net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener() {
                    @Override public net.minecraft.resources.ResourceLocation getFabricId() {
                        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("habitrain_skins", "bread_crumb_reset");
                    }
                    @Override public void onResourceManagerReload(net.minecraft.server.packs.resources.ResourceManager manager) {
                        Minecraft.getInstance().execute(() -> ensureLevel(null));
                    }
                });
    }

    private static void ensureLevel(ClientLevel level) {
        if (currentLevel == level) return;
        PARTICLES.forEach(BreadCrumbParticle::remove);
        PARTICLES.clear(); ANCHORS.clear(); BUDGET.clear();
        currentLevel = level;
    }

    /** Called after the actual display transform, before ItemRenderer's -0.5 centering. */
    public static void capture(ItemStack stack, ItemDisplayContext context, boolean left, PoseStack pose) {
        Minecraft client = Minecraft.getInstance();
        LivingEntity owner = OWNER.get();
        if (!(owner instanceof Player player) || client.level == null || client.screen != null || client.isPaused()
                || WardrobePreviewMotion.rendering()
                || player.isInvisible() || player.isSpectator() || !player.isAlive()
                || player.level() != client.level || !BaguetteModels.isHand(context)) return;
        if (context.firstPerson()) {
            if (owner != client.player || !client.options.getCameraType().isFirstPerson()) return;
        } else if (!worldRendering) return; // Wardrobe / inventory renders must never shed into the world.
        ensureLevel(client.level);
        var camera = client.gameRenderer.getMainCamera();
        // A point on the loaf surface, kept below even the last stage's broken tip.
        Vector3f point = pose.last().pose().transformPosition(SCRATCH_POINT.get().set(.025f, .02f, -.075f));
        if (context.firstPerson()) point.rotate(camera.rotation());
        Vec3 position = camera.getPosition().add(point.x, point.y, point.z);
        if (position.distanceToSqr(player.position()) > 3.5 * 3.5) return;
        if (position.distanceToSqr(camera.getPosition()) > 24 * 24) return;
        ANCHORS.put(new Hand(player.getId(), left), new Anchor(player, stack, position, client.level.getGameTime()));
    }

    private static void tick(Minecraft client) {
        ensureLevel(client.level);
        if (client.level == null || client.isPaused()) return;
        PARTICLES.removeIf(p -> !p.isAlive());
        long now = client.level.getGameTime();
        ANCHORS.entrySet().removeIf(entry -> now - entry.getValue().tick() > 2);
        if (client.screen != null) return;
        ANCHORS.forEach((hand, anchor) -> {
            Player player = anchor.player();
            if (player.isRemoved() || !player.isAlive() || player.isInvisible() || player.isSpectator()
                    || !BaguetteSkin.matches(anchor.stack())) return;
            ItemStack expected = (hand.left() == (player.getMainArm() == HumanoidArm.LEFT))
                    ? player.getMainHandItem() : player.getOffhandItem();
            if (expected != anchor.stack()) return;
            if (Math.floorMod(now + hand.entityId() * 3L + (hand.left() ? 6 : 0), CrumbBudget.EMISSION_INTERVAL) != 0) return;
            Vec3 p = anchor.point();
            var random = client.level.random;
            client.level.addParticle(BaguetteEffects.CRUMB, p.x, p.y, p.z,
                    (random.nextDouble() - .5) * .025, -.015, (random.nextDouble() - .5) * .025);
        });
    }
}
