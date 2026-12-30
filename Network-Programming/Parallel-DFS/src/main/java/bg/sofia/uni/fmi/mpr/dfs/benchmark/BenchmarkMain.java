package bg.sofia.uni.fmi.mpr.dfs.benchmark;

import bg.sofia.uni.fmi.mpr.dfs.algorithm.ForkJoinPoolRegistry;
import bg.sofia.uni.fmi.mpr.dfs.graph.GeneratorSpec;
import bg.sofia.uni.fmi.mpr.dfs.graph.Graph;
import bg.sofia.uni.fmi.mpr.dfs.util.CliArguments;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;

/**
 * Runs the speedup experiment locally, without the network layer, so that the numbers measure
 * only the algorithm. Prints a Markdown table and optionally writes a CSV file.
 */
public final class BenchmarkMain {

    private static final Set<String> OPTIONS = Set.of("graph", "vertices", "edges", "width", "height", "seed",
        "directed", "mode", "source", "max-threads", "warmup", "runs", "csv", "markdown");

    private BenchmarkMain() {
    }

    public static void main(String[] args) throws IOException {
        CliArguments cli;

        try {
            cli = CliArguments.parse(args, OPTIONS);
        } catch (IllegalArgumentException e) {
            System.err.println("Invalid arguments: " + e.getMessage());
            System.exit(2);
            return;
        }

        int cores = Runtime.getRuntime().availableProcessors();
        GeneratorSpec spec = spec(cli);
        BenchmarkSettings settings = new BenchmarkSettings(
            BenchmarkMode.valueOf(cli.string("mode", "traverse").toUpperCase(Locale.ROOT)),
            cli.integer("source", 0, 0, Integer.MAX_VALUE),
            cli.integer("max-threads", cores, 1, 256),
            cli.integer("warmup", 3, 0, 100),
            cli.integer("runs", 10, 1, 1000));

        System.out.printf(Locale.ROOT, "Java %s, %d available processors, max heap %d MiB%n",
            Runtime.version(), cores, Runtime.getRuntime().maxMemory() / (1024 * 1024));
        System.out.println("Generating " + spec.describe() + " ...");

        Graph graph = spec.generate();

        try (ForkJoinPoolRegistry pools = new ForkJoinPoolRegistry(settings.maxThreads())) {
            BenchmarkReport report = new BenchmarkRunner(pools, Duration.ofMinutes(10))
                .run(graph, spec.describe() + " (" + graph.describe() + ")", settings);

            String markdown = report.toMarkdown();
            System.out.println();
            System.out.println(markdown);

            write(cli.string("csv", null), report.toCsv());
            write(cli.string("markdown", null), markdown);
        }
    }

    private static GeneratorSpec spec(CliArguments cli) {
        String kind = cli.string("graph", "random").toUpperCase(Locale.ROOT);
        long seed = cli.longValue("seed", 42);
        int vertices = cli.integer("vertices", 2_000_000, 1, 100_000_000);

        return switch (kind) {
            case "RANDOM" -> new GeneratorSpec.RandomGraph(vertices,
                cli.integer("edges", 10_000_000, 0, 500_000_000), seed,
                Boolean.parseBoolean(cli.string("directed", "false")));
            case "GRID" -> new GeneratorSpec.Grid(cli.integer("width", 2000, 1, 100_000),
                cli.integer("height", 2000, 1, 100_000));
            case "TREE" -> new GeneratorSpec.RandomTree(vertices, seed);
            case "PATH" -> new GeneratorSpec.Path(vertices);
            default -> throw new IllegalArgumentException("Unknown graph kind " + kind);
        };
    }

    private static void write(String file, String content) throws IOException {
        if (file != null) {
            Path path = Path.of(file);

            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }

            Files.writeString(path, content, StandardCharsets.UTF_8);
            System.out.println("Wrote " + path);
        }
    }
}
