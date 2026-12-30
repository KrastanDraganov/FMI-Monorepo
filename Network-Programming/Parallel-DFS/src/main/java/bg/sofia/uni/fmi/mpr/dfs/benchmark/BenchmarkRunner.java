package bg.sofia.uni.fmi.mpr.dfs.benchmark;

import bg.sofia.uni.fmi.mpr.dfs.algorithm.CancellationToken;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.DfsAlgorithm;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.DfsResult;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.ForkJoinPoolRegistry;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.ParallelDfs;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.SequentialDfs;
import bg.sofia.uni.fmi.mpr.dfs.graph.Graph;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class BenchmarkRunner {

    private final ForkJoinPoolRegistry pools;
    private final Supplier<CancellationToken> tokenFactory;

    public BenchmarkRunner(ForkJoinPoolRegistry pools, Duration timeoutPerRun) {
        this(pools, () -> CancellationToken.withTimeout(timeoutPerRun));
    }

    public BenchmarkRunner(ForkJoinPoolRegistry pools, Supplier<CancellationToken> tokenFactory) {
        this.pools = pools;
        this.tokenFactory = tokenFactory;
    }

    public BenchmarkReport run(Graph graph, String graphDescription, BenchmarkSettings settings) {
        validate(graph, settings);

        Sample sequential = measure(new SequentialDfs(), graph, settings);
        double sequentialMean = Statistics.mean(sequential.millis());

        List<Integer> threadCounts = settings.threadCounts();
        List<Sample> samples = new ArrayList<>();
        List<Double> speedups = new ArrayList<>();

        for (int threads : threadCounts) {
            Sample sample = measure(new ParallelDfs(pools.get(threads)), graph, settings);

            if (sample.checksum() != sequential.checksum()) {
                throw new IllegalStateException("Parallel result with " + threads
                    + " threads differs from the sequential one: " + sample.checksum() + " vs " + sequential.checksum());
            }

            samples.add(sample);
            speedups.add(sequentialMean / Statistics.mean(sample.millis()));
        }

        double alpha = Statistics.fitParallelFraction(threadCounts, speedups);
        double singleThreadMean = Statistics.mean(samples.getFirst().millis());

        List<Measurement> rows = new ArrayList<>();
        rows.add(new Measurement("sequential", 1, sequentialMean, Statistics.sampleStdDev(sequential.millis()),
            1.0, Double.NaN, 1.0, Double.NaN, Double.NaN));

        for (int i = 0; i < threadCounts.size(); i++) {
            int threads = threadCounts.get(i);
            double mean = Statistics.mean(samples.get(i).millis());
            double speedup = speedups.get(i);

            rows.add(new Measurement("parallel", threads, mean, Statistics.sampleStdDev(samples.get(i).millis()),
                speedup, singleThreadMean / mean, speedup / threads, Statistics.karpFlatt(speedup, threads),
                Double.isNaN(alpha) ? Double.NaN : Statistics.amdahl(alpha, threads)));
        }

        return new BenchmarkReport(graphDescription, settings, sequential.checksum(), rows, alpha);
    }

    private static void validate(Graph graph, BenchmarkSettings settings) {
        if (settings.mode() == BenchmarkMode.TRAVERSE && !graph.isVertex(settings.source())) {
            throw new IllegalArgumentException(
                "Source " + settings.source() + " is out of range [0, " + graph.vertexCount() + ")");
        }

        if (settings.mode() == BenchmarkMode.COMPONENTS && graph.isDirected()) {
            throw new IllegalArgumentException("Connected components require an undirected graph");
        }
    }

    private Sample measure(DfsAlgorithm algorithm, Graph graph, BenchmarkSettings settings) {
        for (int i = 0; i < settings.warmupRuns(); i++) {
            runOnce(algorithm, graph, settings);
        }

        double[] millis = new double[settings.measuredRuns()];
        long checksum = -1;

        for (int i = 0; i < millis.length; i++) {
            Run run = runOnce(algorithm, graph, settings);

            if (checksum != -1 && checksum != run.checksum()) {
                throw new IllegalStateException("Non-deterministic result for " + algorithm.threads() + " threads");
            }

            checksum = run.checksum();
            millis[i] = run.elapsedNanos() / 1_000_000.0;
        }

        return new Sample(millis, checksum);
    }

    private Run runOnce(DfsAlgorithm algorithm, Graph graph, BenchmarkSettings settings) {
        CancellationToken token = tokenFactory.get();

        return switch (settings.mode()) {
            case TRAVERSE -> {
                DfsResult result = algorithm.traverse(graph, settings.source(), DfsResult.NO_TARGET, token);
                yield new Run(result.elapsedNanos(), result.visitedCount());
            }
            case COMPONENTS -> {
                var result = algorithm.components(graph, token);
                yield new Run(result.elapsedNanos(), result.componentCount());
            }
        };
    }

    private record Run(long elapsedNanos, long checksum) {
    }

    private record Sample(double[] millis, long checksum) {
    }
}
