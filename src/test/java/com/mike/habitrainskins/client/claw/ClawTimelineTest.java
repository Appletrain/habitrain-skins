package com.mike.habitrainskins.client.claw;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClawTimelineTest {
    private static final float EPS = 1e-5f;

    @Test void cameraKickPeaksWithTheCutAndSettlesOrCancelsCleanly() {
        var t = released();
        assertEquals(ClawTimeline.CameraMotion.ZERO, t.cameraMotion(0));
        advance(t, (int) ClawKeyframes.IMPACT - ClawTimeline.RELEASE_AGE);
        assertTrue(t.cameraMotion(1).yaw() > .5f);
        assertTrue(t.cameraMotion(1).pitch() < -.7f);
        advance(t, 18);
        assertEquals(ClawTimeline.CameraMotion.ZERO, t.cameraMotion(1));

        var interrupted = released();
        advance(interrupted, 1);
        interrupted.tick(true, false, 0);
        advance(interrupted, 5);
        assertEquals(ClawTimeline.CameraMotion.ZERO, interrupted.cameraMotion(1));
    }

    private static ClawTimeline released() {
        var timeline = new ClawTimeline();
        advance(timeline, ClawTimeline.DRAW_TICKS + 2);
        for (int i = 0; i < 8; i++) timeline.tick(true, false, 0);
        assertEquals(1, timeline.pose(1).charge(), EPS);
        timeline.tick(false, false, 0);
        return timeline;
    }

    private static void advance(ClawTimeline t, int ticks) {
        for (int i = 0; i < ticks; i++) t.tick(false, false, 0);
    }

    @Test void drawRaisesKnifeRollsOnRingAndCatchesLowReverseGrip() {
        var t = new ClawTimeline();
        advance(t, 7);
        assertEquals(1, t.pose(1).drawLift(), EPS);
        assertTrue(ClawRenderer.wristDegrees(t.pose(1))[0] > 60);
        for (int age = 7; age < 17; age++) {
            for (float p : new float[]{0, .25f, .5f, .75f, 1}) {
                var pose = t.pose(p);
                if (pose.drawRoll() > 0 && pose.drawRoll() < 1)
                    assertEquals(1, pose.drawRing(), EPS, "ring must stay on palm during the roll");
            }
            t.tick(false, false, 0);
        }
        assertEquals(360, ClawRenderer.rollDegrees(t.pose(1)), EPS);
        advance(t, 12);
        assertEquals(ClawTimeline.Pose.IDLE, t.pose(1));
    }

    @Test void upwardCutRecoversAndFlowsIntoOneHeldInspection() {
        var t = released();
        advance(t, ClawTimeline.CUT_PEAK - ClawTimeline.RELEASE_AGE);
        assertEquals(1, t.pose(1).slash(), EPS);
        assertEquals(0, t.pose(1).ringGrip(), EPS, "wrist turns while the handle stays seated");
        assertEquals(0, ClawRenderer.rollDegrees(t.pose(1)), EPS, "the cut has no finger spin");
        var idleArm = ClawArmPose.position(true, true, ClawTimeline.Pose.IDLE);
        var cutArm = ClawArmPose.position(true, true, t.pose(1));
        assertTrue(ClawArmPoseTest.palm(t.pose(1)).y < ClawArmPoseTest.palm(ClawTimeline.Pose.IDLE).y - 7,
                "the actual hand must rise through a large arc");
        assertTrue(ClawArmPose.firstPerson(true, 0, 0, t.pose(1)).x
                < ClawArmPose.firstPerson(true, 0, 0, ClawTimeline.Pose.IDLE).x - .7f,
                "forearm must turn up through the cut");
        assertTrue(cutArm.z > idleArm.z, "high follow-through should come nearer the camera");
        advance(t, 16 - ClawTimeline.CUT_PEAK);
        assertTrue(t.pose(1).recoil() > .9f);
        advance(t, ClawTimeline.INSPECT_START + 6 - 16);
        assertEquals(1, t.pose(1).inspectLift(), EPS);
        for (int age = ClawTimeline.INSPECT_START + 6; age < ClawTimeline.INSPECT_START + 12; age++) {
            var pose = t.pose(1);
            if (pose.inspectRoll() > 0 && pose.inspectRoll() < 1)
                assertEquals(1, pose.inspectRing(), EPS);
            t.tick(false, false, 0);
        }
        assertEquals(360, ClawRenderer.rollDegrees(t.pose(1)), EPS);
        advance(t, ClawTimeline.INSPECT_HOLD_START - (ClawTimeline.INSPECT_START + 12));
        for (int i = ClawTimeline.INSPECT_HOLD_START; i <= ClawTimeline.INSPECT_HOLD_END; i++) {
            var pose = t.pose(1);
            assertEquals(1, pose.inspectHold(), EPS, "inspection should stay still");
            assertEquals(1, pose.ringGrip(), EPS, "keep the ring around the finger during inspection");
            assertEquals(0, pose.slash(), EPS);
            t.tick(false, false, 0);
        }
        advance(t, ClawTimeline.ATTACK_TICKS - ClawTimeline.INSPECT_HOLD_END + 2);
        assertEquals(ClawTimeline.Pose.IDLE, t.pose(1));
    }

    @Test void renderInterpolationIsContinuousThroughDrawAttackAndFinalReturn() {
        var draw = new ClawTimeline();
        for (int i = 0; i <= ClawTimeline.DRAW_TICKS + 2; i++) {
            var before = draw.pose(1);
            draw.tick(false, false, 0);
            assertSameMotion(before, draw.pose(0));
        }
        var attack = released();
        for (int i = 0; i <= ClawTimeline.ATTACK_TICKS + 2; i++) {
            var before = attack.pose(1);
            attack.tick(false, false, 0);
            assertSameMotion(before, attack.pose(0));
        }
    }

    @Test void releaseAndImmediateServerSwingAreOneAttackButOrdinarySwingsWork() {
        var t = released();
        t.tick(false, true, 0);
        t.tick(false, true, 1);
        advance(t, 4);
        assertEquals(1, t.pose(1).slash(), EPS, "server echo must not restart the cut");
        var ordinary = new ClawTimeline();
        advance(ordinary, ClawTimeline.DRAW_TICKS + 2);
        ordinary.tick(false, true, 0);
        advance(ordinary, ClawTimeline.CUT_PEAK);
        assertEquals(1, ordinary.pose(1).slash(), EPS);
    }

    @Test void quickTapDoesNotProduceAnAttack() {
        var t = new ClawTimeline();
        t.tick(true, false, 0);
        t.tick(false, false, 0);
        for (int i = 0; i < 140; i++) {
            assertEquals(0, t.pose(.5f).slash(), EPS);
            assertEquals(0, t.pose(.5f).inspectHold(), EPS);
            t.tick(false, false, 0);
        }
    }

    @Test void newAttackInterruptsDrawRingRollInspectionOrReturn() {
        for (int age : new int[]{11, 26, 40, 100, 126}) {
            var t = released();
            if (age == 11) {
                t = new ClawTimeline();
                advance(t, age);
            } else advance(t, age);
            var before = t.pose(1);
            t.tick(false, true, 0);
            assertSameMotion(before, t.pose(0));
            advance(t, ClawTimeline.CUT_PEAK);
            assertEquals(1, t.pose(1).slash(), EPS,
                    "cosmetic animation blocked a new cut at " + age);
        }
    }

    @Test void chargingDuringInspectionReturnsToGuardAndCanReleaseAgain() {
        var t = released();
        advance(t, 50);
        var before = t.pose(1);
        t.tick(true, false, 0);
        assertSameMotion(before, t.pose(0));
        for (int i = 0; i < 8; i++) t.tick(true, false, 0);
        assertEquals(0, t.pose(1).inspectHold(), EPS);
        t.tick(false, false, 0);
        advance(t, ClawTimeline.CUT_PEAK);
        assertEquals(1, t.pose(1).slash(), EPS);
    }

    private static void assertSameMotion(ClawTimeline.Pose a, ClawTimeline.Pose b) {
        assertEquals(a.equip(), b.equip(), EPS);
        assertEquals(a.charge(), b.charge(), EPS);
        assertEquals(a.drawLift(), b.drawLift(), EPS);
        assertTurn(a.drawRoll(), b.drawRoll());
        assertEquals(a.drawRing(), b.drawRing(), EPS);
        assertEquals(a.windup(), b.windup(), EPS);
        assertEquals(a.slash(), b.slash(), EPS);
        assertEquals(a.recoil(), b.recoil(), EPS);
        assertEquals(a.inspectLift(), b.inspectLift(), EPS);
        assertTurn(a.inspectRoll(), b.inspectRoll());
        assertEquals(a.inspectRing(), b.inspectRing(), EPS);
        assertEquals(a.inspectHold(), b.inspectHold(), EPS);
        assertFrame(a.frame(), b.frame());
    }

    private static void assertFrame(ClawKeyframes.Frame a, ClawKeyframes.Frame b) {
        assertEquals(a.knife().x(), b.knife().x(), EPS);
        assertEquals(a.knife().y(), b.knife().y(), EPS);
        assertEquals(a.knife().z(), b.knife().z(), EPS);
        assertEquals(a.knife().rx(), b.knife().rx(), EPS);
        assertEquals(a.knife().ry(), b.knife().ry(), EPS);
        assertEquals(a.knife().rz(), b.knife().rz(), EPS);
        assertEquals(a.support().x(), b.support().x(), EPS);
        assertEquals(a.support().y(), b.support().y(), EPS);
        assertEquals(a.support().z(), b.support().z(), EPS);
        assertEquals(a.support().rx(), b.support().rx(), EPS);
        assertEquals(a.support().ry(), b.support().ry(), EPS);
        assertEquals(a.support().rz(), b.support().rz(), EPS);
        assertEquals(a.wristZ(), b.wristZ(), 1e-4f);
        assertEquals(a.wristX(), b.wristX(), 1e-4f);
        assertEquals(a.wristY(), b.wristY(), 1e-4f);
        assertEquals(a.body().yaw(), b.body().yaw(), EPS);
        assertEquals(a.body().pitch(), b.body().pitch(), EPS);
        assertEquals(a.body().freeArm(), b.body().freeArm(), EPS);
    }

    @Test void referenceCutKeepsTheHandHighThenRecoversByADifferentRoute() {
        var t = released();
        advance(t, 6 - ClawTimeline.RELEASE_AGE);
        var first = t.pose(1).frame().knife();
        for (int age = 6; age <= 10; age++) {
            var arm = t.pose(1).frame().knife();
            assertTrue(arm.rx() < -2.4f, "0.25-0.50 s high hold was lost at " + age);
            assertTrue(ClawArmPoseTest.palm(t.pose(1)).y < -5, "high hand dropped too early");
            t.tick(false, false, 0);
        }
        advance(t, 8);
        var recovered = t.pose(1).frame().knife();
        assertTrue(recovered.x() > first.x() + 2.5f, "recovery must move inward");
        assertTrue(recovered.y() > first.y() + 1, "recovery must move down");
        advance(t, 3);
        assertFrame(ClawKeyframes.IDLE, t.pose(1).frame());
        for (int age = 22; age <= ClawTimeline.INSPECT_START; age++) {
            assertFrame(ClawKeyframes.IDLE, t.pose(1).frame());
            assertEquals(0, t.pose(1).inspectLift(), EPS,
                    "inspection must wait until the complete 1.4 second attack clip ends");
            assertEquals(0, t.pose(1).ringGrip(), EPS);
            t.tick(false, false, 0);
        }
    }

    @Test void chargedReleaseStrikesFromTheLoadInsteadOfDippingAgain() {
        var charged = released();
        var guard = ClawArmPoseTest.palm(ClawTimeline.Pose.IDLE);
        for (float p : new float[]{0, .25f, .5f, .75f, 1}) {
            assertTrue(ClawArmPoseTest.palm(charged.pose(p)).y > guard.y + 3,
                    "a charged release must not first return to the guard");
        }
        advance(charged, (int) ClawKeyframes.IMPACT - ClawTimeline.RELEASE_AGE);
        assertTrue(ClawArmPoseTest.palm(charged.pose(1)).y < guard.y - 7,
                "the blade reaches its stop one tick after a charged release");
        var swing = new ClawTimeline();
        advance(swing, ClawTimeline.DRAW_TICKS + 2);
        swing.tick(false, true, 0);
        advance(swing, 2);
        assertTrue(ClawArmPoseTest.palm(swing.pose(1)).y > guard.y + 3,
                "an ordinary swing keeps its own anticipation");
    }

    @Test void strikeAcceleratesWithALaggingWristThenOvershootsAndSettles() {
        var start = frameAt(ClawKeyframes.STRIKE_START);
        var early = frameAt(3.9f);
        var late = frameAt(4.5f);
        float first = ClawArmPoseTest.palm(poseOf(start)).distance(ClawArmPoseTest.palm(poseOf(early)));
        float second = ClawArmPoseTest.palm(poseOf(early)).distance(ClawArmPoseTest.palm(poseOf(late)));
        assertTrue(second > 1.5f * first, "the cut must accelerate, not move at an even pace");
        assertTrue(early.knife().rx() < start.knife().rx() - .2f, "the forearm leads the strike");
        assertTrue(early.wristZ() < 40 && late.wristZ() > 100, "the wrist lags, then whips through");
        float overshoot = frameAt(ClawKeyframes.IMPACT).knife().rx();
        float rebound = frameAt(5.8f).knife().rx();
        float settled = frameAt(6.6f).knife().rx();
        assertTrue(overshoot < settled - .1f, "the arm must fly past the held high pose");
        assertTrue(rebound > settled, "the hard stop rebounds before it settles");
        assertTrue(frameAt(ClawKeyframes.IMPACT).wristZ() > frameAt(6.6f).wristZ(),
                "the wrist overshoots with the arm");
        assertTrue(ClawArmPoseTest.palm(poseOf(frameAt(17.6f))).y
                > ClawArmPoseTest.palm(ClawTimeline.Pose.IDLE).y, "the guard catch sinks before settling");
    }

    @Test void heldFullChargeMovesOnlySlightlyUpAndDownAndStaysContinuous() {
        var t = new ClawTimeline();
        advance(t, ClawTimeline.DRAW_TICKS + 2);
        for (int i = 0; i < ClawTimeline.CHARGE_TICKS; i++) t.tick(true, false, 0);
        var stillFrame = t.pose(1).frame();
        var still = stillFrame.knife();
        t.tick(true, false, 0);
        assertFrame(stillFrame, t.pose(1).frame());
        assertEquals(still.y(), t.pose(1).frame().knife().y(), EPS,
                "no tremble right after reaching full charge");
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (int i = 0; i < 200; i++) {
            var previous = t.pose(1);
            t.tick(true, false, 0);
            assertSameMotion(previous, t.pose(0));
            for (float p : new float[]{0, .25f, .5f, .75f, 1}) {
                var frame = t.pose(p).frame();
                var arm = frame.knife();
                min = Math.min(min, arm.y());
                max = Math.max(max, arm.y());
                assertTrue(Math.abs(arm.y() - still.y()) <= .18001f, "long holds must stay gentle");
                assertEquals(still.x(), arm.x(), EPS, "no sideways shake");
                assertEquals(still.z(), arm.z(), EPS, "no depth shake");
                assertEquals(still.rx(), arm.rx(), EPS);
                assertEquals(still.ry(), arm.ry(), EPS);
                assertEquals(still.rz(), arm.rz(), EPS);
                assertEquals(stillFrame.support(), frame.support());
                assertEquals(stillFrame.wristZ(), frame.wristZ(), EPS);
                assertEquals(stillFrame.wristX(), frame.wristX(), EPS);
                assertEquals(stillFrame.wristY(), frame.wristY(), EPS);
                assertEquals(stillFrame.body(), frame.body());
            }
        }
        assertTrue(max - min > .3f, "a held charge must have visible vertical motion");
        assertTrue(max - min <= .36001f, "the vertical motion stays small");
        var before = t.pose(1);
        t.tick(false, false, 0);
        assertSameMotion(before, t.pose(0));
    }

    @Test void heldLocalUseSurvivesAutomaticItemRestartsAndAttacksOnlyOnRelease() {
        var t = new ClawTimeline();
        advance(t, ClawTimeline.DRAW_TICKS + 2);
        for (int i = 0; i < 12; i++) t.tick(false, false, 0, true);
        assertEquals(0, t.pose(1).charge(), EPS, "a rejected use must not start charging");
        for (int i = 0; i < 600; i++) {
            var before = t.pose(1);
            boolean restarting = i % 110 >= 108;
            t.tick(!restarting, restarting, 0, true);
            assertSameMotion(before, t.pose(0));
            assertEquals(0, t.pose(1).slash(), EPS, "holding use must not trigger an automatic cut");
            assertEquals(0, t.pose(1).inspectHold(), EPS);
            if (i >= ClawTimeline.CHARGE_TICKS) assertEquals(1, t.pose(1).charge(), EPS);
        }
        var before = t.pose(1);
        t.tick(false, false, 0, false);
        assertSameMotion(before, t.pose(0));
        advance(t, ClawTimeline.CUT_PEAK - ClawTimeline.RELEASE_AGE);
        assertEquals(1, t.pose(1).slash(), EPS, "releasing use still produces the charged cut");
    }

    private static ClawKeyframes.Frame frameAt(float age) { return ClawKeyframes.sample(-1, age, 0); }

    private static ClawTimeline.Pose poseOf(ClawKeyframes.Frame frame) {
        return new ClawTimeline.Pose(1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, frame);
    }

    private static void assertTurn(float a, float b) {
        assertEquals(Math.sin(a * Math.PI * 2), Math.sin(b * Math.PI * 2), EPS);
        assertEquals(Math.cos(a * Math.PI * 2), Math.cos(b * Math.PI * 2), EPS);
    }
}
