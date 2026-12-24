package com.mike.habitrainskins.client.knife;

import com.google.gson.JsonParser;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class McsKnifeRigTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/habitrain_skins");
    private static McsKnifeRig rig(String id) throws Exception {
        return new McsKnifeRig(JsonParser.parseString(Files.readString(ASSETS.resolve("geometry/" + id + ".json"))).getAsJsonObject());
    }

    @Test void originalTexturesAndAllNumericVisualTracksArePreserved() throws Exception {
        Path source = Path.of("../临时/MCS2_Gunpack_v1.0.4_AWP_tacz1.1.4_hotfix3.zip");
        for (String id : new String[]{"t_knife", "ct_knife"}) {
            var rig = rig(id);
            assertEquals(id.equals("t_knife") ? 810 : 1560,
                    rig.source().bones().stream().mapToInt(b -> b.faces().size()).sum());
            assertTrue(rig.source().bones().get(rig.source().index("righthand_pos")).faces().isEmpty());
            var data = JsonParser.parseString(Files.readString(ASSETS.resolve("geometry/" + id + ".json"))).getAsJsonObject();
            var clips = data.getAsJsonObject("animations");
            assertEquals(13, clips.size());
            for (var clip : clips.entrySet()) assertEquals(3, clip.getValue().getAsJsonObject().size(),
                    "Only duration, loop and numeric bones are imported");
            if (Files.exists(source)) try (ZipFile zip = new ZipFile(source.toFile())) {
                assertArrayEquals(zip.getInputStream(zip.getEntry("assets/mcs2/textures/gun/uv/" + id + ".png")).readAllBytes(),
                        Files.readAllBytes(ASSETS.resolve("textures/item/skins/knife/" + id + ".png")));
                var original = JsonParser.parseString(new String(zip.getInputStream(zip.getEntry(
                        "assets/mcs2/animations/" + id + ".animation.json")).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject().getAsJsonObject("animations");
                for (var clip : original.entrySet()) assertEquals(clip.getValue().getAsJsonObject().get("bones"),
                        clips.getAsJsonObject(clip.getKey()).get("bones"));
            }
            for (var bone : rig.source().bones()) for (var face : bone.faces()) for (float[] vertex : face.vertices()) {
                for (float value : vertex) assertTrue(Float.isFinite(value));
                assertTrue(vertex[3] >= 0 && vertex[3] <= 1 && vertex[4] >= 0 && vertex[4] <= 1);
            }
        }
    }

    @Test void allSourcePosesAndBlendedAttackInspectionRemainFiniteAndContinuous() throws Exception {
        for (String id : new String[]{"t_knife", "ct_knife"}) {
            var rig = rig(id);
            var timeline = new McsKnifeTimeline(rig.source().duration("draw"),
                    rig.source().duration("melee_push"), rig.source().duration("inspect"));
            timeline.tick(true, 0);
            for (int tick = 0; tick < 160; tick++) {
                timeline.tick(tick < 6, tick % 6);
                for (float partial : new float[]{0, .5f, 1})
                    for (var matrix : rig.pose(timeline.frame(partial))) assertTrue(matrix.isFinite());
            }
            for (String clip : new String[]{"draw", "melee_push", "inspect"})
                for (float time = 0; time <= rig.source().duration(clip); time += .025f)
                    for (var matrix : rig.source().pose(clip, time, "", 0)) assertTrue(matrix.isFinite());
            var attackEnd = rig.pose(new McsKnifeTimeline.Frame("melee_push", rig.source().duration("melee_push"), null, 1));
            var inspectStart = rig.pose(new McsKnifeTimeline.Frame("inspect", 0,
                    new McsKnifeTimeline.Frame("melee_push", rig.source().duration("melee_push"), null, 1), 0));
            for (int i = 0; i < attackEnd.length; i++) assertTrue(attackEnd[i].equals(inspectStart[i], .0001f));
            var idle = rig.pose(McsKnifeTimeline.Frame.IDLE);
            var grip = JsonParser.parseString(Files.readString(ASSETS.resolve("geometry/" + id + ".json")))
                    .getAsJsonObject().getAsJsonArray("itemGrip");
            Vector3f hand = rig.itemBasis().mul(idle[rig.source().index("knife")]).transformPosition(
                    new Vector3f(grip.get(0).getAsFloat(), grip.get(1).getAsFloat(), grip.get(2).getAsFloat()));
            assertEquals(8, hand.x, .0001f); assertEquals(4, hand.y, .0001f); assertEquals(8, hand.z, .0001f);
            // The baked skin and source-authored first-person rig must hold the same physical grip.
            Vector3f actualPalm = new org.joml.Matrix4f(idle[rig.source().index("righthand_pos")])
                    .rotateZ((float)Math.PI).transformPosition(new Vector3f(-6, 10, 0));
            rig.itemBasis().transformPosition(actualPalm);
            assertEquals(hand.x, actualPalm.x, .0001f);
            assertEquals(hand.y, actualPalm.y, .0001f);
            assertEquals(hand.z, actualPalm.z, .0001f);
        }
    }

    private static McsKnifeTimeline.Frame charge(float progress, float heldSeconds) {
        return new McsKnifeTimeline.Frame(McsKnifeTimeline.CHARGE_CLIP, progress, null, 1, heldSeconds);
    }

    private static Vector3f palm(McsKnifeRig rig, org.joml.Matrix4f[] pose) {
        return new org.joml.Matrix4f(pose[rig.source().index("righthand_pos")])
                .rotateZ((float) Math.PI).transformPosition(new Vector3f(-6, 10, 0));
    }

    private static Vector3f grip(String id) throws Exception {
        var data = JsonParser.parseString(Files.readString(ASSETS.resolve("geometry/" + id + ".json")))
                .getAsJsonObject().getAsJsonArray("itemGrip");
        return new Vector3f(data.get(0).getAsFloat(), data.get(1).getAsFloat(), data.get(2).getAsFloat());
    }

    private static void assertAttached(McsKnifeRig rig, String id, org.joml.Matrix4f[] pose) throws Exception {
        for (var matrix : pose) assertTrue(matrix.isFinite(), "invalid pose: " + id);
        int knife = rig.source().index("knife");
        assertTrue(pose[knife].transformPosition(grip(id)).distance(palm(rig, pose)) < .0001f,
                "blade handle separated from the actual skin palm: " + id);
        assertEquals(1, pose[knife].getScale(new Vector3f()).x, .0001f, "charged blade must stay visible");
        int hand = rig.source().index("righthand_pos");
        assertEquals(rig.pose(McsKnifeTimeline.Frame.IDLE)[hand].getScale(new Vector3f()).y,
                pose[hand].getScale(new Vector3f()).y, .0001f, "charging must keep the equipped arm dimensions");
    }

    @Test void bothKnivesRaiseTheOriginalReverseGripToTheShoulderAndHoldIt() throws Exception {
        for (String id : new String[]{"t_knife", "ct_knife"}) {
            var rig = rig(id);
            var idle = palm(rig, rig.pose(McsKnifeTimeline.Frame.IDLE));
            var held = palm(rig, rig.pose(charge(1, 0)));
            var movement = rig.source().firstPersonBasis().transformDirection(new Vector3f(held).sub(idle));
            assertEquals(0, movement.x, .001f);
            assertEquals(4, movement.y, .001f);
            assertEquals(-3, movement.z, .001f);
            float largestTremor = 0;
            var previous = held;
            for (int step = 0; step <= 1000; step++) {
                var pose = rig.pose(charge(1, step / 250f));
                assertAttached(rig, id, pose);
                var current = palm(rig, pose);
                largestTremor = Math.max(largestTremor, current.distance(held));
                assertTrue(current.distance(previous) < .015f, "held tension must remain continuous");
                previous = current;
            }
            assertTrue(largestTremor > .02f && largestTremor < .08f);
            int knife = rig.source().index("knife");
            int wrist = rig.source().index("right_wrist");
            var original = rig.source().pose("melee_push", McsKnifeRig.SOURCE_WINDUP_SECONDS, "", 0);
            var charged = rig.pose(charge(1, 0));
            assertTrue(new org.joml.Matrix4f(charged[wrist]).invert().mul(charged[knife])
                    .getUnnormalizedRotation(new org.joml.Quaternionf())
                    .equals(new org.joml.Matrix4f(original[wrist]).invert().mul(original[knife])
                            .getUnnormalizedRotation(new org.joml.Quaternionf()), .0001f),
                    "full charge must keep this knife's authored reverse-grip orientation");
        }
    }

    @Test void heldChargeKeepsBothForearmsAwayFromTheAimingRay() throws Exception {
        for (String id : new String[]{"t_knife", "ct_knife"}) {
            var rig = rig(id);
            for (int step = 0; step <= 100; step++) {
                var view = new org.joml.Matrix4f(rig.source().firstPersonBasis())
                        .mul(rig.pose(charge(step / 100f, 1))[rig.source().index("righthand_pos")])
                        .rotateZ((float) Math.PI);
                for (float x : new float[]{-8.25f, -3.75f})
                    for (float y : new float[]{-2.25f, 10.25f})
                        for (float z : new float[]{-2.25f, 2.25f})
                            assertTrue(view.transformPosition(new Vector3f(x, y, z)).x > 1,
                                    "charged forearm covered the aiming ray: " + id + " at " + step);
            }
        }
    }

    @Test void bothKnivesKeepTheHandleAttachedThroughWindupStrikeAndRecovery() throws Exception {
        for (String id : new String[]{"t_knife", "ct_knife"}) {
            var rig = rig(id);
            var previous = palm(rig, rig.pose(McsKnifeTimeline.Frame.IDLE));
            for (int step = 0; step <= 1000; step++) {
                var pose = rig.pose(charge(step / 1000f, 0));
                assertAttached(rig, id, pose);
                var current = palm(rig, pose);
                assertTrue(current.distance(previous) < .06f, "windup jumped at " + step);
                previous = current;
            }
            for (int step = 0; step <= 650; step++) {
                var frame = new McsKnifeTimeline.Frame(McsKnifeTimeline.CHARGED_ATTACK_CLIP, step / 1000f, null, 1);
                var pose = rig.pose(frame);
                assertAttached(rig, id, pose);
                var current = palm(rig, pose);
                assertTrue(current.distance(previous) < .5f, "release jumped at " + step);
                previous = current;
                int knife = rig.source().index("knife");
                var idle = rig.pose(McsKnifeTimeline.Frame.IDLE);
                for (int bone = 0; bone < pose.length; bone++) {
                    if (!"knife".equals(rig.source().bones().get(bone).parent())) continue;
                    assertTrue(new org.joml.Matrix4f(pose[knife]).invert().mul(pose[bone]).equals(
                            new org.joml.Matrix4f(idle[knife]).invert().mul(idle[bone]), .0001f),
                            "knife mesh separated during the release");
                }
            }
        }
    }

    @Test void chargedReleaseUsesTheOriginalElbowAndWristStrikeForBothKnives() throws Exception {
        for (String id : new String[]{"t_knife", "ct_knife"}) {
            var rig = rig(id);
            var source = rig.source().pose("melee_push", McsKnifeRig.SOURCE_STRIKE_SECONDS, "", 0);
            var strike = rig.pose(new McsKnifeTimeline.Frame(McsKnifeTimeline.CHARGED_ATTACK_CLIP,
                    McsKnifeRig.STRIKE_SECONDS, null, 1));
            for (String bone : new String[]{"right_elbow", "right_wrist", "righthand", "lefthand"}) {
                int index = rig.source().index(bone);
                assertTrue(source[index].equals(strike[index], .0001f), "source strike changed: " + id + "/" + bone);
            }
            var idle = rig.pose(McsKnifeTimeline.Frame.IDLE);
            var recovered = rig.pose(new McsKnifeTimeline.Frame(McsKnifeTimeline.CHARGED_ATTACK_CLIP,
                    McsKnifeTimeline.CHARGED_ATTACK_SECONDS, null, 1));
            for (int i = 0; i < idle.length; i++) assertTrue(idle[i].equals(recovered[i], .0001f));
        }
    }

    @Test void releaseAndInterruptedChargeStartAtTheLastRenderedPoseForBothKnives() throws Exception {
        for (String id : new String[]{"t_knife", "ct_knife"}) {
            var rig = rig(id);
            var timeline = new McsKnifeTimeline(rig.source().duration("draw"),
                    rig.source().duration("melee_push"), rig.source().duration("inspect"));
            for (int tick = 1; tick <= 40; tick++) timeline.tick(true, tick, 8, false, 0);
            var held = rig.pose(timeline.frame(1));
            timeline.tick(false, 0, 8, false, 0);
            var released = rig.pose(timeline.frame(0));
            for (int i = 0; i < held.length; i++) assertTrue(held[i].equals(released[i], .0001f));
            timeline.tick(false, 0);
            var outgoing = rig.pose(timeline.frame(1));
            timeline.tick(true, 1, 8, false, 0);
            var restarted = rig.pose(timeline.frame(0));
            for (int i = 0; i < outgoing.length; i++) assertTrue(outgoing[i].equals(restarted[i], .0001f));
            var hidden = new McsKnifeTimeline.Frame("melee_push", .48f, null, 1);
            for (float blend = 0; blend <= 1; blend += .025f)
                for (var matrix : rig.pose(new McsKnifeTimeline.Frame(McsKnifeTimeline.CHARGE_CLIP, .5f, hidden, blend)))
                    assertTrue(matrix.isFinite(), "zero-scale source key must remain safe to interrupt");
        }
    }

    @Test void unblendedLocalHierarchyMatchesTheOriginalSourcePoses() throws Exception {
        for (String id : new String[]{"ct_knife", "t_knife"}) {
            var rig = rig(id);
            for (String clip : new String[]{"static_idle", "draw", "melee_push", "inspect"})
                for (float time : new float[]{0, .0167f, .1167f, .48f, rig.source().duration(clip)}) {
                    var original = rig.source().pose(clip, time, "", 0);
                    var current = rig.pose(new McsKnifeTimeline.Frame(clip, time, null, 1));
                    for (int i = 0; i < original.length; i++) assertTrue(original[i].equals(current[i], .0001f));
                }
        }
    }

    @Test void streamingReaderMatchesDomParsing() throws Exception {
        for (String id : new String[]{"ct_knife", "t_knife"}) {
            Path path = ASSETS.resolve("geometry/" + id + ".json");
            McsKnifeRig dom = rig(id);
            McsKnifeRig streamed;
            try (var reader = Files.newBufferedReader(path)) {
                streamed = McsKnifeRig.readStreaming(reader);
            }
            assertEquals(dom.source().bones().size(), streamed.source().bones().size(), id + " bone count");
            assertTrue(dom.itemBasis().equals(streamed.itemBasis(), 1e-4f), id + " itemBasis");
            for (String clip : new String[]{"static_idle", "draw", "melee_push", "inspect"}) {
                float t = dom.source().duration(clip) * 0.4f;
                var domPose = dom.pose(new McsKnifeTimeline.Frame(clip, t, null, 1));
                var streamedPose = streamed.pose(new McsKnifeTimeline.Frame(clip, t, null, 1));
                assertEquals(domPose.length, streamedPose.length);
                for (int i = 0; i < domPose.length; i++) {
                    assertTrue(domPose[i].equals(streamedPose[i], 1e-4f), id + " pose mismatch " + clip + " bone " + i);
                }
            }
        }
    }
}
