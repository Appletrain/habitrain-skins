package com.mike.habitrainskins.client.usp;

import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.client.pistol.ImportedPistol;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.Map;

/** Source-authored first-person view and real player arms for both imported pistols. */
public final class UspRenderer {
    private static final RenderType FLASH_RENDER_TYPE = RenderType.entityTranslucent(
            ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "textures/effect/usp_flash.png"));
    private static final Map<ImportedPistol, RenderType> BODY_TYPES = new EnumMap<>(ImportedPistol.class);
    private static final Map<ImportedPistol, RenderType> ATTACHMENT_TYPES = new EnumMap<>(ImportedPistol.class);
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private static final class Scratch {
        final Matrix3f normalMatrix = new Matrix3f();
        final Vector3f normal = new Vector3f();
        final Matrix4f casingMatrix = new Matrix4f();
    }

    private UspRenderer() { }

    private static RenderType renderType(ImportedPistol pistol, int material) {
        RenderType active = UspPistolModels.activeRenderType(pistol, material);
        if (active != null) {
            return active;
        }
        if (material == 1 && pistol.attachment != null) {
            return ATTACHMENT_TYPES.computeIfAbsent(pistol, p -> RenderType.entityCutoutNoCull(p.attachment));
        }
        return BODY_TYPES.computeIfAbsent(pistol, p -> RenderType.entityCutoutNoCull(p.texture));
    }

    public static boolean firstPerson(AbstractClientPlayer player, PoseStack poses,
                                      MultiBufferSource buffers, int light) {
        if (!player.isAlive() || player.isSpectator()) return false;
        UspRig rig = UspPistolModels.rig(ImportedPistol.of(player.getMainHandItem()));
        if (rig == null) return false;
        var frame = UspAnimation.frame(player);
        renderPose(player, rig, frame, poses, buffers, light, player.getMainArm() == HumanoidArm.LEFT);
        return true;
    }

    /** Shared by the actual hand pass and visual integration checks. */
    public static void renderPose(AbstractClientPlayer player, UspRig rig, UspAnimation.Frame frame,
                                  PoseStack poses, MultiBufferSource buffers, int light, boolean left) {
        Matrix4f[] bones = rig.pose(frame.action(), frame.seconds(), frame.movement(), frame.movementSeconds());
        ImportedPistol pistol = ImportedPistol.of(player.getMainHandItem());
        if (pistol == null) return;
        Scratch scratch = SCRATCH.get();
        poses.pushPose();
        try {
            if (left) poses.scale(-1, 1, 1);
            // Rig matrices use model units, including the original idle-view camera.
            poses.scale(1 / 16f, 1 / 16f, 1 / 16f);
            applyMatrix(poses, rig.firstPersonBasis(), scratch);
            for (int i = 0; i < rig.bones().size(); i++) {
                var bone = rig.bones().get(i);
                if (!rig.visible(bone) || bone.faces().isEmpty()) continue;
                drawBone(poses, buffers, pistol, bone, bones[i],
                        bone.name().endsWith("_illuminated") ? 0xF000F0 : light, scratch);
            }
            drawCasing(poses, buffers, pistol, rig, frame.shotSeconds(), light, scratch);
            // The suppressor and Desert Eagle use their own muzzle anchors and flash sizes.
            if (frame.shotSeconds() >= 0 && frame.shotSeconds() < .045f)
                drawFlash(poses, buffers, pistol, rig, bones, scratch);
            if (!player.isInvisible()) {
                int rightHand = rig.index("righthand_pos");
                if (rightHand >= 0) drawArm(player, poses, buffers, light, bones[rightHand], left, true, scratch);
                int leftHand = rig.index("lefthand_pos");
                if (player.getOffhandItem().isEmpty() && leftHand >= 0)
                    drawArm(player, poses, buffers, light, bones[leftHand], left, false, scratch);
            }
        } finally { poses.popPose(); }
    }

    private static void drawBone(PoseStack poses, MultiBufferSource buffers, ImportedPistol pistol, UspRig.Bone bone,
                                 Matrix4f matrix, int light, Scratch scratch) {
        poses.pushPose();
        try {
            applyMatrix(poses, matrix, scratch);
            VertexConsumer consumer = buffers.getBuffer(renderType(pistol, bone.material()));
            var pose = poses.last().pose();
            Matrix3f normalMatrix = pose.normal(scratch.normalMatrix);
            Vector3f normal = scratch.normal;
            for (var face : bone.faces()) {
                normalMatrix.transform(normal.set(face.normal())).normalize();
                for (float[] vertex : face.vertices()) {
                    consumer.addVertex(pose, vertex[0], vertex[1], vertex[2]).setColor(-1)
                            .setUv(vertex[3], vertex[4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                            .setNormal(normal.x, normal.y, normal.z);
                }
            }
        } finally { poses.popPose(); }
    }

    private static void drawArm(AbstractClientPlayer player, PoseStack poses, MultiBufferSource buffers,
                                int light, Matrix4f anchor, boolean mirror, boolean holding, Scratch scratch) {
        poses.pushPose();
        try {
            applyMatrix(poses, anchor, scratch);
            poses.mulPose(Axis.ZP.rotationDegrees(180));
            poses.scale(16, 16, 16);
            // Swapping the real skin arm also swaps its shoulder/cube coordinates.
            // Reflect those locally before the whole source pose is mirrored.
            if (mirror) poses.scale(-1, 1, 1);
            poses.last().normal().set(poses.last().pose().normal(scratch.normalMatrix));
            PlayerRenderer renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
            if (holding != mirror) renderer.renderRightHand(poses, buffers, light, player);
            else renderer.renderLeftHand(poses, buffers, light, player);
        } finally { poses.popPose(); }
    }

    private static void drawCasing(PoseStack poses, MultiBufferSource buffers, ImportedPistol pistol, UspRig rig,
                                   float seconds, int light, Scratch scratch) {
        if (seconds < 0 || seconds > 1) return;
        Matrix4f origin = rig.shellShootOrigin();
        int bulletIdx = rig.index(pistol.casingBone);
        if (origin == null || bulletIdx < 0) return;
        float t = seconds;
        Matrix4f matrix = scratch.casingMatrix.set(origin)
                .translate(-pistol.casingSpeed * t, -pistol.casingRise * t
                        + (pistol == ImportedPistol.DEAGLE ? 10 : 5) * t * t, pistol.casingForward * t)
                .rotateXYZ(t * 6.28f, -t * (pistol == ImportedPistol.DEAGLE ? 12.57f : 20.94f), t * 1.57f);
        var bullet = rig.bones().get(bulletIdx);
        // Remove the live-magazine hierarchy; the ejecting casing is a local cosmetic.
        matrix.rotateX((float) Math.PI / 2).scale(.85f);
        drawBone(poses, buffers, pistol, bullet, matrix, light, scratch);
    }

    private static void drawFlash(PoseStack poses, MultiBufferSource buffers, ImportedPistol pistol,
                                  UspRig rig, Matrix4f[] bones, Scratch scratch) {
        int flashIdx = rig.index(pistol.flashBone);
        if (flashIdx < 0) return;
        poses.pushPose();
        try {
            applyMatrix(poses, bones[flashIdx], scratch);
            poses.translate(0, 0, -pistol.flashOffset);
            VertexConsumer consumer = buffers.getBuffer(FLASH_RENDER_TYPE);
            var matrix = poses.last().pose();
            for (int i = 0; i < 4; i++) {
                float x = (i == 0 || i == 3) ? -pistol.flashSize : pistol.flashSize;
                float y = i < 2 ? -pistol.flashSize : pistol.flashSize;
                consumer.addVertex(matrix, x, y, 0).setColor(255, 225, 150, 220)
                        .setUv(i == 0 || i == 3 ? 0 : 1, i < 2 ? 1 : 0)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0, 0, 1);
            }
        } finally { poses.popPose(); }
    }

    private static void applyMatrix(PoseStack poses, Matrix4f matrix, Scratch scratch) {
        poses.last().pose().mul(matrix);
        poses.last().normal().set(poses.last().pose().normal(scratch.normalMatrix));
    }
}
