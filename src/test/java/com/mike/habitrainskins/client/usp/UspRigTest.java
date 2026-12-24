package com.mike.habitrainskins.client.usp;

import com.google.gson.JsonParser;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class UspRigTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/habitrain_skins");
    private static UspRig rig() throws Exception {
        return new UspRig(JsonParser.parseString(Files.readString(ASSETS.resolve("geometry/usp_s.json"))).getAsJsonObject());
    }

    @Test void fullGunAndSuppressorKeepSourceTexturesAndAnimationTracks() throws Exception {
        var data = JsonParser.parseString(Files.readString(ASSETS.resolve("geometry/usp_s.json"))).getAsJsonObject();
        assertEquals(76,data.getAsJsonArray("bones").size());
        assertEquals(3324,rig().bones().stream().mapToInt(b -> b.faces().size()).sum());
        assertEquals(14,data.getAsJsonObject("animations").size());
        Path archive = Path.of("../临时/MCS2_Gunpack_v1.0.4_AWP_tacz1.1.4_hotfix3.zip");
        // The importer's input is optional on other workstations; shipped geometry is
        // always validated, and this workspace additionally compares the actual source.
        if (Files.exists(archive)) try (ZipFile zip = new ZipFile(archive.toFile())) {
            assertArrayEquals(zip.getInputStream(zip.getEntry("assets/mcs2/textures/gun/uv/cs_usp.png")).readAllBytes(),
                    Files.readAllBytes(ASSETS.resolve("textures/item/skins/revolver/usp_s.png")));
            assertArrayEquals(zip.getInputStream(zip.getEntry("assets/mcs2/textures/attachments/uv/usp_silencer.png")).readAllBytes(),
                    Files.readAllBytes(ASSETS.resolve("textures/item/skins/revolver/usp_s_silencer.png")));
            var source = JsonParser.parseString(new String(zip.getInputStream(zip.getEntry(
                    "assets/mcs2/animations/cs_usp.animation.json")).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("animations");
            for (var entry : source.entrySet()) assertEquals(entry.getValue().getAsJsonObject().get("bones"),
                    data.getAsJsonObject("animations").getAsJsonObject(entry.getKey()).get("bones"));
        }
        for (var clip : data.getAsJsonObject("animations").entrySet()) {
            assertFalse(clip.getValue().getAsJsonObject().has("sound_effects"));
            assertFalse(clip.getValue().getAsJsonObject().has("timeline"));
        }
        for (var bone : rig().bones()) for (var face : bone.faces()) for (float[] v : face.vertices()) {
            assertTrue(v[3] >= 0 && v[3] <= 1 && v[4] >= 0 && v[4] <= 1,"UV stays on original texture");
            for (float f : v) assertTrue(Float.isFinite(f));
        }
    }

    @Test void sourceGripFitsExistingPistolPalmAndCameraFacesTheSuppressor() throws Exception {
        var rig = rig();
        Vector3f grip = UspRig.itemBasis().transformPosition(new Vector3f(.00895f,-4.75f,2.71875f));
        assertEquals(3.85,grip.x,1e-4); assertEquals(7.6,grip.y,1e-4); assertEquals(8,grip.z,1e-4);
        var poses = rig.pose("static_idle",0,"",0);
        Vector3f camera = poses[rig.index("idle_view")].getTranslation(new Vector3f());
        assertTrue(rig.firstPersonBasis().transformPosition(camera).length()<1e-4);
        Vector3f muzzle = poses[rig.index("muzzle_pos")].getTranslation(new Vector3f());
        rig.firstPersonBasis().transformPosition(muzzle);
        assertTrue(muzzle.x > 0 && muzzle.y < 0 && muzzle.z < -10,"right-hand gun is visible below/right of camera");
        Vector3f forward = UspRig.itemBasis().transformDirection(new Vector3f(0,0,-1));
        assertTrue(forward.x>.7f && Math.abs(forward.y)<1e-4,"barrel points along the existing pistol's +X axis");
    }

    @Test void realMagazineAndSlideMoveAndVisualClipsReturnToIdle() throws Exception {
        var rig=rig();
        var idle=rig.pose("static_idle",0,"",0);
        var shot=rig.pose("shoot",.0667f,"",0);
        assertTrue(shot[rig.index("slide")].getTranslation(new Vector3f()).distance(
                idle[rig.index("slide")].getTranslation(new Vector3f()))>.25f);
        var reload=rig.pose("reload_empty",.4f,"",0);
        assertTrue(reload[rig.index("magazine")].getTranslation(new Vector3f()).distance(
                idle[rig.index("magazine")].getTranslation(new Vector3f()))>10);
        for (String clip:new String[]{"shoot","draw","reload_empty","reload_tactical","inspect"}) {
            var end=rig.pose(clip,rig.duration(clip),"",0);
            for (String bone:new String[]{"righthand_gun","magazine","lefthand_pos","righthand_pos"})
                assertTrue(end[rig.index(bone)].equals(idle[rig.index(bone)],.06f),clip+" must finish at idle: "+bone);
            for(float t=0;t<=rig.duration(clip);t+=.025f) {
                var pose=rig.pose(clip,t,"",0);
                for(var matrix:pose) assertTrue(matrix.isFinite(),clip+" non-finite pose at "+t);
            }
        }
    }

    @Test void prePostAndCatmullRomTracksRetainTheirInterpolation() {
        var linear=new UspRig.Track(JsonParser.parseString("{\"0\":[0,0,0],\"1\":[2,4,6]}"));
        assertEquals(new Vector3f(1,2,3),linear.sample(.5f));
        var jump=new UspRig.Track(JsonParser.parseString("{\"0\":[0,0,0],\"1\":{\"pre\":[1,1,1],\"post\":[3,3,3]}}"));
        assertEquals(new Vector3f(.5f),jump.sample(.5f));
        assertEquals(new Vector3f(3),jump.sample(1));
        var smooth=new UspRig.Track(JsonParser.parseString("{\"0\":{\"post\":[0,0,0],\"lerp_mode\":\"catmullrom\"},\"1\":[1,1,1],\"2\":[0,0,0]}"));
        assertEquals(.5625f,smooth.sample(.5f).x,1e-5);
    }

    @Test void mirroredRealSkinArmsUseTheSameGripAnchors() throws Exception {
        var rig=rig();
        for(String clip:new String[]{"static_idle","draw","reload_empty","inspect"}) {
            var bones=rig.pose(clip,rig.duration(clip)/2,"",0);
            for(String anchor:new String[]{"righthand_pos","lefthand_pos"}) {
                boolean holding=anchor.startsWith("right");
                // Actual PlayerModel palms include each arm's shoulder pivot.
                Vector3f rightMode=new Vector3f(holding ? -6 : 6,10,0);
                Vector3f swapped=new Vector3f(holding ? 6 : -6,10,0);
                var matrix=new org.joml.Matrix4f(bones[rig.index(anchor)]).rotateZ((float)Math.PI);
                matrix.transformPosition(rightMode);
                var mirrored=new org.joml.Matrix4f().scale(-1,1,1).mul(matrix).scale(-1,1,1);
                mirrored.transformPosition(swapped);
                assertEquals(-rightMode.x,swapped.x,1e-4);
                assertEquals(rightMode.y,swapped.y,1e-4);
                assertEquals(rightMode.z,swapped.z,1e-4);
            }
        }
    }

    @Test void streamingReaderMatchesDomParsing() throws Exception {
        for (String id : new String[]{"usp_s", "deagle"}) {
            Path path = ASSETS.resolve("geometry/" + id + ".json");
            UspRig dom = new UspRig(JsonParser.parseString(Files.readString(path)).getAsJsonObject());
            UspRig streamed;
            try (var reader = Files.newBufferedReader(path)) {
                streamed = UspRig.readStreaming(reader);
            }
            assertEquals(dom.bones().size(), streamed.bones().size(), id + " bone count");
            for (int i = 0; i < dom.bones().size(); i++) {
                assertEquals(dom.bones().get(i).name(), streamed.bones().get(i).name(), id + " bone " + i);
                assertEquals(dom.bones().get(i).faces().size(), streamed.bones().get(i).faces().size(), id + " face count " + i);
            }
            assertTrue(dom.firstPersonBasis().equals(streamed.firstPersonBasis(), 1e-4f), id + " firstPersonBasis");
            for (String clip : new String[]{"static_idle", "shoot", "draw", "reload_empty", "inspect"}) {
                assertEquals(dom.duration(clip), streamed.duration(clip), 1e-5f, id + " duration " + clip);
                var domPose = dom.pose(clip, dom.duration(clip) * 0.35f, "", 0);
                var streamedPose = streamed.pose(clip, streamed.duration(clip) * 0.35f, "", 0);
                assertEquals(domPose.length, streamedPose.length);
                for (int i = 0; i < domPose.length; i++) {
                    assertTrue(domPose[i].equals(streamedPose[i], 1e-4f), id + " pose mismatch " + clip + " bone " + i);
                }
            }
        }
    }
}
