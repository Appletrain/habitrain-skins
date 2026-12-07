package com.mike.habitrainskins.client.pistol;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PistolModelContractTest {
    private static final Path RESOURCES = Path.of("src/main/resources");

    @Test
    void barrelMatchesViewDirectionAcrossBothHandsAndCameraPasses() throws Exception {
        for (String name : new String[]{"usp_s", "usp_s_in_hand", "deagle", "deagle_in_hand"}) {
            var model = json("assets/habitrain_skins/models/item/skins/revolver/" + name + ".json");
            for (boolean left : new boolean[]{false, true}) {
                var display = model.getAsJsonObject("display")
                        .getAsJsonObject(left ? "thirdperson_lefthand" : "thirdperson_righthand");
                Vector3f r = vector(display, "rotation").mul((float) Math.PI / 180);
                Vector3f t = vector(display, "translation");
                if (left) { r.y = -r.y; r.z = -r.z; t.x = -t.x; }
                for (int pitchDegrees : new int[]{-90, -60, -20, 0, 20, 60, 90}) {
                    for (int yawDegrees : new int[]{-120, -80, -45, 0, 45, 80, 120}) {
                        float pitch = (float) Math.toRadians(pitchDegrees);
                        float yaw = (float) Math.toRadians(yawDegrees);
                        var arm = PistolArmPose.holding(!left, pitch, yaw);
                        // Player Animator renders THIRD_PERSON_MODEL in both camera modes.
                        // Read the actual asset transform, not gunTransform's duplicate constants.
                        var gun = PistolArmPose.armTransform(arm, new Vector3f(left ? 5 : -5, 2, 0))
                                .rotateX((float) -Math.PI / 2).rotateY((float) Math.PI)
                                .translate(left ? -1 : 1, 2, -10)
                                .translate(t).rotateXYZ(r.x, r.y, r.z).scale(vector(display, "scale"))
                                .translate(-8, -8, -8);
                        Vector3f barrel = gun.transformDirection(new Vector3f(1, 0, 0)).normalize();
                        Vector3f view = new Matrix4f().rotateY(yaw).rotateX(pitch)
                                .transformDirection(new Vector3f(0, 0, -1));
                        assertTrue(barrel.distance(view) < 1e-5,
                                name + " left=" + left + " pitch=" + pitchDegrees + " yaw=" + yawDegrees
                                        + " barrel=" + barrel + " view=" + view);
                        // In the player's first-person camera, the same barrel must face straight ahead.
                        Vector3f cameraBarrel = new Matrix4f().rotateX(-pitch).rotateY(-yaw)
                                .transformDirection(barrel);
                        assertTrue(cameraBarrel.distance(new Vector3f(0, 0, -1)) < 1e-5);
                    }
                }
            }
        }
    }

    @Test
    void gripLandsInsideBothPalmsAndMuzzlePointsForward() throws Exception {
        for (String name : new String[]{"usp_s", "usp_s_in_hand", "deagle", "deagle_in_hand"}) {
            var model = json("assets/habitrain_skins/models/item/skins/revolver/" + name + ".json");
            for (boolean left : new boolean[]{false, true}) {
                var display = model.getAsJsonObject("display")
                        .getAsJsonObject(left ? "thirdperson_lefthand" : "thirdperson_righthand");
                Vector3f r = vector(display, "rotation").mul((float) Math.PI / 180);
                Vector3f t = vector(display, "translation");
                if (left) { r.y = -r.y; r.z = -r.z; t.x = -t.x; }
                // ItemInHandLayer + ItemTransform + ItemRenderer's model centering, in pixels.
                Matrix4f matrix = new Matrix4f().rotateX((float) -Math.PI / 2).rotateY((float) Math.PI)
                        .translate(left ? -1 : 1, 2, -10)
                        .translate(t).rotateXYZ(r.x, r.y, r.z).scale(vector(display, "scale"))
                        .translate(-8, -8, -8);
                Vector3f grip = matrix.transformPosition(new Vector3f(3.85F, 7.6F, 8));
                assertEquals(left ? 1 : -1, grip.x, 1e-4, name + " palm x");
                assertEquals(8, grip.y, 1e-4, name + " palm y");
                assertEquals(0, grip.z, 1e-4, name + " palm z");
                Vector3f forward = matrix.transformDirection(new Vector3f(1, 0, 0));
                // An extended arm rotates another -90 degrees: local +Y becomes world -Z.
                assertTrue(forward.y > .7F, "muzzle must face forward in either hand");
            }
        }
    }

    @Test
    void allUpstreamPistolVariantsShareTheRevolverSkinTag() throws Exception {
        var tag = json("data/habitrain_lottery/tags/item/skin_items/revolver.json");
        assertFalse(tag.get("replace").getAsBoolean());
        Set<String> ids = new HashSet<>();
        tag.getAsJsonArray("values").forEach(entry -> {
            var value = entry.getAsJsonObject();
            assertFalse(value.get("required").getAsBoolean());
            ids.add(value.get("id").getAsString());
        });
        assertTrue(ids.contains("#starrailexpress:guns"));
        for (String variant : new String[]{"once_revolver", "bandit_revolver", "patroller_revolver",
                "sheriff_revolver", "fake_revolver", "executioner_gun", "zero_one_five_gun"}) {
            assertTrue(ids.contains("noellesroles:" + variant), variant);
        }
        assertTrue(ids.contains("wathe:derringer"));
        assertTrue(ids.contains("trainmurdermystery:derringer"));
    }

    private static JsonObject json(String path) throws Exception {
        return JsonParser.parseString(Files.readString(RESOURCES.resolve(path))).getAsJsonObject();
    }

    private static Vector3f vector(JsonObject object, String key) {
        var a = object.getAsJsonArray(key);
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }
}
