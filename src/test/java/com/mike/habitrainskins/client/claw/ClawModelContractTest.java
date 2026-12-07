package com.mike.habitrainskins.client.claw;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Checks the shipped model and texture that both inventory and held views load. */
class ClawModelContractTest {
    private static final Path ROOT = Path.of("src/main/resources/assets/habitrain_skins");

    @Test void cuboidsStayOnCanvasAndKeepTheGripAndRingUsable() throws Exception {
        var model = JsonParser.parseString(Files.readString(
                ROOT.resolve("models/item/skins/knife/emerald_claw.json"))).getAsJsonObject();
        var elements = model.getAsJsonArray("elements");
        assertTrue(elements.size() >= 60 && elements.size() <= 130,
                "pixel detail without a dense smooth mesh");
        boolean fistInsideGrip = false;
        int ringPieces = 0;
        for (var value : elements) {
            var element = value.getAsJsonObject();
            var from = element.getAsJsonArray("from");
            var to = element.getAsJsonArray("to");
            float x0 = from.get(0).getAsFloat(), y0 = from.get(1).getAsFloat();
            float x1 = to.get(0).getAsFloat(), y1 = to.get(1).getAsFloat();
            assertTrue(x1 > x0 && y1 > y0 &&
                    to.get(2).getAsFloat() > from.get(2).getAsFloat());
            for (var coordinate : from) assertTrue(coordinate.getAsFloat() >= 0);
            for (var coordinate : to) assertTrue(coordinate.getAsFloat() <= 16);
            float dx = Math.max(Math.max(x0 - ClawRenderer.RING_X,
                    ClawRenderer.RING_X - x1), 0);
            float dy = Math.max(Math.max(y0 - ClawRenderer.RING_Y,
                    ClawRenderer.RING_Y - y1), 0);
            assertTrue(Math.hypot(dx, dy) > 1.0, "ring opening is obstructed");
            if (x0 <= ClawRenderer.FIST_X && x1 >= ClawRenderer.FIST_X &&
                    y0 <= ClawRenderer.FIST_Y && y1 >= ClawRenderer.FIST_Y)
                fistInsideGrip = true;
            if (y1 < 3.5 && x0 < 8.5) ringPieces++;
            for (var face : element.getAsJsonObject("faces").entrySet()) {
                var uv = face.getValue().getAsJsonObject().getAsJsonArray("uv");
                for (var c : uv)
                    assertTrue(c.getAsFloat() >= 0 && c.getAsFloat() <= 16,
                            "UV coordinates use vanilla 0..16 units");
            }
        }
        assertTrue(fistInsideGrip, "animation pivot must stay in the handle");
        assertTrue(ringPieces >= 15, "the tail ring needs a stepped silhouette");
        assertTrue(Files.exists(ROOT.resolve(
                "models/item/skins/knife/emerald_claw_in_hand.json")));
    }

    @Test void atlasUsesHardEdgedPixelArtAndPreservesEmeraldColours() throws Exception {
        var atlas = ImageIO.read(ROOT.resolve(
                "textures/item/skins/knife/emerald_claw.png").toFile());
        assertNotNull(atlas);
        assertEquals(256, atlas.getWidth());
        assertEquals(256, atlas.getHeight());
        Set<Integer> colours = new HashSet<>();
        for (int y = 0; y < 256; y++) {
            for (int x = 0; x < 256; x++) {
                int colour = atlas.getRGB(x, y);
                colours.add(colour);
                assertEquals(atlas.getRGB(x / 8 * 8, y / 8 * 8), colour,
                        "each 8x8 area is one unblended source pixel");
            }
        }
        assertTrue(colours.size() <= 24, "use a small vanilla-style palette");
        int edge = atlas.getRGB(8, 40), body = atlas.getRGB(128, 40);
        int shadow = atlas.getRGB(208, 40);
        assertTrue(green(body) && green(shadow));
        assertTrue(luma(edge) > luma(body) && luma(body) > luma(shadow),
                "bright mint edge must lead into dark emerald body");
        var shard = ImageIO.read(ROOT.resolve("textures/particle/emerald_shard.png")
                .toFile());
        assertNotNull(shard);
        assertEquals(32, shard.getWidth());
        assertEquals(0, shard.getRGB(0, 0) >>> 24);
    }

    @Test void constantFaceUvsKeepTheSameColourUnderSamplingRounding() throws Exception {
        var atlas = ImageIO.read(ROOT.resolve(
                "textures/item/skins/knife/emerald_claw.png").toFile());
        var model = JsonParser.parseString(Files.readString(
                ROOT.resolve("models/item/skins/knife/emerald_claw.json"))).getAsJsonObject();
        var mesh = JsonParser.parseString(Files.readString(
                ROOT.resolve("geometry/emerald_claw.json"))).getAsJsonObject();
        int checked = 0;
        for (var value : model.getAsJsonArray("elements")) {
            for (var face : value.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
                var uv = face.getValue().getAsJsonObject().getAsJsonArray("uv");
                double u = uv.get(0).getAsDouble(), v = uv.get(1).getAsDouble();
                if (u == uv.get(2).getAsDouble() && v == uv.get(3).getAsDouble()) {
                    assertStableSample(atlas, u, v, "fallback " + face.getKey());
                    checked++;
                }
            }
        }
        for (var value : mesh.getAsJsonArray("quads")) {
            var face = value.getAsJsonObject();
            var vertices = face.getAsJsonArray("vertices");
            double u = vertices.get(0).getAsJsonArray().get(3).getAsDouble();
            double v = vertices.get(0).getAsJsonArray().get(4).getAsDouble();
            boolean constant = true;
            for (var vertex : vertices) {
                var point = vertex.getAsJsonArray();
                constant &= point.get(3).getAsDouble() == u && point.get(4).getAsDouble() == v;
            }
            if (constant) {
                assertStableSample(atlas, u, v, "mesh " + face.get("part").getAsString());
                checked++;
            }
        }
        assertTrue(checked > 100, "exercise the constant colours in both shipped models");
    }

    private static void assertStableSample(java.awt.image.BufferedImage atlas,
            double u, double v, String face) {
        double x = u * atlas.getWidth() / 16, y = v * atlas.getHeight() / 16;
        int expected = atlas.getRGB((int) Math.floor(x), (int) Math.floor(y));
        // A constant UV on a colour boundary can pick either neighbour when
        // perspective interpolation rounds it. Also leave room for filtering.
        for (double dx : new double[]{-.25, 0, .25}) {
            for (double dy : new double[]{-.25, 0, .25}) {
                assertEquals(expected, atlas.getRGB((int) Math.floor(x + dx),
                        (int) Math.floor(y + dy)),
                        face + " changes colour near constant UV " + u + ", " + v);
            }
        }
    }

    private static boolean green(int argb) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        return g > r + 20 && g > b + 10;
    }

    private static int luma(int argb) {
        return ((argb >> 16) & 255) * 3 + ((argb >> 8) & 255) * 6 + (argb & 255);
    }
}
