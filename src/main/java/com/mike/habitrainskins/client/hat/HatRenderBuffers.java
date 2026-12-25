package com.mike.habitrainskins.client.hat;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.inventory.InventoryMenu;

/** Invisible players visible to an allowed observer use the same .15 alpha as the body. */
public final class HatRenderBuffers {
    private static final RenderType BLOCK_ATLAS_TRANSLUCENT = RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS);

    private HatRenderBuffers() { }

    public static MultiBufferSource item(MultiBufferSource source, float opacity) {
        if (opacity >= 1) return source;
        return new TranslucentItemBuffers(source, opacity);
    }

    public static VertexConsumer alpha(VertexConsumer delegate, float opacity) {
        if (opacity >= 1) return delegate;
        return new AlphaVertexConsumer(delegate, opacity);
    }

    private record TranslucentItemBuffers(MultiBufferSource source, float opacity)
            implements com.habitrain.lottery.api.skin.client.asset.SkinRenderTypes.OpacityAwareBufferSource {
        @Override
        public float skinOpacity() {
            return opacity;
        }

        @Override
        public VertexConsumer getBuffer(RenderType requested) {
            // Foil and standalone on-demand translucent skin batches use their own UVs/textures;
            // keep their RenderType intact instead of redirecting them onto BLOCK_ATLAS.
            boolean preserve = requested == RenderType.glint() || requested == RenderType.glintTranslucent()
                    || requested == RenderType.entityGlint() || requested == RenderType.entityGlintDirect()
                    || requested == RenderType.armorEntityGlint()
                    || com.habitrain.lottery.api.skin.client.asset.SkinRenderTypes
                            .isStandaloneTranslucentRenderType(requested);
            return alpha(source.getBuffer(preserve ? requested : BLOCK_ATLAS_TRANSLUCENT), opacity);
        }
    }

    private record AlphaVertexConsumer(VertexConsumer delegate, float opacity) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { delegate.addVertex(x, y, z); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) {
            delegate.setColor(r, g, b, Math.round(a * opacity)); return this;
        }
        @Override public VertexConsumer setUv(float u, float v) { delegate.setUv(u, v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { delegate.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { delegate.setUv2(u, v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { delegate.setNormal(x, y, z); return this; }
    }
}
