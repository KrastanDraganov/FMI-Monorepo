package bg.sofia.uni.fmi.mpr.dfs.benchmark;

import bg.sofia.uni.fmi.mpr.dfs.algorithm.ForkJoinPoolRegistry;
import bg.sofia.uni.fmi.mpr.dfs.graph.Graph;
import bg.sofia.uni.fmi.mpr.dfs.graph.GraphGenerator;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BenchmarkRunnerTest {

    @Test
    void threadCountsArePowersOfTwoPlusMaximum() {
        assertEquals(List.of(1, 2, 4, 6), new BenchmarkSettings(BenchmarkMode.TRAVERSE, 0, 6, 0, 1).threadCounts());
        assertEquals(List.of(1, 2, 4, 8), new BenchmarkSettings(BenchmarkMode.TRAVERSE, 0, 8, 0, 1).threadCounts());
        assertEquals(List.of(1), new BenchmarkSettings(BenchmarkMode.TRAVERSE, 0, 1, 0, 1).threadCounts());
    }

    @Test
    void reportHasOneRowPerConfiguration() {
        Graph graph = GraphGenerator.random(20_000, 80_000, 5, false);

        try (ForkJoinPoolRegistry pools = new ForkJoinPoolRegistry(4)) {
            BenchmarkReport report = new BenchmarkRunner(pools, Duration.ofMinutes(1))
                .run(graph, "test", new BenchmarkSettings(BenchmarkMode.COMPONENTS, 0, 4, 1, 2));

            assertEquals(4, report.rows().size());
            assertEquals("sequential", report.rows().getFirst().implementation());
            assertTrue(report.rows().stream().allMatch(row -> row.meanMillis() > 0));
            assertTrue(report.toMarkdown().contains("| parallel | 4 |"));
            assertEquals(5, report.toCsv().lines().count());
        }
    }

    @Test
    void amdahlFitRecoversKnownParallelFraction() {
        double alpha = 0.9;
        List<Integer> threads = List.of(1, 2, 4, 8);
        List<Double> speedups = threads.stream().map(p -> Statistics.amdahl(alpha, p)).toList();

        assertEquals(alpha, Statistics.fitParallelFraction(threads, speedups), 1e-9);
        assertEquals(1 - alpha, Statistics.karpFlatt(Statistics.amdahl(alpha, 4), 4), 1e-9);
    }

    @Test
    void componentsBenchmarkRequiresUndirectedGraph() {
        Graph directed = GraphGenerator.random(100, 200, 1, true);

        try (ForkJoinPoolRegistry pools = new ForkJoinPoolRegistry(2)) {
            assertThrows(IllegalArgumentException.class, () -> new BenchmarkRunner(pools, Duration.ofMinutes(1))
                .run(directed, "test", new BenchmarkSettings(BenchmarkMode.COMPONENTS, 0, 2, 0, 1)));
        }
    }
}
