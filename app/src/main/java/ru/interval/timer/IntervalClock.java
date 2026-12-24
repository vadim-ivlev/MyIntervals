package ru.interval.timer;

/** Pure timer math. All timestamps must come from a monotonic clock. */
public final class IntervalClock {
    public static final int MAX_SECONDS = 3600;
    private long startedAt;
    private long durationMs = 60_000;
    private long stoppedElapsed;
    private boolean running;

    public void startSeconds(int seconds, long now) {
        if (seconds < 1 || seconds > MAX_SECONDS) throw new IllegalArgumentException("Seconds must be 1..3600");
        durationMs = seconds * 1000L;
        startedAt = now;
        stoppedElapsed = 0;
        running = true;
    }

    public void stop(long now) {
        if (running) stoppedElapsed = Math.max(0, now - startedAt);
        running = false;
    }

    public Snapshot snapshot(long now) {
        long total = running ? Math.max(0, now - startedAt) : stoppedElapsed;
        return new Snapshot(running, durationMs, total / durationMs, total % durationMs);
    }

    public static final class Snapshot {
        public final boolean running;
        public final long durationMs, completed, elapsedMs;
        Snapshot(boolean running, long durationMs, long completed, long elapsedMs) {
            this.running = running;
            this.durationMs = durationMs;
            this.completed = completed;
            this.elapsedMs = elapsedMs;
        }
    }
}
