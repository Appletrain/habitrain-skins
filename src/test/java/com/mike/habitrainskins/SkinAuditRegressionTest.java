package com.mike.habitrainskins;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mike.habitrainskins.client.PoseMath;
import com.mike.habitrainskins.client.back.AwpBackModels;
import com.mike.habitrainskins.client.claw.ClawAnimation;
import com.mike.habitrainskins.client.claw.ClawTimeline;
import com.mike.habitrainskins.client.motion.MotionProfile;
import com.mike.habitrainskins.client.usp.UspAnimation;
import com.mike.habitrainskins.client.usp.UspRig;
import com.mike.habitrainskins.client.wand.AstralWandAnimation;
import com.mike.habitrainskins.client.wand.WandTimeline;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class SkinAuditRegressionTest {

    @Test
    void zyxEulerReconstructsCompoundRotationsWhereJomlDiverges() {
        float[] pitches = {-1.15f, -0.52f, 0.0f, 0.68f, 1.22f};
        float[] yaws = {-1.35f, -0.44f, 0.31f, 1.18f};
        float[] rolls = {-2.8f, -0.9f, 0.0f, 0.75f, (float) Math.PI};

        for (float rx : pitches) {
            for (float ry : yaws) {
                for (float rz : rolls) {
                    Quaternionf q = new Quaternionf().rotationY(ry).rotateX(rx).rotateZ(rz);
                    Vector3f euler = PoseMath.zyxEuler(new Quaternionf(q));
                    Matrix4f expected = new Matrix4f().rotate(q);
                    Matrix4f reconstructed = new Matrix4f().rotateZYX(euler.z, euler.y, euler.x);
                    Vector3f probe = new Vector3f(1.3f, -4.7f, 2.9f);
                    Vector3f a = expected.transformPosition(new Vector3f(probe));
                    Vector3f b = reconstructed.transformPosition(new Vector3f(probe));
                    assertEquals(a.x, b.x, 1.0e-4f);
                    assertEquals(a.y, b.y, 1.0e-4f);
                    assertEquals(a.z, b.z, 1.0e-4f);
                }
            }
        }
    }

    @Test
    void awpStreamMeshParserMatchesShippedJsonAstExactly() throws Exception {
        for (String id : AwpBackSkins.IDS) {
            String resource = "/assets/habitrain_skins/geometry/back/" + id + ".json";
            JsonObject ast;
            try (var stream = getClass().getResourceAsStream(resource)) {
                assertNotNull(stream, "Missing resource: " + resource);
                ast = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            AwpBackModels.MeshData mesh;
            try (var stream = getClass().getResourceAsStream(resource)) {
                assertNotNull(stream);
                mesh = AwpBackModels.readMesh(new InputStreamReader(stream, StandardCharsets.UTF_8));
            }

            var expectedTextures = ast.getAsJsonArray("textures");
            assertEquals(expectedTextures.size(), mesh.textures().length);
            for (int t = 0; t < expectedTextures.size(); t++) {
                assertEquals(expectedTextures.get(t).getAsString(), mesh.textures()[t].toString());
            }

            var expectedQuads = ast.getAsJsonArray("quads");
            assertEquals(expectedQuads.size(), mesh.quadCount());
            assertEquals(mesh.quadCount() * 23, mesh.quadData().length);
            for (int q = 0; q < mesh.quadCount(); q++) {
                JsonObject face = expectedQuads.get(q).getAsJsonObject();
                assertEquals(face.get("material").getAsInt(), mesh.materials()[q] & 0xFF);
                int base = q * 23;
                var normal = face.getAsJsonArray("normal");
                for (int n = 0; n < 3; n++) {
                    assertEquals(normal.get(n).getAsFloat(), mesh.quadData()[base + n], 1.0e-6f);
                }
                var verts = face.getAsJsonArray("vertices");
                for (int v = 0; v < 4; v++) {
                    var vert = verts.get(v).getAsJsonArray();
                    for (int c = 0; c < 5; c++) {
                        assertEquals(vert.get(c).getAsFloat(), mesh.quadData()[base + 3 + v * 5 + c], 1.0e-6f);
                    }
                }
            }
        }
    }

    @Test
    void motionProfileBinarySearchAndValidationBehaveDeterministically() {
        StringBuilder json = new StringBuilder("{\"format\":1,\"tracks\":{\"sweep\":[");
        for (int i = 0; i <= 20; i++) {
            if (i > 0) json.append(',');
            float v = i * 2.5f;
            json.append("{\"tick\":").append(i).append(",\"values\":[").append(v).append(',').append(-v).append("]}");
        }
        json.append("]}}");
        MotionProfile profile = MotionProfile.parse(JsonParser.parseString(json.toString()).getAsJsonObject(), 2);
        assertTrue(profile.hasTrack("sweep"));
        assertFalse(profile.hasTrack("missing"));

        float[] fallback = {99f, -99f};
        assertSame(fallback, profile.sample("missing", 3.5f, fallback));

        float prev0 = Float.NEGATIVE_INFINITY;
        for (float t = -1.0f; t <= 22.0f; t += 0.25f) {
            float[] sampled = profile.sample("sweep", t, fallback);
            assertTrue(sampled[0] >= prev0 - 1.0e-5f, "Monotonic increase violated at t=" + t);
            prev0 = sampled[0];
            assertEquals(-sampled[0], sampled[1], 1.0e-4f);
            if (t >= 1.0f && t <= 19.0f) {
                assertEquals(t * 2.5f, sampled[0], 1.0e-3f);
            }
        }

        assertThrows(IllegalArgumentException.class, () ->
                MotionProfile.parse(JsonParser.parseString("{\"format\":1}").getAsJsonObject(), 2));
    }

    @Test
    void reentrantRenderScopesIsolateNestedNullEntityPasses() {
        assertNull(AstralWandAnimation.entity());
        assertNull(ClawAnimation.entity());
        assertNull(UspAnimation.owner());

        var prevWandOuter = AstralWandAnimation.push(null);
        var prevClawOuter = ClawAnimation.push(null);
        var prevUspOuter = UspAnimation.push(null, null);
        try {
            assertNull(AstralWandAnimation.entity());
            assertNull(ClawAnimation.entity());
            assertNull(UspAnimation.owner());
        } finally {
            UspAnimation.pop(prevUspOuter);
            ClawAnimation.pop(prevClawOuter);
            AstralWandAnimation.pop(prevWandOuter);
        }
    }

    @Test
    void timelineMemoizationInvalidatesOnTickAndPreservesValues() {
        ClawTimeline claw = new ClawTimeline();
        ClawTimeline.Pose p0 = claw.pose(0.35f);
        assertSame(p0, claw.pose(0.35f));
        claw.tick(true, false, 0);
        ClawTimeline.Pose p1 = claw.pose(0.35f);
        assertNotSame(p0, p1);
        assertSame(p1, claw.pose(0.35f));

        WandTimeline wand = new WandTimeline();
        WandTimeline.Pose w0 = wand.pose(0.5f);
        assertSame(w0, wand.pose(0.5f));
        wand.tick(true, false, 0);
        WandTimeline.Pose w1 = wand.pose(0.5f);
        assertNotSame(w0, w1);
        assertSame(w1, wand.pose(0.5f));
        wand.killed();
        assertNotSame(w1, wand.pose(0.5f));
    }

    @Test
    void staticSkinSpecsZeroConcatMembershipAndRigBasisImmutability() throws Exception {
        assertEquals(21, StaticSkinSpecs.ownKeys().size());
        for (String entry : StaticSkinSpecs.ownKeys()) {
            int slash = entry.indexOf('/');
            String type = entry.substring(0, slash);
            String id = entry.substring(slash + 1);
            assertTrue(StaticSkinSpecs.isOwnSkin(type, id), "Expected own skin: " + entry);
            assertFalse(StaticSkinSpecs.isOwnSkin(type, id + "_other"));
        }
        assertFalse(StaticSkinSpecs.isOwnSkin(null, "usp_s"));
        assertFalse(StaticSkinSpecs.isOwnSkin("revolver", null));

        try (var stream = getClass().getResourceAsStream("/assets/habitrain_skins/geometry/usp_s.json")) {
            assertNotNull(stream);
            UspRig rig = new UspRig(JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject());
            Matrix4f firstDisplay = rig.displayBasis();
            firstDisplay.scale(0.0f);
            assertNotEquals(0.0f, rig.displayBasis().determinant(), 1.0e-5f);

            Matrix4f firstFp = rig.firstPersonBasis();
            firstFp.scale(0.0f);
            assertNotEquals(0.0f, rig.firstPersonBasis().determinant(), 1.0e-5f);
            assertEquals(0.0f, rig.duration("non_existent_clip"));
            assertEquals(-1, rig.index(null));
        }
    }
}
