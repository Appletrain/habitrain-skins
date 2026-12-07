package com.mike.habitrainskins.client.wand;

import org.junit.jupiter.api.Test;
import java.util.function.IntPredicate;
import static com.mike.habitrainskins.client.wand.WandKeyframes.*;
import static org.junit.jupiter.api.Assertions.*;

class WandTimelineTest {
    private static WandTimeline ready() {
        WandTimeline state = new WandTimeline();
        for (int i = 0; i < 20; i++) state.tick(false);
        return state;
    }

    private static void assertSameFrame(Frame a, Frame b, float eps, String message) {
        for (int c = 0; c < CHANNELS; c++) {
            float delta = a.get(c) - b.get(c);
            if (c == WRIST_PITCH || c == WRIST_ROLL) delta = wrapDegrees(delta);
            assertEquals(0, delta, c == WRIST_PITCH || c == WRIST_ROLL ? eps * 60 : eps,
                    message + " channel " + c + ": " + a + " vs " + b);
        }
    }

    /** Runs a scripted input and checks every tick boundary and every sub-tick step. */
    private static void assertContinuous(WandTimeline state, int ticks, IntPredicate charging, IntPredicate swing) {
        int swingTime = 0;
        for (int tick = 0; tick < ticks; tick++) {
            var before = state.pose(1);
            boolean swinging = swing.test(tick);
            swingTime = swinging ? swingTime + 1 : 0;
            state.tick(charging.test(tick), swinging, swingTime);
            var after = state.pose(0);
            assertSameFrame(before.third(), after.third(), 1e-4f, "third-person jump at tick " + tick);
            assertSameFrame(before.first(), after.first(), 1e-4f, "first-person jump at tick " + tick);
            var previous = after;
            for (int step = 1; step <= 10; step++) {
                var next = state.pose(step / 10f);
                for (var frames : new Frame[][]{{previous.third(), next.third()}, {previous.first(), next.first()}}) {
                    for (int c : new int[]{ARM_X, ARM_Y, ARM_Z, SUPPORT_X, BODY_YAW, BODY_PITCH})
                        assertTrue(Math.abs(frames[1].get(c) - frames[0].get(c)) < .45f,
                                "pop in channel " + c + " at tick " + tick + "." + step);
                }
                previous = next;
            }
        }
    }

    @Test void everyActionIsContinuousAcrossTicksAndFrames() {
        // Draw, full charge, smash, sweep, short cancel, sweep interrupting a smash, charge interrupting a draw.
        assertContinuous(new WandTimeline(), 140, t -> (t >= 20 && t < 32) || (t >= 90 && t < 92),
                t -> t >= 60 && t < 66 || t >= 105 && t < 108);
        assertContinuous(new WandTimeline(), 60, t -> t >= 5 && t < 15 || t >= 17 && t < 30, t -> t == 16);
        WandTimeline killed = ready();
        for (int i = 0; i < 10; i++) killed.tick(true);
        killed.tick(false);
        killed.killed();
        assertContinuous(killed, 50, t -> false, t -> false);
    }

    @Test void mechanismAcceleratesOnPickupAndChargeThenDeceleratesWithoutPhaseJumps() {
        WandTimeline state = new WandTimeline();
        double speed = 0;
        for (int i = 0; i < 60; i++) {
            double angle = state.pose(1).rotorTime();
            state.tick(false);
            assertEquals(angle, state.pose(0).rotorTime(), 1e-8);
            double nextSpeed = state.pose(1).rotorTime() - angle;
            assertTrue(nextSpeed >= speed);
            speed = nextSpeed;
        }
        assertEquals(2.5, speed, .002);
        for (int i = 0; i < 60; i++) {
            double angle = state.pose(1).rotorTime();
            state.tick(true);
            assertEquals(angle, state.pose(0).rotorTime(), 1e-8);
            double nextSpeed = state.pose(1).rotorTime() - angle;
            assertTrue(nextSpeed >= speed);
            speed = nextSpeed;
        }
        assertEquals(WandTimeline.CHARGED_SPEED, speed, .002);
        for (int i = 0; i < 100; i++) {
            double angle = state.pose(1).rotorTime();
            state.tick(false);
            assertEquals(angle, state.pose(0).rotorTime(), 1e-8);
            double nextSpeed = state.pose(1).rotorTime() - angle;
            assertTrue(nextSpeed <= speed + 1e-6);
            assertTrue(nextSpeed >= 2.5);
            double previous = angle;
            for (int frame = 1; frame <= 10; frame++) {
                double sampled = state.pose(frame / 10f).rotorTime();
                assertTrue(sampled > previous, "no reverse rotation on release");
                previous = sampled;
            }
            speed = nextSpeed;
        }
        assertEquals(2.5, speed, .002);
    }

