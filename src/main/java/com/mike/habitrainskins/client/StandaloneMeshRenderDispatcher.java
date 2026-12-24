package com.mike.habitrainskins.client;

import com.mike.habitrainskins.client.back.AwpBackModels;
import com.mike.habitrainskins.client.claw.ClawMeshModel;
import com.mike.habitrainskins.client.knife.McsKnifeModels;
import com.mike.habitrainskins.client.usp.UspPistolModels;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.renderer.v1.model.WrapperBakedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.BakedModel;

/**
 * Dispatches on-demand 3D custom skin meshes (AWP back models, USP-S/Deagle, MCS2 knives,
 * and Emerald Claw) directly to standalone GPU textures via {@code RenderType.entityCutoutNoCull},
 * keeping multi-megapixel sheets out of {@code blocks.png-atlas} with zero visual loss.
 */
public final class StandaloneMeshRenderDispatcher {
    private static final int MAX_UNWRAP_DEPTH = 16;
    private StandaloneMeshRenderDispatcher() { }

    public static boolean tryRender(
            BakedModel model, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        if (model == null) return false;
        BakedModel target = unwrap(model);
        if (target instanceof AwpBackModels awp) {
            awp.renderStandalone(poses, buffers, light, overlay);
            return true;
        }
        if (target instanceof UspPistolModels pistol) {
            pistol.renderStandalone(poses, buffers, light, overlay);
            return true;
        }
        if (target instanceof McsKnifeModels knife) {
            knife.renderStandalone(poses, buffers, light, overlay);
            return true;
        }
        if (target instanceof ClawMeshModel claw) {
            claw.renderStandalone(poses, buffers, light, overlay);
            return true;
        }
        return false;
    }

    public static BakedModel unwrap(BakedModel model) {
        BakedModel current = model;
        for (int depth = 0; depth < MAX_UNWRAP_DEPTH && current != null; depth++) {
            if (current instanceof AwpBackModels
                    || current instanceof UspPistolModels
                    || current instanceof McsKnifeModels
                    || current instanceof ClawMeshModel) {
                return current;
            }
            if (current instanceof WrapperBakedModel wrapper) {
                BakedModel inner = wrapper.getWrappedModel();
                if (inner != null && inner != current) {
                    current = inner;
                    continue;
                }
            }
            break;
        }
        return current;
    }
}
