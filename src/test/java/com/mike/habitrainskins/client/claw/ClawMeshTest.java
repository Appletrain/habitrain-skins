package com.mike.habitrainskins.client.claw;

import com.google.gson.JsonParser;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ClawMeshTest {
    @Test void pixelMeshMatchesTheFallbackAndKeepsTheRingOpen() throws Exception {
        var root = Path.of("src/main/resources/assets/habitrain_skins");
        var mesh = JsonParser.parseString(Files.readString(
                root.resolve("geometry/emerald_claw.json"))).getAsJsonObject();
        var model = JsonParser.parseString(Files.readString(
                root.resolve("models/item/skins/knife/emerald_claw.json"))).getAsJsonObject();
        var quads = mesh.getAsJsonArray("quads");
        assertEquals(2, mesh.get("format").getAsInt());
        assertEquals(model.getAsJsonArray("elements").size() * 6, quads.size(),
                "shipping mesh and vanilla fallback must use the same cuboids");
        assertTrue(quads.size() < 800, "keep the pixel model cheap to bake");

        int bladeFront = 0, bladeBack = 0, ring = 0;
        for (var entry : quads) {
            var face = entry.getAsJsonObject();
            var points = face.getAsJsonArray("vertices");
            Vector3f[] p = new Vector3f[4];
            for (int i = 0; i < 4; i++) {
                var v = points.get(i).getAsJsonArray();
                for (var coordinate : v)
                    assertTrue(coordinate.getAsFloat() >= 0 && coordinate.getAsFloat() <= 16);
                p[i] = new Vector3f(v.get(0).getAsFloat(), v.get(1).getAsFloat(),
                        v.get(2).getAsFloat());
                assertTrue(Math.hypot(p[i].x - ClawRenderer.RING_X,
                        p[i].y - ClawRenderer.RING_Y) > 1.0,
                        "the finger hole must remain clear");
            }
            Vector3f normal = new Vector3f(p[1]).sub(p[0])
                    .cross(new Vector3f(p[2]).sub(p[0]));
            assertTrue(normal.lengthSquared() > 1e-10, "zero-area face");
            if (face.get("part").getAsString().equals("blade")) {
                if (normal.z > 0) bladeFront++;
                if (normal.z < 0) bladeBack++;
                for (Vector3f point : p) {
                    assertEquals(Math.round(point.x * 2) / 2f, point.x, 1e-5,
                            "blade outline follows half-pixel steps");
                    assertEquals(Math.round(point.y * 2) / 2f, point.y, 1e-5,
                            "blade rows follow half-pixel steps");
                }
            }
            if (face.get("part").getAsString().equals("ring")) ring++;
        }
        assertTrue(bladeFront >= 14 && bladeBack >= 14,
                "both sides of the blade must be visible");
        assertTrue(ring >= 60, "the ring needs a complete stepped perimeter");
        assertEquals(ClawRenderer.FIST_X, mesh.getAsJsonArray("grip").get(0).getAsFloat());
        assertEquals(ClawRenderer.RING_X, mesh.getAsJsonArray("ring").get(0).getAsFloat());
    }
}