    @Test void drawEndsOnTheGuardAndEveryClipReturnsToIt() {
        WandTimeline state = new WandTimeline();
        assertEquals(0, state.pose(1).equip());
        for (int i = 0; i < 3; i++) state.tick(false);
        assertEquals(1, state.pose(1).equip());
        for (Track track : new Track[]{DRAW, SMASH, SWEEP, FLOURISH}) {
            assertSameFrame(GUARD_THIRD_FRAME, sample(track.third(), track.length()), 1e-6f, "third end");
            assertSameFrame(GUARD_FIRST_FRAME, sample(track.first(), track.length()), 1e-6f, "first end");
            assertEquals(track.length(), track.first()[track.first().length - 1].tick(),
                    "both views share one timeline");
        }
        for (int i = 0; i < 30; i++) state.tick(false);
        assertEquals(WandTimeline.Clip.IDLE, state.clip());
    }

    @Test void fullChargeCocksTheStaffAndReleaseSmashesWithTheBurstOnImpact() {
        WandTimeline state = ready();
        for (int i = 0; i < 8; i++) state.tick(true);
        assertEquals(1, state.pose(1).charge());
        var charged = state.pose(1).third();
        assertTrue(charged.get(ARM_X) < -3, "staff raised overhead");
        assertTrue(charged.get(SUPPORT_WEIGHT) > .99f, "free hand aims while charged");
        assertTrue(charged.get(BODY_YAW) < 0, "shoulders coil back");
        state.tick(false);
        assertEquals(WandTimeline.Clip.SMASH, state.clip());
        assertEquals(0, state.pose(0).burst(), "nothing flashes before the staff lands");
        float fastest = 0, fastestAt = -1, peak = 0, firstBurst = -1, previousArm = state.pose(0).third().get(ARM_X);
        for (int tick = 0; tick < 16; tick++) {
            for (int step = 1; step <= 10; step++) {
                var pose = state.pose(step / 10f);
                float time = tick + step / 10f;
                float speed = Math.abs(pose.third().get(ARM_X) - previousArm);
                if (speed > fastest) { fastest = speed; fastestAt = time; }
                if (firstBurst < 0 && pose.burst() > .05f) firstBurst = time;
                peak = Math.max(peak, pose.burst());
                previousArm = pose.third().get(ARM_X);
            }
            state.tick(false);
        }
        assertTrue(fastestAt <= SMASH_IMPACT, "the swing is fastest before the impact, then brakes");
        assertTrue(fastest > .15f, "a whole arm swing within a few frames");
        assertTrue(firstBurst >= SMASH_IMPACT - .1f && firstBurst <= SMASH_IMPACT + .5f,
                "burst starts on the impact frame: " + firstBurst);
        assertTrue(peak > .95f, "release on a miss must still burst");
        for (int i = 0; i < 10; i++) state.tick(false);
        assertEquals(WandTimeline.Clip.IDLE, state.clip());
        assertEquals(0, state.pose(1).charge(), 1e-6);
        assertEquals(0, state.pose(1).burst());
    }

