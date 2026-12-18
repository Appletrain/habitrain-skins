package com.mike.habitrainskins.client.wand;

import com.habitrain.lottery.api.skin.client.CustomSkinRenderPipeline;
import com.mike.habitrainskins.AstralWandSkin;
import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.client.PoseMath;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.List;
import org.joml.Vector3f;

/** 所有光点在真实手持模型的局部坐标中绘制，双视角/双手不会发生世界坐标漂移。 */
public final class AstralWandRenderer {
    private static final ItemStack PART_STACK = new ItemStack(Items.STICK);
    private static final List<ResourceLocation> PARTS = List.of("body", "core", "ring_inner", "ring_outer").stream()
            .map(name -> ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID,
                    "item/skins/knife/astral_wand_parts/" + name)).toList();
    private static final RenderType GLOW = RenderType.entityTranslucentEmissive(
            ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "textures/effect/astral_star.png"));
    private static final RenderType CRYSTAL_CUTOUT = RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS);
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private static final class Scratch {
        final BakedModel[] models = new BakedModel[PARTS.size()];
        final RandomSource random = RandomSource.create(42);
    }

    private AstralWandRenderer() { }

    public static void register() { ModelLoadingPlugin.register(ctx -> PARTS.forEach(ctx::addModels)); }

    public static boolean render(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context,
            boolean left, PoseStack poses, MultiBufferSource buffers, int light, int overlay, BakedModel original) {
        if (!AstralWandSkin.matches(stack) || !isHand(context)) return false;
        var owner = AstralWandAnimation.entity();
        if (owner != null) {
            if (owner.isInvisible()) return false;
            if (!CustomSkinRenderPipeline.client().resolve(owner).allowsOwnSkinFor("knife")) return false;
        }
        Minecraft client = Minecraft.getInstance();
        BakedModel base = CustomSkinRenderPipeline.client().model(stack, true, original);
        float partial = client.getTimer().getGameTimeDeltaPartialTick(false);
        return renderPose(renderer, context, left, poses, buffers, light, overlay, base,
                AstralWandAnimation.pose(stack, left, partial), AstralWandAnimation.time(partial));
    }

    static boolean renderPose(ItemRenderer renderer, ItemDisplayContext context, boolean left,
            PoseStack poses, MultiBufferSource buffers, int light, int overlay, BakedModel base,
            WandTimeline.Pose motion, float t) {
        Minecraft client = Minecraft.getInstance();
        Scratch scratch = SCRATCH.get();
        BakedModel[] models = scratch.models;
        for (int i = 0; i < models.length; i++) {
            models[i] = client.getModelManager().getModel(PARTS.get(i));
            if (CustomSkinRenderPipeline.client().isMissing(models[i])) return false;
        }
        float sign = left ? -1 : 1;
        poses.pushPose();
        try {
            base.getTransforms().getTransform(context).apply(left, poses);
            // Grip anchor (8,4,8): the shaft never slides out of the hand during a flourish.
            poses.translate(0, -0.25, 0);
            // The wrist carries the authored staff angle: lag, snap and twirls happen here.
            boolean firstPerson = FirstPersonMode.isFirstPersonPass() || context.firstPerson();
            poses.mulPose(Axis.ZP.rotationDegrees(sign * (.6f * (float)Math.sin(t * 0.075)
                    + WandArmPose.wristRollDegrees(firstPerson, motion))));
            poses.mulPose(Axis.XP.rotationDegrees(WandArmPose.wristPitchDegrees(firstPerson, motion)));
            poses.translate(0, 0.25, 0);
            renderer.render(PART_STACK, ItemDisplayContext.NONE, false, poses, buffers, light, overlay, models[0]);
            for (int i = 1; i < models.length; i++) {
                poses.pushPose();
                try {
                    // ItemRenderer applies -0.5 inside each part's draw; pivot is crystal centre.
                    float pivotY = i == 1 ? WandMagicGeometry.CRYSTAL_Y : 4.05f / 16;
                    poses.translate(0, pivotY, 0);
                    if (i == 1) {
                        poses.translate(0, WandMagicGeometry.crystalY(t, motion.charge()) - pivotY, 0);
                        poses.mulPose(Axis.YP.rotationDegrees(motion.rotorAngle(1.8f)));
                        float scale = 1 + .08f * motion.charge() + .12f * motion.burst();
                        poses.scale(scale, scale, scale);
                    } else {
                        float angle = motion.rotorAngle(i == 2 ? 2.2f : -1.35f);
                        poses.mulPose(Axis.YP.rotationDegrees(angle));
                        poses.mulPose(Axis.XP.rotationDegrees((i == 2 ? 35 : -30) * (1 - motion.charge())
                                + (i == 2 ? 72 : -68) * motion.charge()));
                        float scale = 1 - .10f * motion.charge() + .24f * motion.burst() + .3f * motion.flare();
                        poses.scale(scale, scale, scale);
                    }
                    poses.translate(0, -pivotY, 0);
                    if (i == 1) renderCrystal(models[i], poses, buffers, motion.charge(), scratch.random);
                    else renderer.render(PART_STACK, ItemDisplayContext.NONE, false, poses, buffers,
                            light, overlay, models[i]);
                } finally {
                    poses.popPose();
                }
            }
            drawMagic(poses, buffers, t, motion);
        } finally { poses.popPose(); }
        return true;
    }

    private static void renderCrystal(BakedModel model, PoseStack poses, MultiBufferSource buffers,
            float charge, RandomSource random) {
        VertexConsumer out = buffers.getBuffer(CRYSTAL_CUTOUT);
        Vector3f baseTint = WandMagicGeometry.crystalColor(false, charge);
        Vector3f accentTint = WandMagicGeometry.crystalColor(true, charge);
        poses.pushPose();
        try {
            poses.translate(-.5, -.5, -.5);
            for (int side = 0; side <= 6; side++) {
                random.setSeed(42);
                Direction face = side == 6 ? null : PoseMath.DIRECTIONS[side];
                for (var quad : model.getQuads(null, face, random)) {
                    Vector3f color = quad.getTintIndex() == 1 ? accentTint : baseTint;
                    out.putBulkData(poses.last(), quad, color.x, color.y, color.z, 1,
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                }
            }
        } finally {
            poses.popPose();
        }
    }

    private static boolean isHand(ItemDisplayContext context) {
        return context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
    }

    private static void drawMagic(PoseStack poses, MultiBufferSource buffers, float t, WandTimeline.Pose motion) {
        VertexConsumer vertices = buffers.getBuffer(GLOW);
        float c = motion.charge();
        float centerY = WandMagicGeometry.crystalY(t, c);
        Vector3f chargeBase = WandMagicGeometry.crystalColor(false, c);
        Vector3f chargeAccent = WandMagicGeometry.crystalColor(true, c);
        PoseStack.Pose lastPose = poses.last();
        for (int i = 0; i < WandMagicGeometry.MOTES; i++) {
            Vector3f mote = WandMagicGeometry.gatheringMote(i, t, c);
            star(vertices, lastPose, mote.x, centerY + mote.y, mote.z,
                    .013f + i % 3 * .003f, .65f * (1 - c) * motion.equip());
            // Once raised, fresh motes keep spiralling inward. Fade each reset at
            // both ends so long holds never leave a static ball of overlapping stars.
            Vector3f streamColor = i % 6 == 0 ? chargeAccent : chargeBase;
            for (int trail = 2; trail >= 0; trail--) {
                float progress = WandMagicGeometry.streamProgress(i, t - trail * .35f);
                Vector3f stream = WandMagicGeometry.streamMote(i, progress);
                float alpha = WandTimeline.smooth(progress / .15f)
                        * (1 - WandTimeline.smooth((progress - .8f) / .2f));
                star(vertices, lastPose, stream.x, centerY + stream.y, stream.z,
                        trail == 0 ? .014f : .009f, alpha * c * (trail == 0 ? .85f : .22f),
                        streamColor.x, streamColor.y, streamColor.z);
            }
        }
        // A release, including a miss, opens a short shell of faceted crystal shards.
        if (motion.burst() > .001f) {
            Vector3f burstBase = WandMagicGeometry.crystalColor(false, 1);
            Vector3f burstAccent = WandMagicGeometry.crystalColor(true, 1);
            for (int i = 0; i < WandMagicGeometry.SHARDS; i++) {
                Vector3f offset = WandMagicGeometry.shard(i, motion.burstTravel(), motion.burstStrength());
                Vector3f color = i % 6 == 0 ? burstAccent : burstBase;
                crystalShard(vertices, lastPose, offset.x, centerY + offset.y, offset.z,
                        (.013f + i % 3 * .003f) * motion.burst(), t * .3f + i, color.x, color.y, color.z);
                star(vertices, lastPose, offset.x, centerY + offset.y, offset.z,
                        .022f, motion.burst() * .65f, color.x, color.y, color.z);
            }
            for (int i = 0; i < 32; i++) {
                double a = i * Math.PI / 16;
                float radius = motion.burstTravel() * .46f;
                star(vertices, lastPose, Math.cos(a) * radius, centerY, Math.sin(a) * radius,
                        .012f, motion.burst() * .65f);
            }
            star(vertices, lastPose, 0, centerY, 0, .11f, motion.burst() * .75f);
        }
        star(vertices, lastPose, 0, centerY, 0, .035f + .02f * c + .06f * motion.flare(), .28f);
        if (motion.flare() > 0) {
            for (int i = 0; i < 36; i++) {
                double a = i * Math.PI / 18 + t * .035;
                double radius = .045 + .46 * motion.wave();
                star(vertices, lastPose, Math.cos(a) * radius, centerY - motion.wave() * .16,
                        Math.sin(a) * radius, .018f, motion.flare() * .85f);
            }
        }
    }

    private static void crystalShard(VertexConsumer out, PoseStack.Pose pose, double x, double y, double z,
            float size, float angle, float cr, float cg, float cb) {
        // Eight triangular faces form a solid elongated octahedron. Duplicate the
        // tip vertex because the shared emissive buffer uses quad primitives.
        for (int half = -1; half <= 1; half += 2) for (int face = 0; face < 4; face++) {
            float shade = .65f + face * .1f;
            float r = cr * shade, g = cg * shade, b = cb * shade;
            for (int corner = 0; corner < 4; corner++) {
                boolean tip = corner >= 2;
                double a = angle + (face + (half > 0 ? corner : 1 - corner)) * Math.PI / 2;
                float px = (float) x + (tip ? 0 : (float) Math.cos(a) * size);
                float py = (float) y + (tip ? half * size * 2.8f : 0);
                float pz = (float) z + (tip ? 0 : (float) Math.sin(a) * size);
                out.addVertex(pose.pose(), px, py, pz).setColor(r, g, b, 1)
                        .setUv(.5f, .5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                        .setNormal(pose, 0, 1, 0);
            }
        }
    }

    private static void star(VertexConsumer out, PoseStack.Pose pose, double x, double y, double z, float s, float alpha) {
        star(out, pose, x, y, z, s, alpha, .48f, .83f, 1.0f);
    }

    private static void star(VertexConsumer out, PoseStack.Pose pose, double x, double y, double z,
            float s, float alpha, float r, float g, float b) {
        if (alpha <= .001f) return;
        // Three intersecting emissive planes retain volume at every camera angle.
        for (int plane = 0; plane < 3; plane++) {
            for (int corner = 0; corner < 4; corner++) {
                float u = corner == 0 || corner == 3 ? -s : s;
                float v = corner < 2 ? -s : s;
                float px = (float) x + (plane == 2 ? 0 : u);
                float py = (float) y + (plane == 1 ? 0 : v);
                float pz = (float) z + (plane == 0 ? 0 : plane == 1 ? v : u);
                out.addVertex(pose.pose(), px, py, pz).setColor(r, g, b, alpha)
                        .setUv(corner == 0 || corner == 3 ? 0 : 1, corner < 2 ? 1 : 0)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                        .setNormal(pose, 0, 1, 0);
            }
        }
    }
}
