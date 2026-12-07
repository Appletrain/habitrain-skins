package com.mike.habitrainskins.client.wand;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static com.mike.habitrainskins.client.wand.WandKeyframes.*;
import static org.junit.jupiter.api.Assertions.*;

class WandArmPoseTest {
    private static Matrix4f rotation(Vector3f angles) {
        return new Matrix4f().rotateZYX(angles.z, angles.y, angles.x);
    }

    /** Staff direction in arm space: item Z/X wrist chain, then ItemInHandLayer's X-90/Y180 mapping. */
    private static Vector3f staff(WandTimeline.Pose pose, boolean firstPerson) {
        var item = new Vector3f(0, 1, 0)
                .rotateX((float) Math.toRadians(WandArmPose.wristPitchDegrees(firstPerson, pose)))
                .rotateZ((float) Math.toRadians(WandArmPose.wristRollDegrees(firstPerson, pose)));
        return new Vector3f(-item.x, -item.z, -item.y);
    }

    private static WandTimeline scripted(int ticks, java.util.function.IntPredicate charging) {
        WandTimeline state = new WandTimeline();
        for (int tick = 0; tick < ticks; tick++) state.tick(charging.test(tick));
        return state;
    }

    @Test void bothArmsMirrorAcrossAllPhasesAndViewAngles() {
        WandTimeline state = new WandTimeline();
        for (int tick = 0; tick < 80; tick++) {
            state.tick(tick >= 20 && tick < 35);
            for (float partial : new float[]{0, .5f, 1}) {
                var pose = state.pose(partial);
                for (float pitch : new float[]{-1.4f, -.5f, 0, .7f, 1.4f}) {
                    for (float yaw : new float[]{-1.5f, -.7f, 0, .7f, 1.5f}) {
                        for (boolean firstPerson : new boolean[]{false, true}) {
                            var right = firstPerson ? WandArmPose.firstPerson(true, pitch, yaw, pose)
                                    : WandArmPose.holding(true, pitch, yaw, pose);
                            var left = firstPerson ? WandArmPose.firstPerson(false, pitch, -yaw, pose)
                                    : WandArmPose.holding(false, pitch, -yaw, pose);
                            var a = rotation(right).transformPosition(new Vector3f(-1, 8, 0));
                            var b = rotation(left).transformPosition(new Vector3f(1, 8, 0));
                            assertEquals(-a.x, b.x, 2e-5);
                            assertEquals(a.y, b.y, 2e-5);
                            assertEquals(a.z, b.z, 2e-5);
                            var frame = pose.frame(firstPerson);
                            var rightSupport = rotation(WandArmPose.support(true, pitch, yaw, frame))
                                    .transformPosition(new Vector3f(-1, 8, 0));
                            var leftSupport = rotation(WandArmPose.support(false, pitch, -yaw, frame))
                                    .transformPosition(new Vector3f(1, 8, 0));
                            assertEquals(-rightSupport.x, leftSupport.x, 2e-5);
                            assertEquals(rightSupport.y, leftSupport.y, 2e-5);
                        }
                    }
                }
            }
        }
    }

    @Test void guardHoldsTheStaffUprightAboveTheShoulder() {
        var pose = WandTimeline.Pose.IDLE;
        var arm = rotation(WandArmPose.holding(true, 0, 0, pose));
        var palm = arm.transformPosition(new Vector3f(-1, 8, 0)).add(-5, 2, 0);
        assertTrue(palm.y < 0, "guard raises the holding hand above its shoulder");
        var shaft = arm.transformDirection(staff(pose, false));
        assertTrue(shaft.y < -.96f, "staff stands upright in the guard");
    }

    @Test void chargeCocksTheStaffBehindTheHeadAndTheSmashDrivesItForwardDown() {
        var charged = scripted(40, tick -> tick >= 20).pose(1);
        var arm = rotation(WandArmPose.holding(true, 0, 0, charged));
        var palm = arm.transformPosition(new Vector3f(-1, 8, 0)).add(-5, 2, 0);
        var shaft = arm.transformDirection(staff(charged, false));
        assertTrue(palm.y < -5, "palm is overhead");
        assertTrue(shaft.z > .6f && shaft.y < 0, "staff points up and back like a raised hammer: " + shaft);

        WandTimeline smash = scripted(30, tick -> tick >= 20);
        smash.tick(false);
        smash.tick(false);
        var impact = smash.pose(1);
        var impactArm = rotation(WandArmPose.holding(true, 0, 0, impact));
        var impactShaft = impactArm.transformDirection(staff(impact, false));
        assertTrue(impactShaft.z < -.5f && impactShaft.y > .3f, "staff drives forward and down: " + impactShaft);
    }

    @Test void firstPersonCrystalStaysAheadOfCameraOnceDrawn() {
        WandTimeline timeline = new WandTimeline();
        for (int tick = 0; tick < 120; tick++) {
            timeline.tick(tick >= 30 && tick < 45, tick >= 80 && tick < 84, tick - 80);
            if (tick < 16) continue;
            for (boolean right : new boolean[]{false, true}) {
                for (float partial : new float[]{0, .5f, 1}) {
                    var pose = timeline.pose(partial);
                    var matrix = rotation(WandArmPose.firstPerson(right, 0, 0, pose));
                    // Actual grip (8,4,8), crystal (8,12.65,8), model scale 0.9; shoulder 3px ahead.
                    var shaft = staff(pose, true).mul(8.65f * .9f);
                    var crystal = matrix.transformPosition(shaft.add(right ? -1 : 1, 8, 0))
                            .add(0, pose.first().get(SHOULDER_Y), -3 + pose.first().get(SHOULDER_Z));
                    assertTrue(crystal.z < -3, "crystal must remain in front of the first-person camera at tick "
                            + tick + ": " + crystal);
                }
            }
        }
    }

    @Test void viewRotationComposesWithoutSkewAndBlendTakesTheShortPath() {
        var pose = WandTimeline.Pose.IDLE;
        var neutral = rotation(WandArmPose.holding(true, 0, 0, pose));
        for (float yaw : new float[]{-1.5f, 0, 1.5f}) {
            var expected = new Matrix4f().rotateY(yaw).rotateX(.6f).mul(neutral);
            var actual = rotation(WandArmPose.holding(true, .6f, yaw, pose));
            assertTrue(expected.equals(actual, 1e-5f));
        }
        var midpoint = WandArmPose.blend(new Vector3f(0, 0, 3.1f), new Vector3f(0, 0, -3.1f), .5f);
        assertTrue(Math.abs(midpoint.z) > 3, "wrapped Euler angles must not spin through zero");
        var wrist = Frame.blend(GUARD_THIRD_FRAME.add(WRIST_PITCH, 360), GUARD_THIRD_FRAME, .5f);
        assertEquals(GUARD_THIRD_FRAME.get(WRIST_PITCH), wrist.get(WRIST_PITCH), 1e-4,
                "an interrupted twirl blends the short way instead of spinning back");
    }
}