    @Test void smashLeansIntoTheTargetAndKicksTheCamera() {
        WandTimeline state = ready();
        for (int i = 0; i < 8; i++) state.tick(true);
        state.tick(false);
        state.tick(false);
        var impact = state.pose(1);
        assertTrue(impact.third().get(BODY_PITCH) > .1f && impact.third().get(BODY_YAW) > .1f);
        assertTrue(impact.third().get(ARM_X) > -1, "arm finishes forward and low");
        assertTrue(impact.camera().pitch() > 1.5f, "first-person view dips on impact");
    }

    @Test void quickCancelLowersWithASmallSparkAndOrdinarySwingSweeps() {
        WandTimeline cancelled = ready(), ordinary = ready();
        cancelled.tick(true);
        cancelled.tick(true);
        cancelled.tick(false);
        cancelled.tick(false);
        assertEquals(WandTimeline.Clip.IDLE, cancelled.clip());
        assertTrue(cancelled.pose(1).burst() > 0 && cancelled.pose(1).burst() < .6f);
        ordinary.tick(false, true, 0);
        ordinary.tick(false, true, 1);
        assertEquals(WandTimeline.Clip.SWEEP, ordinary.clip());
        assertEquals(0, ordinary.pose(1).burst());
        assertTrue(ordinary.pose(1).camera().yaw() != 0);
    }

    @Test void contactSwingAfterReleaseDoesNotRestartTheStrike() {
        WandTimeline expected = ready(), echoed = ready();
        for (int i = 0; i < 12; i++) { expected.tick(true); echoed.tick(true); }
        expected.tick(false); echoed.tick(false);
        for (int i = 0; i < 7; i++) {
            expected.tick(false);
            echoed.tick(false, i >= 2 && i < 6, Math.max(0, i - 2));
            assertEquals(expected.pose(.5f), echoed.pose(.5f));
        }
        for (int i = 0; i < 20; i++) echoed.tick(false);
        echoed.tick(false, true, 0);
        echoed.tick(false, true, 1);
        assertEquals(WandTimeline.Clip.SWEEP, echoed.clip());
    }

    @Test void killDuringTheSmashWaitsForTheFollowThroughThenTwirls() {
        WandTimeline state = ready();
        for (int i = 0; i < 10; i++) state.tick(true);
        state.tick(false);
        state.killed();
        assertEquals(0, state.pose(0).flare());
        float peak = 0;
        int flourishAt = -1;
        for (int i = 0; i < WandTimeline.KILL_TICKS + 2; i++) {
            float previousFlare = state.pose(1).flare();
            state.tick(false);
            assertEquals(previousFlare, state.pose(0).flare(), 1e-6);
            if (flourishAt < 0 && state.clip() == WandTimeline.Clip.FLOURISH) flourishAt = i;
            peak = Math.max(peak, state.pose(.5f).flare());
        }
        assertTrue(flourishAt >= 5, "the smash lands before the flourish: " + flourishAt);
        assertTrue(peak > .98f);
        assertEquals(0, state.pose(1).flare());
        assertEquals(1, state.pose(1).wave());
        assertEquals(WandTimeline.Clip.IDLE, state.clip());
    }

    @Test void heldChargeTremblesButStaysBounded() {
        WandTimeline state = ready();
        for (int i = 0; i < 12; i++) state.tick(true);
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (int i = 0; i < 60; i++) {
            state.tick(true);
            float arm = state.pose(.5f).third().get(ARM_X);
            min = Math.min(min, arm);
            max = Math.max(max, arm);
        }
        assertTrue(max - min > .01f, "tension is visible while holding");
        assertTrue(max - min < .15f, "the tremor never becomes a flail");
    }

    @Test void renderSamplingDoesNotAdvanceTimeAndPlayersRemainIndependent() {
        WandTimeline a = new WandTimeline(), b = new WandTimeline();
        a.tick(true); b.tick(false); a.killed(); a.tick(false);
        var pose = a.pose(.5f);
        for (int i = 0; i < 100; i++) assertEquals(pose, a.pose(.5f));
        assertEquals(0, b.pose(1).charge());
        assertEquals(0, b.pose(1).flare());
    }
}
