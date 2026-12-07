package com.mike.habitrainskins.client.usp;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class DeagleRigTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/habitrain_skins");
    private static JsonObject data() throws Exception {
        return JsonParser.parseString(Files.readString(ASSETS.resolve("geometry/deagle.json"))).getAsJsonObject();
    }

    @Test void originalMeshUvAndVisualTracksArePreserved() throws Exception {
        var data = data();
        var rig = new UspRig(data);
        assertEquals(84, rig.bones().size());
        assertEquals(2084, rig.bones().stream().mapToInt(b -> b.faces().size()).sum());
        assertEquals(15, data.getAsJsonObject("animations").size());
        for (var bone : rig.bones()) for (var face : bone.faces()) for (float[] vertex : face.vertices()) {
            for (float value : vertex) assertTrue(Float.isFinite(value));
            assertTrue(vertex[3] >= 0 && vertex[3] <= 1 && vertex[4] >= 0 && vertex[4] <= 1);
        }
        assertFalse(rig.visible(rig.bones().get(rig.index("tactical_rail"))));
        assertFalse(rig.visible(rig.bones().get(rig.index("bone10"))));
        assertFalse(rig.visible(rig.bones().get(rig.index("bullet"))));
        assertTrue(rig.visible(rig.bones().get(rig.index("grip"))));
        Path source = Path.of("build/import/deagle/assets/mcs2/animations/cs_deagle.animation.json");
        JsonObject original = Files.exists(source) ? JsonParser.parseString(Files.readString(source))
                .getAsJsonObject().getAsJsonObject("animations") : null;
        for (var clip : data.getAsJsonObject("animations").entrySet()) {
            var animation = clip.getValue().getAsJsonObject();
            assertFalse(animation.has("timeline"));
            assertFalse(animation.has("sound_effects"));
            if (original != null) assertEquals(original.getAsJsonObject(clip.getKey()).get("bones"), animation.get("bones"));
            for (float seconds = 0; seconds <= rig.duration(clip.getKey()); seconds += .025f)
                for (Matrix4f pose : rig.pose(clip.getKey(), seconds, "", 0))
                    assertTrue(pose.isFinite(), clip.getKey() + " at " + seconds);
        }
    }

    @Test void gunFitsThePistolPalmAndItsOriginalCamera() throws Exception {
        var rig = new UspRig(data());
        Vector3f grip = rig.displayBasis().transformPosition(new Vector3f(0, -3.19063f, 5.325f));
        assertEquals(3.85, grip.x, 1e-4); assertEquals(7.6, grip.y, 1e-4); assertEquals(8, grip.z, 1e-4);
        var idle = rig.pose("static_idle", 0, "", 0);
        Vector3f camera = idle[rig.index("idle_view")].getTranslation(new Vector3f());
        assertTrue(rig.firstPersonBasis().transformPosition(camera).length() < 1e-4);
        Vector3f muzzle = idle[rig.index("muzzle_flash")].getTranslation(new Vector3f());
        rig.firstPersonBasis().transformPosition(muzzle);
        assertTrue(muzzle.x > 0 && muzzle.y < 0 && muzzle.z < -10);
        Vector3f barrel = rig.displayBasis().transformDirection(new Vector3f(0, 0, -1));
        assertTrue(barrel.x > .7 && Math.abs(barrel.y) < 1e-4);
        var shot = rig.pose("shoot", .0667f, "", 0);
        assertTrue(shot[rig.index("slide2")].getTranslation(new Vector3f()).distance(
                idle[rig.index("slide2")].getTranslation(new Vector3f())) > 1);
        var reload = rig.pose("reload_empty", .4833f, "", 0);
        assertTrue(reload[rig.index("magazine")].getTranslation(new Vector3f()).distance(
                idle[rig.index("magazine")].getTranslation(new Vector3f())) > 10);
    }

    @Test void originalTextureAndBothGunshotsShipWithMatchingEvents() throws Exception {
        var data = data();
        for (var entry : data.getAsJsonObject("source_sha256").entrySet()) {
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(ASSETS.resolve(entry.getKey()))));
            assertEquals(entry.getValue().getAsString(), hash, entry.getKey());
        }
        var sounds = JsonParser.parseString(Files.readString(ASSETS.resolve("sounds.json"))).getAsJsonObject();
        for (String suffix : new String[]{"", "_3p"}) {
            assertEquals("habitrain_skins:item/deagle_shoot" + suffix,
                    sounds.getAsJsonObject("item.deagle.shoot" + suffix).getAsJsonArray("sounds")
                            .get(0).getAsJsonObject().get("name").getAsString());
        }
        assertFalse(sounds.has("item.printstream.shoot"));
        assertFalse(Files.exists(ASSETS.resolve("models/item/skins/revolver/printstream.json")));
    }
}
