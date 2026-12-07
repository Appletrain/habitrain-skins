package com.mike.habitrainskins.client.wand;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class WandMagicGeometryTest {
    @Test void particlesConvergeOnTheCrystalFromTheShippedModel() throws Exception {
        var core = JsonParser.parseString(Files.readString(Path.of(
                "src/main/resources/assets/habitrain_skins/models/item/skins/knife/astral_wand_parts/core.json")))
                .getAsJsonObject();
        float center = core.getAsJsonArray("elements").get(0).getAsJsonObject()
                .getAsJsonObject("rotation").getAsJsonArray("origin").get(1).getAsFloat() / 16 - .5f;
        assertEquals(center, WandMagicGeometry.CRYSTAL_Y, 1e-6);
        for (int i = 0; i < WandMagicGeometry.MOTES; i++) {
            float previous = Float.MAX_VALUE;
            for (int step = 0; step <= 100; step++) {
                float distance = WandMagicGeometry.gatheringMote(i, 20, step / 100f).length();
                assertTrue(distance <= previous + 1e-6);
                previous = distance;
            }
            assertEquals(0, previous);
            assertEquals(0, WandMagicGeometry.streamMote(i, 1).length());
            assertTrue(WandMagicGeometry.streamMote(i, .9f).length()
                    < WandMagicGeometry.streamMote(i, .1f).length());
        }
    }

    @Test void blueCrystalKeepsLimitedRedBandsInItsActualThreeDimensionalMaterial() throws Exception {
        var core = JsonParser.parseString(Files.readString(Path.of(
                "src/main/resources/assets/habitrain_skins/models/item/skins/knife/astral_wand_parts/core.json")))
                .getAsJsonObject();
        assertTrue(core.getAsJsonObject("textures").get("atlas").getAsString().endsWith("astral_crystal"));
        int blue = 0, red = 0;
        for (var element : core.getAsJsonArray("elements")) {
            for (var face : element.getAsJsonObject().getAsJsonObject("faces").entrySet()) {
                if (face.getValue().getAsJsonObject().get("tintindex").getAsInt() == 1) red++;
                else blue++;
            }
        }
        assertEquals(3 * red, blue, "only a quarter of the crystal carries red accents");
        var base = WandMagicGeometry.crystalColor(false, 1);
        var accent = WandMagicGeometry.crystalColor(true, 1);
        assertTrue(base.z > base.x * 3 && base.z > base.y * 2);
        assertTrue(accent.x > accent.z * 3);
    }

    @Test void shardsLeaveTheCrystalInAllDirectionsAndRemainBounded() {
        for (int i = 0; i < WandMagicGeometry.SHARDS; i++) {
            assertEquals(0, WandMagicGeometry.shard(i, 0, 1).length());
            float previous = 0;
            for (int step = 1; step <= 100; step++) {
                float radius = WandMagicGeometry.shard(i, step / 100f, 1).length();
                assertTrue(radius > previous && radius <= .541f);
                previous = radius;
            }
        }
    }
}
