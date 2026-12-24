package ru.interval.timer;

public final class IntervalClockTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        IntervalClock clock = new IntervalClock();
        clock.startSeconds(60, 1000);
        check(clock.snapshot(1000).running, "starts running");
        check(clock.snapshot(60_999).completed == 0, "no early completion");
        check(clock.snapshot(61_000).completed == 1, "exact boundary completes first interval");
        check(clock.snapshot(61_000).elapsedMs == 0, "next interval starts immediately");
        check(clock.snapshot(183_500).completed == 3, "delayed callbacks do not cause drift");
        check(clock.snapshot(183_500).elapsedMs == 2500, "remainder preserved");
        clock.stop(184_000);
        check(!clock.snapshot(999_999).running, "stops");
        check(clock.snapshot(999_999).elapsedMs == 3000, "stopped progress frozen");
        clock.startSeconds(3600, 1_000_000);
        check(clock.snapshot(4_600_000).completed == 1, "60 minute boundary");
        check(clock.snapshot(1_000_000).completed == 0, "restart resets count");
        for (int invalid : new int[]{-1, 0, 3601, Integer.MAX_VALUE}) {
            boolean rejected = false;
            try { clock.startSeconds(invalid, 0); } catch (IllegalArgumentException expected) { rejected = true; }
            check(rejected, "reject invalid interval " + invalid);
        }
        clock.startSeconds(60, 0);
        check(clock.snapshot(60_000L * 100_000).completed == 100_000, "long session");
        IntervalCues cues = new IntervalCues();
        clock.startSeconds(60, 0);
        check(!cues.midpointReached(clock.snapshot(29_999)), "no early midpoint beep");
        check(cues.midpointReached(clock.snapshot(30_000)), "beep at exact midpoint");
        check(!cues.midpointReached(clock.snapshot(30_200)), "no repeated beep");
        check(!cues.midpointReached(clock.snapshot(60_000)), "no midpoint beep at interval rollover");
        check(cues.midpointReached(clock.snapshot(90_000)), "next interval has its own beep");
        clock.stop(91_000);
        check(!cues.midpointReached(clock.snapshot(99_000)), "no beep after stop");
        clock.startSeconds(60, 100_000);
        cues.reset();
        check(cues.midpointReached(clock.snapshot(130_000)), "restart resets midpoint tracking");
        cues.reset();
        check(!cues.midpointReached(clock.snapshot(160_100)), "delayed callback does not emit stale beep");
        check(cues.midpointReached(clock.snapshot(191_000)), "delayed callback in second half emits once");
        clock.startSeconds(3600, 0);
        cues.reset();
        check(!cues.midpointReached(clock.snapshot(1_799_999)), "long interval no early beep");
        check(cues.midpointReached(clock.snapshot(1_800_000)), "long interval midpoint");
        clock.startSeconds(1, 0);
        cues.reset();
        check(clock.snapshot(999).completed == 0, "one second interval no early completion");
        check(clock.snapshot(1000).completed == 1, "one second interval completes");
        check(!cues.midpointReached(clock.snapshot(499)), "one second interval no early beep");
        check(cues.midpointReached(clock.snapshot(500)), "one second interval midpoint");
        clock.startSeconds(75, 1000);
        check(clock.snapshot(75_999).completed == 0, "mixed minutes and seconds no early completion");
        check(clock.snapshot(76_000).completed == 1, "one minute fifteen seconds completes");
        check(clock.snapshot(153_500).elapsedMs == 2500, "mixed duration remainder after multiple intervals");
        clock.startSeconds(3, 0);
        cues.reset();
        check(!cues.midpointReached(clock.snapshot(1499)), "odd seconds no early midpoint");
        check(cues.midpointReached(clock.snapshot(1500)), "odd seconds exact fractional midpoint");
        System.out.println("All IntervalClock tests passed.");
    }
}
