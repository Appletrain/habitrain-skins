package com.mike.habitrainskins.client.knife;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class McsKnifeTimelineTest {
    private static McsKnifeTimeline timeline() { return new McsKnifeTimeline(.9167f, 1.0333f, 6.0833f); }

    @Test void equipDrawAndEveryAttackAutomaticallyLeadIntoInspectionAndIdle() {
        var timeline = timeline();
        assertEquals("draw", timeline.frame(0).clip());
        for (int tick = 0; tick < 22; tick++) timeline.tick(false, 0);
        assertEquals(McsKnifeTimeline.Frame.IDLE, timeline.frame(0));
        timeline.tick(true, 0);
        assertEquals("melee_push", timeline.frame(0).clip());
        for (int tick = 1; tick <= 20; tick++) timeline.tick(tick < 6, tick % 6);
        var transition = timeline.frame(1);
        assertEquals("inspect", transition.clip());
        assertEquals("melee_push", transition.previous().clip());
        assertTrue(transition.blend() > 0 && transition.blend() < 1);
        for (int tick = 0; tick < 126; tick++) timeline.tick(false, 0);
        assertEquals(McsKnifeTimeline.Frame.IDLE, timeline.frame(0));
    }

    @Test void repeatedAttacksInterruptInspectionWithoutLosingTheOutgoingPose() {
        var timeline = timeline();
        timeline.tick(true, 0);
        for (int tick = 1; tick < 45; tick++) timeline.tick(tick < 6, tick % 6);
        assertEquals("inspect", timeline.frame(0).clip());
        var outgoing = timeline.frame(1);
        timeline.tick(true, 0);
        var interrupted = timeline.frame(0);
        assertEquals("melee_push", interrupted.clip());
        assertEquals(0, interrupted.seconds());
        assertEquals(0, interrupted.blend());
        assertEquals(outgoing, interrupted.previous());
        timeline.tick(true, 1);
        timeline.tick(true, 0); // A new vanilla swing can reset while swinging remains true.
        assertEquals(0, timeline.frame(0).seconds());
        for (int tick = 1; tick <= 5; tick++) timeline.tick(true, tick);
        assertNull(timeline.frame(0).previous());
    }

    private static void hold(McsKnifeTimeline timeline, int ticks, int duration) {
        for (int tick = 1; tick <= ticks; tick++) timeline.tick(true, tick, duration, false, 0);
    }

    @Test void chargeReachesAndHoldsTheWindupWithoutRunningTheAttackOrInspection() {
        var timeline = timeline();
        hold(timeline, 4, 8);
        assertEquals(McsKnifeTimeline.CHARGE_CLIP, timeline.frame(1).clip());
        assertEquals(.5f, timeline.frame(1).seconds(), .0001f);
        for (int tick = 5; tick <= 100; tick++) timeline.tick(true, tick, 8, tick == 15, 0);
        var held = timeline.frame(1);
        assertEquals(McsKnifeTimeline.CHARGE_CLIP, held.clip());
        assertEquals(1, held.seconds());
        assertNull(held.previous());
        assertTrue(held.heldSeconds() > 4);
    }

    @Test void releasingAChargedKnifeAttacksEvenWithoutAVanillaSwingAndThenEndsInIdle() {
        var timeline = timeline();
        hold(timeline, 12, 8);
        var held = timeline.frame(1);
        timeline.tick(false, 0, 8, false, 0);
        var release = timeline.frame(0);
        assertEquals(McsKnifeTimeline.CHARGED_ATTACK_CLIP, release.clip());
        assertEquals(0, release.seconds());
        assertEquals(held, release.previous());
        assertEquals(0, release.blend());
        timeline.tick(false, 0, 8, false, 0);
        assertNull(timeline.frame(0).previous());
        assertTrue(timeline.frame(0).seconds() > 0);
        for (int tick = 0; tick < 21; tick++) timeline.tick(false, 0);
        assertEquals("inspect", timeline.frame(0).clip());
        for (int tick = 0; tick < 125; tick++) timeline.tick(false, 0);
        assertEquals(McsKnifeTimeline.Frame.IDLE, timeline.frame(0));
    }

    @Test void earlyReleaseIncludingTheExactUpstreamThresholdReturnsToIdle() {
        for (int duration : new int[]{4, 8}) for (int heldTicks : new int[]{1, duration}) {
            var timeline = timeline();
            hold(timeline, heldTicks, duration);
            var held = timeline.frame(1);
            timeline.tick(false, 0, duration, false, 0);
            assertEquals("static_idle", timeline.frame(0).clip());
            assertEquals(held, timeline.frame(0).previous());
            for (int tick = 0; tick < 10; tick++) timeline.tick(false, 0);
            assertEquals(McsKnifeTimeline.Frame.IDLE, timeline.frame(0));
        }
    }

    @Test void upstreamShortChargeDurationReleasesAfterFiveTicks() {
        var timeline = timeline();
        hold(timeline, 4, 4);
        assertEquals(1, timeline.frame(1).seconds());
        timeline.tick(true, 5, 4, false, 0);
        timeline.tick(false, 0, 4, true, 0);
        assertEquals(McsKnifeTimeline.CHARGED_ATTACK_CLIP, timeline.frame(0).clip());
        assertEquals(0, timeline.frame(0).seconds());
    }

    @Test void delayedServerSwingDoesNotRestartTheReleaseButALaterAttackInterruptsInspection() {
        var timeline = timeline();
        hold(timeline, 12, 8);
        timeline.tick(false, 0, 8, false, 0);
        timeline.tick(false, 0, 8, true, 0);
        assertEquals(.05f, timeline.frame(0).seconds(), .0001f);
        for (int tick = 0; tick < 30; tick++) timeline.tick(false, 0);
        assertEquals("inspect", timeline.frame(1).clip());
        var outgoing = timeline.frame(1);
        timeline.tick(true, 0);
        assertEquals(outgoing, timeline.frame(0).previous());
        assertEquals(0, timeline.frame(0).seconds());
    }

    @Test void chargingInterruptsInspectionAndCanRestartDuringARelease() {
        var timeline = timeline();
        timeline.tick(true, 0);
        for (int tick = 0; tick < 30; tick++) timeline.tick(false, 0);
        var outgoing = timeline.frame(1);
        timeline.tick(true, 1, 8, false, 0);
        assertEquals(McsKnifeTimeline.CHARGE_CLIP, timeline.frame(0).clip());
        assertEquals(outgoing, timeline.frame(0).previous());
        for (int tick = 2; tick <= 10; tick++) timeline.tick(true, tick, 8, false, 0);
        timeline.tick(false, 0, 8, false, 0);
        timeline.tick(false, 0);
        outgoing = timeline.frame(1);
        timeline.tick(true, 1, 8, false, 0);
        assertEquals(outgoing, timeline.frame(0).previous());
        assertEquals(McsKnifeTimeline.CHARGE_CLIP, timeline.frame(0).clip());
    }

    @Test void holdTimeInterpolatesWithoutJumpingWhenFullChargeIsReached() {
        var timeline = timeline();
        hold(timeline, 8, 8);
        assertEquals(0, timeline.frame(1).heldSeconds());
        var outgoing = timeline.frame(1);
        timeline.tick(true, 9, 8, false, 0);
        assertEquals(outgoing, timeline.frame(0));
        assertEquals(.025f, timeline.frame(.5f).heldSeconds(), .0001f);
        assertEquals(.05f, timeline.frame(1).heldSeconds(), .0001f);
    }
}
