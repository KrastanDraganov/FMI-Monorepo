package bg.sofia.uni.fmi.mpr.dfs.algorithm;

import java.time.Duration;

public final class CancellationToken {

    private final boolean hasDeadline;
    private final long deadlineNanos;

    private volatile boolean cancelled;

    private CancellationToken(boolean hasDeadline, long deadlineNanos) {
        this.hasDeadline = hasDeadline;
        this.deadlineNanos = deadlineNanos;
    }

    public static CancellationToken none() {
        return new CancellationToken(false, 0);
    }

    public static CancellationToken withTimeout(Duration timeout) {
        return new CancellationToken(true, System.nanoTime() + timeout.toNanos());
    }

    public void cancel() {
        cancelled = true;
    }

    public boolean isCancelled() {
        if (cancelled) {
            return true;
        }

        if (hasDeadline && System.nanoTime() - deadlineNanos >= 0) {
            cancelled = true;
        }

        return cancelled;
    }
}
