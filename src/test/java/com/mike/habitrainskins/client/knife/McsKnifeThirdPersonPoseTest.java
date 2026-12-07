package com.mike.habitrainskins.client.knife;

import com.google.gson.JsonParser;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class McsKnifeThirdPersonPoseTest {
    private static McsKnifeThirdPersonPose.Pose sample(McsKnifeTimeline.Frame frame, boolean ct) {
        return McsKnifeThirdPersonPose.sample(frame, ct, .9167f, 1.0333f, 6.0833f);
    }

    private static McsKnifeTimeline.Frame frame(String clip, float seconds) {
        return new McsKnifeTimeline.Frame(clip, seconds, null, 1);
    }

    @Test void everyRecoveryEndsAtItsOwnGuardAndLocomotionReturns() {
        for (boolean ct : new boolean[]{false, true}) {
            var idle = sample(McsKnifeTimeline.Frame.IDLE, ct);
            assertEquals(1, idle.locomotion());
            assertEquals(0, idle.lean());
            assertEquals(0, idle.twist());
            assertEquals(0, idle.freeArm());
            assertPose(idle, sample(frame("draw", .9167f), ct));
            assertPose(idle, sample(frame("melee_push", 1.0333f), ct));
            assertPose(idle, sample(frame("charge_release", McsKnifeTimeline.CHARGED_ATTACK_SECONDS), ct));
            assertPose(idle, sample(frame("inspect", 0), ct));
            assertPose(idle, sample(frame("inspect", 6.0833f), ct));
        }
        assertNotEquals(sample(McsKnifeTimeline.Frame.IDLE, true).arm(),
                sample(McsKnifeTimeline.Frame.IDLE, false).arm());
    }

    @Test void interruptionRetainsTheEntireOutgoingArmGripAndBodyPose() {
        var timeline = new McsKnifeTimeline(.9167f, 1.0333f, 6.0833f);
        timeline.tick(true, 0);
        for (int tick = 0; tick < 70; tick++) timeline.tick(false, 0);
        var outgoing = timeline.frame(1);
        timeline.tick(true, 1, 8, false, 0);
        for (boolean ct : new boolean[]{false, true})
            assertPose(sample(outgoing, ct), sample(timeline.frame(0), ct));
        for (int tick = 2; tick <= 15; tick++) timeline.tick(true, tick, 8, false, 0);
        outgoing = timeline.frame(1);
        timeline.tick(false, 0, 8, true, 0);
        for (boolean ct : new boolean[]{false, true})
            assertPose(sample(outgoing, ct), sample(timeline.frame(0), ct));
    }

    @Test void earlyReleaseAndDrawFadeDoNotSnapToVanillaOrResetTheWrist() {
        var timeline = new McsKnifeTimeline(.9167f, 1.0333f, 6.0833f);
        assertEquals(0, sample(timeline.frame(0), false).equip());
        for (int tick = 1; tick <= 3; tick++) timeline.tick(true, tick, 8, false, 0);
        var outgoing = sample(timeline.frame(1), false);
        timeline.tick(false, 0, 8, false, 0);
        assertPose(outgoing, sample(timeline.frame(0), false));
        for (int tick = 0; tick < 4; tick++) timeline.tick(false, 0);
        assertPose(sample(McsKnifeTimeline.Frame.IDLE, false), sample(timeline.frame(0), false));
    }

    @Test void heldChargeStaysRaisedAndMirroringPreservesTheBladeAndTorsoHandedness() {
        for (boolean ct : new boolean[]{false, true}) {
            var held = sample(frame("charge", 1), ct);
            assertTrue(held.arm().x() < -2);
            assertEquals(0, held.locomotion());
            assertTrue(Math.abs(held.item().x()) > 3);
            // HeldItemLayer's -90 X / 180 Y basis places the blade toward -Y in reverse grip.
            // Its lateral component must point away from the forearm, mirrored for the left hand.
            Vector3f rightBlade = new Matrix4f().rotateX(-(float) Math.PI / 2).rotateY((float) Math.PI)
                    .rotate(held.item().quaternion()).transformDirection(new Vector3f(0, 0, -1));
            Vector3f leftBlade = new Matrix4f().rotateX(-(float) Math.PI / 2).rotateY((float) Math.PI)
                    .rotate(held.mirror().item().quaternion()).transformDirection(new Vector3f(0, 0, -1));
            assertTrue(rightBlade.x < -.4f && rightBlade.y < -.8f, "reverse blade must clear the right forearm");
            assertEquals(-rightBlade.x, leftBlade.x, .0001f);
            assertEquals(rightBlade.y, leftBlade.y, .0001f);
            for (float seconds = 0; seconds < 5; seconds += .05f) {
                var pose = sample(new McsKnifeTimeline.Frame("charge", 1, null, 1, seconds), ct);
                assertTrue(Math.abs(pose.arm().x() - held.arm().x()) < .006f);
                assertEquals(pose, pose.mirror().mirror());
                assertEquals(-pose.twist(), pose.mirror().twist());
                var right = pose.arm().quaternion().transform(new Vector3f(0, 10, 0));
                var left = pose.mirror().arm().quaternion().transform(new Vector3f(0, 10, 0));
                assertEquals(right.x, -left.x, .0001f);
                assertEquals(right.y, left.y, .0001f);
                assertEquals(right.z, left.z, .0001f);
            }
        }
    }

    @Test void sampledClipsRemainContinuousAcrossEveryKeyAndReverseGripRecovery() {
        for (boolean ct : new boolean[]{false, true}) {
            String[] clips = {"draw", "melee_push", "charge", "charge_release", "inspect"};
            float[] lengths = {.9167f, 1.0333f, 1, .65f, 6.0833f};
            for (int clip = 0; clip < clips.length; clip++) {
                var previous = sample(frame(clips[clip], 0), ct);
                for (float t = .002f; t <= lengths[clip] + .002f; t += .002f) {
                    var next = sample(frame(clips[clip], t), ct);
                    assertTrue(next.arm().quaternion().isFinite());
                    assertTrue(next.item().quaternion().isFinite());
                    assertTrue(Math.abs(previous.arm().quaternion().dot(next.arm().quaternion())) > .998f, clips[clip] + " arm at " + t);
                    assertTrue(Math.abs(previous.item().quaternion().dot(next.item().quaternion())) > .998f, clips[clip] + " grip at " + t);
                    assertTrue(Math.abs(next.twist() - previous.twist()) < .035f);
                    previous = next;
                }
            }
        }
    }

    @Test void bakedGripSitsAtTheItemRotationPivotForBothSkinsAndHands() throws Exception {
        Path assets = Path.of("src/main/resources/assets/habitrain_skins");
        for (String id : new String[]{"t_knife", "ct_knife"}) {
            var rig = new McsKnifeRig(JsonParser.parseString(Files.readString(
                    assets.resolve("geometry/" + id + ".json"))).getAsJsonObject());
            var model = JsonParser.parseString(Files.readString(
                    assets.resolve("models/item/skins/knife/" + id + "_in_hand.json"))).getAsJsonObject();
            for (String hand : new String[]{"righthand", "lefthand"}) {
                var display = model.getAsJsonObject("display").getAsJsonObject("thirdperson_" + hand);
                var rotation = display.getAsJsonArray("rotation");
                var scale = display.getAsJsonArray("scale");
                var translate = display.getAsJsonArray("translation");
                // itemBasis pins the palm at (8,4,8); ItemRenderer recenters it by half a block.
                Vector3f grip = new Vector3f(0, -.25f, 0);
                float deg = (float) Math.PI / 180;
                new Matrix4f().translate(translate.get(0).getAsFloat() / 16,
                        translate.get(1).getAsFloat() / 16, translate.get(2).getAsFloat() / 16)
                        .rotateXYZ(rotation.get(0).getAsFloat() * deg, rotation.get(1).getAsFloat() * deg,
                                rotation.get(2).getAsFloat() * deg)
                        .scale(scale.get(0).getAsFloat(), scale.get(1).getAsFloat(), scale.get(2).getAsFloat())
                        .transformPosition(grip);
                assertTrue(grip.length() < .0001f, id + " " + hand + " wrist rotation would detach grip: " + grip);
                assertTrue(rig.itemBasis().isFinite());
            }
        }
    }

    private static void assertPose(McsKnifeThirdPersonPose.Pose expected, McsKnifeThirdPersonPose.Pose actual) {
        assertEquals(1, Math.abs(expected.arm().quaternion().dot(actual.arm().quaternion())), .00001f);
        assertEquals(1, Math.abs(expected.item().quaternion().dot(actual.item().quaternion())), .00001f);
        assertEquals(expected.lean(), actual.lean(), .00001f);
        assertEquals(expected.twist(), actual.twist(), .00001f);
        assertEquals(expected.freeArm(), actual.freeArm(), .00001f);
        assertEquals(expected.equip(), actual.equip(), .00001f);
        assertEquals(expected.locomotion(), actual.locomotion(), .00001f);
    }
}
