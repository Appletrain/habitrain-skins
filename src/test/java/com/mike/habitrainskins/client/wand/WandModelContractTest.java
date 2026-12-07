package com.mike.habitrainskins.client.wand;

import com.google.gson.JsonParser;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class WandModelContractTest {
    @Test void gripRemainsInBothPalmsThroughoutLocalFlourishes() throws Exception {
        var json = JsonParser.parseString(Files.readString(Path.of(
                "src/main/resources/assets/habitrain_skins/models/item/skins/knife/astral_wand.json"))).getAsJsonObject();
        for (boolean left : new boolean[]{false, true}) {
            var display = json.getAsJsonObject("display").getAsJsonObject("thirdperson_"+(left ? "lefthand" : "righthand"));
            var t = display.getAsJsonArray("translation");
            float scale = display.getAsJsonArray("scale").get(0).getAsFloat();
            for (float tilt : new float[]{-25, 0, 15, 40}) {
                Matrix4f matrix = new Matrix4f().rotateX((float)-Math.PI/2).rotateY((float)Math.PI)
                        .translate(left ? -1 : 1, 2, -10)
                        .translate(t.get(0).getAsFloat(),t.get(1).getAsFloat(),t.get(2).getAsFloat()).scale(scale)
                        .translate(0,-4,0).rotateZ((float)Math.toRadians(tilt)).translate(0,4,0).translate(-8,-8,-8);
                Vector3f grip = matrix.transformPosition(new Vector3f(8,4,8));
                assertEquals(left ? 1 : -1, grip.x, 1e-5);
                assertEquals(8, grip.y, 1e-5);
                assertEquals(0, grip.z, 1e-5);
            }
        }
    }
}
