package com.mike.habitrainskins.client;

import com.mike.habitrainskins.client.back.AwpBackModels;
import com.mike.habitrainskins.client.usp.UspPistolModels;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.renderer.v1.model.WrapperBakedModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.BakedModel;

import java.lang.reflect.Field;

/**
 * Dispatches high-resolution 3D skin meshes (AWP back models & USP-S/Deagle item models)
 * directly to standalone GPU textures via {@code RenderType.entityCutoutNoCull}, keeping
 * multi-megapixel gun/scope sheets out of {@code blocks.png-atlas} with zero visual loss.
 */
public final class StandaloneMeshRenderDispatcher {
    private static final int MAX_UNWRAP_DEPTH = 16;
    private static final ClassValue<Field> ANIMATED_DELEGATE_FIELD = new ClassValue<>() {
        @Override
        protected Field computeValue(Class<?> type) {
            if (!type.getName().endsWith("$AnimatedBakedModel")) {
                return null;
            }
            try {
                Field field = type.getDeclaredField("delegate");
                field.setAccessible(true);
                return field;
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }
    };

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
        return false;
    }

    public static BakedModel unwrap(BakedModel model) {
        BakedModel current = model;
        for (int depth = 0; depth < MAX_UNWRAP_DEPTH && current != null; depth++) {
            if (current instanceof AwpBackModels || current instanceof UspPistolModels) {
                return current;
            }
            if (current instanceof WrapperBakedModel wrapper) {
                BakedModel inner = wrapper.getWrappedModel();
                if (inner != null && inner != current) {
                    current = inner;
                    continue;
                }
            }
            Field field = ANIMATED_DELEGATE_FIELD.get(current.getClass());
            if (field != null) {
                try {
                    Object inner = field.get(current);
                    if (inner instanceof BakedModel unwrapped && unwrapped != current) {
                        current = unwrapped;
                        continue;
                    }
                } catch (IllegalAccessException ignored) { }
            }
            break;
        }
        return current;
    }
}
