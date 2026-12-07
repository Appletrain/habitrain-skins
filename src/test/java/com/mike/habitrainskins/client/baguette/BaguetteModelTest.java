package com.mike.habitrainskins.client.baguette;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class BaguetteModelTest {
    @Test void stagesLoseSolidVolumeButKeepGripAndClosedBreadCrossSections() throws Exception {
        double previous = Double.MAX_VALUE;
        JsonObject display = null;
        for (int stage = 0; stage <= 5; stage++) {
            var model = JsonParser.parseString(Files.readString(Path.of(
                    "src/main/resources/assets/habitrain_skins/models/item/skins/bat/baguette_stage_"+stage+".json")))
                    .getAsJsonObject();
            if (display == null) display = model.getAsJsonObject("display");
            assertEquals(display, model.getAsJsonObject("display"), "Damaged stages must not jump in the palm");
            double volume = 0, minY = 16, maxY = 0;
            boolean breadInterior = false;
            for (var value : model.getAsJsonArray("elements")) {
                var element = value.getAsJsonObject();
                var lo = element.getAsJsonArray("from"); var hi = element.getAsJsonArray("to");
                minY = Math.min(minY, lo.get(1).getAsDouble()); maxY = Math.max(maxY, hi.get(1).getAsDouble());
                for (var entry : element.getAsJsonObject("faces").entrySet()) {
                    int axis = switch (entry.getKey()) { case "up", "down" -> 1; case "north", "south" -> 2; default -> 0; };
                    boolean positive = entry.getKey().equals("up") || entry.getKey().equals("east") || entry.getKey().equals("south");
                    double area = 1;
                    for (int i = 0; i < 3; i++) if (i != axis) area *= hi.get(i).getAsDouble() - lo.get(i).getAsDouble();
                    volume += (positive ? 1 : -1) * lo.get(axis).getAsDouble() * area / 3;
                    breadInterior |= entry.getValue().getAsJsonObject().getAsJsonArray("uv").get(1).getAsDouble() > 8;
                }
            }
            assertTrue(volume > 40 && volume < previous, "Every hit removes more bread, never the whole weapon");
            assertEquals(.4, minY, 1e-6);
            assertTrue(maxY > 10.5);
            assertEquals(stage > 0, breadInterior);
            previous = volume;
        }
        for (String hand : new String[]{"righthand", "lefthand"}) {
            var pose = display.getAsJsonObject("thirdperson_"+hand);
            // Vanilla ItemInHandLayer offsets Y by two model units before the display transform.
            assertEquals(0, 2 + pose.getAsJsonArray("translation").get(1).getAsDouble()
                    + pose.getAsJsonArray("scale").get(1).getAsDouble()*(2.4-8), 1e-6);
        }
    }
}
