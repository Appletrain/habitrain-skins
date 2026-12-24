package com.mike.habitrainskins.client.knife;

import com.mike.habitrainskins.HabitrainSkinsMod;
import com.mike.habitrainskins.McsKnifeSkins;
import com.mojang.blaze3d.vertex.PoseStack;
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

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Source camera, knife mesh and real skin arms share the same blended rig pose. */
public final class McsKnifeRenderer {
    private static final Map<String, RenderType> RENDER_TYPES = new ConcurrentHashMap<>();
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private static final class Scratch {
        final Matrix3f normalMatrix = new Matrix3f();
        final Vector3f normal = new Vector3f();
    }

    private McsKnifeRenderer() { }

    private static RenderType renderType(String id) {
        RenderType active = McsKnifeModels.activeRenderType(id);
        if (active != null) {
            return active;
        }
        return RENDER_TYPES.computeIfAbsent(id, key -> RenderType.entityCutoutNoCull(
                ResourceLocation.fromNamespaceAndPath(HabitrainSkinsMod.MOD_ID, "textures/item/skins/knife/" + key + ".png")));
    }

    public static boolean firstPerson(AbstractClientPlayer player, float partial, PoseStack poses,
                                      MultiBufferSource buffers, int light) {
        String id = McsKnifeSkins.id(player.getMainHandItem());
        McsKnifeRig rig = McsKnifeModels.rig(id);
        if (rig == null || !player.isAlive() || player.isSpectator()) return false;
        renderPose(player, id, rig, McsKnifeAnimation.frame(player, partial), poses, buffers, light,
                player.getMainArm() == HumanoidArm.LEFT);
        return true;
    }

    public static void renderPose(AbstractClientPlayer player, String id, McsKnifeRig rig,
                                  McsKnifeTimeline.Frame frame, PoseStack poses, MultiBufferSource buffers,
                                  int light, boolean left) {
        Matrix4f[] bones = rig.pose(frame);
        Scratch scratch = SCRATCH.get();
        poses.pushPose();
        try {
            if (left) poses.scale(-1, 1, 1);
            poses.scale(1 / 16f, 1 / 16f, 1 / 16f);
            apply(poses, rig.source().firstPersonBasis(), scratch);
            var consumer = buffers.getBuffer(renderType(id));
            Vector3f normal = scratch.normal;
            for (int i = 0; i < bones.length; i++) {
                var bone = rig.source().bones().get(i);
                if (bone.faces().isEmpty()) continue;
                poses.pushPose();
                try {
                    apply(poses, bones[i], scratch);
                    var matrix = poses.last().pose();
                    var normalMatrix = matrix.normal(scratch.normalMatrix);
                    for (var face : bone.faces()) {
                        normalMatrix.transform(normal.set(face.normal())).normalize();
                        for (float[] v : face.vertices()) consumer.addVertex(matrix, v[0], v[1], v[2]).setColor(-1)
                                .setUv(v[3], v[4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                                .setNormal(normal.x, normal.y, normal.z);
                    }
                } finally { poses.popPose(); }
            }
            if (!player.isInvisible()) {
                int rightHand = rig.source().index("righthand_pos");
                if (rightHand >= 0) arm(player, poses, buffers, light, bones[rightHand], left, true, scratch);
                int leftHand = rig.source().index("lefthand_pos");
                if (player.getOffhandItem().isEmpty() && leftHand >= 0)
                    arm(player, poses, buffers, light, bones[leftHand], left, false, scratch);
            }
        } finally { poses.popPose(); }
    }

    private static void arm(AbstractClientPlayer player, PoseStack poses, MultiBufferSource buffers,
                             int light, Matrix4f anchor, boolean mirror, boolean holding, Scratch scratch) {
        poses.pushPose();
        try {
            apply(poses, anchor, scratch);
            poses.mulPose(Axis.ZP.rotationDegrees(180));
            poses.scale(16, 16, 16);
            if (mirror) poses.scale(-1, 1, 1);
            poses.last().normal().set(poses.last().pose().normal(scratch.normalMatrix));
            var renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
            if (holding != mirror) renderer.renderRightHand(poses, buffers, light, player);
            else renderer.renderLeftHand(poses, buffers, light, player);
        } finally { poses.popPose(); }
    }

    private static void apply(PoseStack poses, Matrix4f matrix, Scratch scratch) {
        poses.last().pose().mul(matrix);
        poses.last().normal().set(poses.last().pose().normal(scratch.normalMatrix));
    }
}
