package com.mike.habitrainskins.client.claw;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClawArmPoseTest {

    private static ClawTimeline.Pose attackAt(int age) {
        var timeline = new ClawTimeline();
        for (int i = 0; i < ClawTimeline.DRAW_TICKS + 2; i++) timeline.tick(false, false, 0);
        timeline.tick(false, true, 0);
        for (int i = 0; i < age; i++) timeline.tick(false, false, 0);
        return timeline.pose(1);
    }

    static Vector3f palm(ClawTimeline.Pose pose) {
        var arm = pose.frame().knife();
        return new org.joml.Quaternionf().rotationZYX(arm.rz(), arm.ry(), arm.rx())
                .transform(new Vector3f(-1, 8, 0)).add(arm.x(), arm.y(), arm.z());
    }

    /**
     * 镜像关系：左臂姿态 = 把右臂姿态沿身体中线翻过去。
     *
     * <p>注意 yaw 也要取反 —— yaw 是"头相对身体的转角"，翻过中线之后转头方向也反了。
     * 所以真正的镜像不变量是 {@code left(pitch, yaw) == mirror(right(pitch, -yaw))}，
     * 而不是同一个 yaw 下的左右对称。</p>
     */
    @Test void leftAndRightArmsAreExactMirrors() {
        for (float yaw : new float[]{-.7f, 0f, .3f, 1.1f}) {
            var left = ClawArmPose.holding(false, .3f, yaw, attackAt(15));
            var right = ClawArmPose.holding(true, .3f, -yaw, attackAt(15));
            assertEquals(right.x, left.x, 1e-5f);
            assertEquals(right.y, -left.y, 1e-5f);
            assertEquals(right.z, -left.z, 1e-5f);
        }
    }

    @Test void theViewRotationIsComposedOnceAndNeverProducesNonsense() {
        // 极端抬头/转头（含 180° 转头）下姿态必须仍然有限，且左右仍然镜像。
        for (float pitchDegrees : new float[]{-90, -45, 0, 45, 90}) {
            for (float yawDegrees : new float[]{-180, -90, 0, 90, 180}) {
                float pitch = (float) Math.toRadians(pitchDegrees);
                float yaw = (float) Math.toRadians(yawDegrees);
                var right = ClawArmPose.holding(true, pitch, yaw, attackAt(8));
                var left = ClawArmPose.holding(false, pitch, -yaw, attackAt(8));
                for (float value : new float[]{right.x, right.y, right.z, left.x, left.y, left.z}) {
                    assertTrue(Float.isFinite(value), "non-finite arm pose");
                    assertTrue(Math.abs(value) <= (float) Math.PI + 1e-3f,
                            "arm angle out of range: " + value);
                }
                assertEquals(right.x, left.x, 1e-4f);
                assertEquals(right.y, -left.y, 1e-4f);
                assertEquals(right.z, -left.z, 1e-4f);
            }
        }
    }

    @Test void windupPullsTheElbowBackAndCutRaisesIt() {
        // x 越负 = 手臂抬得越靠前。
        var guard = ClawArmPose.holding(true, 0, 0, ClawTimeline.Pose.IDLE);
        var coiled = ClawArmPose.holding(true, 0, 0, attackAt(2));
        var cut = ClawArmPose.holding(true, 0, 0, attackAt(6));
        assertTrue(coiled.x > guard.x, "windup must pull the hand back");
        assertTrue(cut.x < guard.x - .6f, "cut must visibly raise the hand");
    }

    @Test void blendingIsWellDefinedAtBothEnds() {
        var original = new Vector3f(-1.2f, .1f, -.08f);
        var target = ClawArmPose.holding(true, .2f, 0, attackAt(13));
        var start = ClawArmPose.blend(original, target, 0);
        var end = ClawArmPose.blend(original, target, 1);
        assertEquals(original.x, start.x, 1e-4f);
        assertEquals(original.y, start.y, 1e-4f);
        assertEquals(original.z, start.z, 1e-4f);
        assertEquals(target.x, end.x, 1e-3f);
        assertEquals(target.y, end.y, 1e-3f);
        assertEquals(target.z, end.z, 1e-3f);
        assertTrue(Float.isFinite(ClawArmPose.blend(original, target, .5f).x));
    }

    @Test void firstPersonCutMovesThePalmFromLowGuardToAboveEyeLevelAndBothHandsMirror() {
        var guard = ClawTimeline.Pose.IDLE;
        var cut = attackAt(6);
        for (boolean first : new boolean[]{true, false}) {
            var strike = ClawArmPose.position(true, first, cut);
            var left = ClawArmPose.position(false, first, cut);
            assertTrue(palm(cut).y < palm(guard).y - 7,
                    "the reference cut must take the actual palm well above low guard");
            assertEquals(-strike.x, left.x, 1e-5f);
            assertEquals(strike.y, left.y, 1e-5f);
            assertEquals(strike.z, left.z, 1e-5f);
        }
        var right = ClawArmPose.firstPerson(true, .4f, .6f, cut);
        var left = ClawArmPose.firstPerson(false, .4f, -.6f, cut);
        var idle = ClawArmPose.firstPerson(true, .4f, .6f, guard);
        assertTrue(right.x < idle.x - .7f, "forearm rotation must drive the upward cut");
        assertEquals(right.x, left.x, 1e-5f);
        assertEquals(right.y, -left.y, 1e-5f);
        assertEquals(right.z, -left.z, 1e-5f);
    }

    @Test void firstPersonArmsFollowPitchButNotBodyYaw() {
        var motion = attackAt(60);
        for (boolean right : new boolean[]{true, false}) {
            var hand = ClawArmPose.firstPerson(right, 0, 0, motion);
            var support = ClawArmPose.support(right, 0, 0, motion);
            for (float pitch : new float[]{-.8f, .4f, 1.2f}) {
                for (float yaw : new float[]{-1.4f, -.5f, .7f, 1.5f}) {
                    assertEquals(ClawArmPose.firstPerson(right, pitch, 0, motion),
                            ClawArmPose.firstPerson(right, pitch, yaw, motion));
                    assertEquals(ClawArmPose.support(right, pitch, 0, motion),
                            ClawArmPose.support(right, pitch, yaw, motion));
                }
            }
            assertNotEquals(hand, ClawArmPose.firstPerson(right, .8f, 0, motion));
            assertNotEquals(support, ClawArmPose.support(right, .8f, 0, motion));
        }
    }

    @Test void cameraArmsAllowTheReferenceSweepWithoutNonFiniteOrUnboundedOffsets() {
        var timeline = new ClawTimeline();
        for (int tick = 0; tick < ClawTimeline.DRAW_TICKS + 2; tick++) {
            assertShoulders(timeline.pose(.5f));
            timeline.tick(false, false, 0);
        }
        for (int tick = 0; tick < ClawTimeline.CHARGE_TICKS; tick++) {
            assertShoulders(timeline.pose(.5f));
            timeline.tick(true, false, 0);
        }
        timeline.tick(false, false, 0);
        for (int tick = 0; tick < ClawTimeline.ATTACK_TICKS + 2; tick++) {
            assertShoulders(timeline.pose(.5f));
            timeline.tick(false, false, 0);
        }
    }

    private static void assertShoulders(ClawTimeline.Pose motion) {
        for (boolean right : new boolean[]{true, false}) {
            var knife = ClawArmPose.position(right, true, motion);
            var support = ClawArmPose.supportPosition(right, motion);
            assertTrue(Math.abs(knife.x) <= 14f, "knife shoulder drifted sideways: " + knife);
            assertTrue(knife.y >= -3 && knife.y <= 10, "knife shoulder left the authored sweep: " + knife);
            assertTrue(knife.z >= -9.0f, "knife shoulder moved into the camera: " + knife);
            assertTrue(Math.abs(support.x) <= 6.5f, "empty shoulder drifted sideways: " + support);
            assertTrue(support.z >= -9.0f, "empty shoulder moved into the camera: " + support);
        }
    }

    @Test void referenceDipWithdrawsBothHandsAndHighCutUsesTheFullArm() {
        var guard = ClawTimeline.Pose.IDLE;
        var dip = attackAt(3);
        var high = attackAt(6);
        assertTrue(palm(dip).y > palm(guard).y + 6, "knife must leave the lower edge before the cut");
        assertTrue(dip.frame().support().y() > guard.frame().support().y() + 6,
                "empty hand must withdraw with the knife");
        assertTrue(palm(high).y < palm(dip).y - 18, "reference uses a full bottom-to-top sweep");
        assertTrue(high.frame().support().y() > guard.frame().support().y() + 6,
                "empty hand stays out of the way during the high hold");
        assertEquals(0, high.ringGrip(), 1e-5, "the cut retains the handle, never the ring");
    }

    @Test void emptyPartnerHandStaysLowerAndMirrorsTheCut() {
        var cut = attackAt(6);
        var support = ClawArmPose.support(false, 0, 0, cut);
        var knife = ClawArmPose.firstPerson(true, 0, 0, cut);
        assertTrue(support.x > knife.x, "the empty hand must stay below the knife");
        var left = ClawArmPose.support(false, .3f, .6f, cut);
        var right = ClawArmPose.support(true, .3f, -.6f, cut);
        assertEquals(right.x, left.x, 1e-5f);
        assertEquals(right.y, -left.y, 1e-5f);
        assertEquals(right.z, -left.z, 1e-5f);
        var leftPosition = ClawArmPose.supportPosition(false, cut);
        var rightPosition = ClawArmPose.supportPosition(true, cut);
        assertEquals(-rightPosition.x, leftPosition.x, 1e-5f);
        assertEquals(rightPosition.y, leftPosition.y, 1e-5f);
        assertEquals(rightPosition.z, leftPosition.z, 1e-5f);
    }

    @Test void thirdPersonTorsoCoilsAwayThenUnwindsIntoTheCutAndMirrors() {
        var guard = ClawTimeline.Pose.IDLE;
        assertEquals(new Vector3f(), ClawArmPose.torso(true, guard));
        assertEquals(new Vector3f(), ClawArmPose.freeArm(true, guard));
        var load = attackAt(3);
        var strike = attackAt(5);
        var loadTorso = ClawArmPose.torso(true, load);
        var strikeTorso = ClawArmPose.torso(true, strike);
        assertTrue(loadTorso.y < -.2f, "load twists the knife shoulder back");
        assertTrue(loadTorso.x > .08f, "load leans into the crouch");
        assertTrue(strikeTorso.y > .12f, "strike unwinds the torso through the cut");
        assertTrue(strikeTorso.x < -.05f, "the rising cut lifts the chest");
        assertTrue(ClawArmPose.freeArm(true, load).x < -.2f, "empty arm comes forward to balance the load");
        var yank = ClawArmPose.freeArm(true, strike);
        assertTrue(yank.x > .4f && yank.z > 0, "empty arm is yanked back and out");
        var left = ClawArmPose.torso(false, strike);
        assertEquals(strikeTorso.x, left.x, 1e-6f);
        assertEquals(-strikeTorso.y, left.y, 1e-6f);
        var leftFree = ClawArmPose.freeArm(false, strike);
        assertEquals(yank.x, leftFree.x, 1e-6f);
        assertEquals(-yank.z, leftFree.z, 1e-6f);
        assertEquals(new Vector3f(), ClawArmPose.torso(true, attackAt(ClawTimeline.INSPECT_HOLD_START + 1)));
    }

    @Test void inspectionMovesTheFreeHandAwayFromTheBladeAndReturnsItToGuard() {
        var guard = ClawTimeline.Pose.IDLE;
        var inspect = attackAt(ClawTimeline.INSPECT_HOLD_START + 1);
        var returnPose = attackAt(ClawTimeline.ATTACK_TICKS + 2);
        var guardHand = ClawArmPose.supportPosition(false, guard);
        var inspectHand = ClawArmPose.supportPosition(false, inspect);
        assertTrue(inspectHand.x < guardHand.x - .4f);
        assertTrue(inspectHand.y > guardHand.y + 3.5f);
        assertEquals(-inspectHand.x, ClawArmPose.supportPosition(true, inspect).x, 1e-5f);
        assertEquals(guardHand, ClawArmPose.supportPosition(false, returnPose));
    }
}
