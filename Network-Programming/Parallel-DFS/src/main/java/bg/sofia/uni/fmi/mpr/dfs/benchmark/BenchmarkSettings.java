package bg.sofia.uni.fmi.mpr.dfs.benchmark;

import java.util.ArrayList;
import java.util.List;

public record BenchmarkSettings(BenchmarkMode mode, int source, int maxThreads, int warmupRuns, int measuredRuns) {

    public BenchmarkSettings {
        if (mode == null) {
            throw new IllegalArgumentException("Benchmark mode is required");
        }

        if (maxThreads < 1) {
            throw new IllegalArgumentException("Max threads must be positive");
        }

        if (warmupRuns < 0 || measuredRuns < 1) {
            throw new IllegalArgumentException("Need at least one measured run and a non-negative warm-up count");
        }
    }

    /**
     * Powers of two up to {@code maxThreads}, plus {@code maxThreads} itself.
     */
    public List<Integer> threadCounts() {
        List<Integer> counts = new ArrayList<>();

        for (int p = 1; p <= maxThreads; p *= 2) {
            counts.add(p);
        }

        if (counts.getLast() != maxThreads) {
            counts.add(maxThreads);
        }

        return counts;
    }
}
