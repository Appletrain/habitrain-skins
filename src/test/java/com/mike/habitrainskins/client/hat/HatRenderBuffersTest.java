package com.mike.habitrainskins.client.hat;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HatRenderBuffersTest {
    @Test void translucentHatPreservesRgbAndAttenuatesAlpha() {
        var target = new Recorder();
        HatRenderBuffers.alpha(target, .15F).setColor(12, 34, 56, 200);
        assertArrayEquals(new int[]{12, 34, 56, 30}, target.color);
    }
    @Test void packedAndFloatColorsAlsoRespectObserverAlpha() {
        var target = new Recorder();
        var consumer = HatRenderBuffers.alpha(target, .15F);
        consumer.setColor(0xFF123456);
        assertArrayEquals(new int[]{0x12, 0x34, 0x56, 38}, target.color);
        consumer.setColor(1F, 0F, 0F, 1F);
        assertArrayEquals(new int[]{255, 0, 0, 38}, target.color);
    }
    @Test void wrapperKeepsVertexGeometryTextureLightAndNormals() {
        var target = new Recorder();
        var consumer = HatRenderBuffers.alpha(target, .15F);
        assertSame(consumer, consumer.addVertex(1, 2, 3).setUv(.2F, .3F)
                .setUv1(4, 5).setUv2(6, 7).setNormal(0, 1, 0));
        assertEquals(5, target.forwarded);
        assertSame(target, HatRenderBuffers.alpha(target, 1));
    }
    private static final class Recorder implements VertexConsumer {
        int[] color;
        int forwarded;
        public VertexConsumer addVertex(float x, float y, float z) { forwarded++; return this; }
        public VertexConsumer setColor(int r, int g, int b, int a) { color = new int[]{r,g,b,a}; return this; }
        public VertexConsumer setUv(float u, float v) { forwarded++; return this; }
        public VertexConsumer setUv1(int u, int v) { forwarded++; return this; }
        public VertexConsumer setUv2(int u, int v) { forwarded++; return this; }
        public VertexConsumer setNormal(float x, float y, float z) { forwarded++; return this; }
    }
}
