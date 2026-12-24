package ru.interval.timer;

/** Emits a single midpoint event per running interval, never a stale event after rollover. */
public final class IntervalCues {
    private long lastMidpoint = -1;

    public void reset() { lastMidpoint = -1; }

    public boolean midpointReached(IntervalClock.Snapshot state) {
        if (!state.running || state.elapsedMs < state.durationMs / 2 || lastMidpoint == state.completed) return false;
        lastMidpoint = state.completed;
        return true;
    }
}
