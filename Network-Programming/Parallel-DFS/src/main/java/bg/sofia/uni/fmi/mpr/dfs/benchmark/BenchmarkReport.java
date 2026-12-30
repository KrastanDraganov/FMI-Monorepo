package bg.sofia.uni.fmi.mpr.dfs.benchmark;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * @param checksum visited vertices (TRAVERSE) or component count (COMPONENTS); identical for every run
 */
public record BenchmarkReport(String graphDescription, BenchmarkSettings settings, long checksum,
                              List<Measurement> rows, double parallelFraction) {

    private static final String TEXT_ROW = "%-10s %7s %11s %9s %8s %8s %10s %10s %8s";

    public List<String> toTextLines() {
        List<String> lines = new ArrayList<>();

        lines.add("graph: " + graphDescription);
        lines.add(String.format(Locale.ROOT, "mode=%s warmup=%d runs=%d checksum=%d",
            settings.mode(), settings.warmupRuns(), settings.measuredRuns(), checksum));
        lines.add(String.format(Locale.ROOT, TEXT_ROW,
            "impl", "threads", "mean[ms]", "stddev", "speedup", "self", "efficiency", "karp-flatt", "amdahl"));

        for (Measurement row : rows) {
            lines.add(String.format(Locale.ROOT, TEXT_ROW,
                row.implementation(), row.threads(), number(row.meanMillis()), number(row.stdDevMillis()),
                number(row.speedup()), number(row.selfSpeedup()), number(row.efficiency()),
                number(row.karpFlatt()), number(row.amdahl())));
        }

        lines.add("fitted parallel fraction (Amdahl alpha): " + number(parallelFraction));

        return lines;
    }

    public String toMarkdown() {
        StringBuilder builder = new StringBuilder();

        builder.append("Graph: `").append(graphDescription).append("`, mode `").append(settings.mode())
            .append("`, ").append(settings.warmupRuns()).append(" warm-up + ")
            .append(settings.measuredRuns()).append(" measured runs, checksum ").append(checksum).append("\n\n");
        builder.append("| Implementation | Threads | Mean [ms] | Std dev [ms] | Speedup S_p | Self speedup ")
            .append("| Efficiency | Karp-Flatt e | Amdahl S_p |\n");
        builder.append("|---|---:|---:|---:|---:|---:|---:|---:|---:|\n");

        for (Measurement row : rows) {
            builder.append(String.format(Locale.ROOT, "| %s | %d | %s | %s | %s | %s | %s | %s | %s |%n",
                row.implementation(), row.threads(), number(row.meanMillis()), number(row.stdDevMillis()),
                number(row.speedup()), number(row.selfSpeedup()), number(row.efficiency()),
                number(row.karpFlatt()), number(row.amdahl())));
        }

        builder.append("\nFitted parallel fraction α = ").append(number(parallelFraction)).append('\n');

        return builder.toString();
    }

    public String toCsv() {
        StringBuilder builder = new StringBuilder(
            "implementation,threads,mean_ms,stddev_ms,speedup,self_speedup,efficiency,karp_flatt,amdahl\n");

        for (Measurement row : rows) {
            builder.append(String.format(Locale.ROOT, "%s,%d,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f%n",
                row.implementation(), row.threads(), row.meanMillis(), row.stdDevMillis(), row.speedup(),
                row.selfSpeedup(), row.efficiency(), row.karpFlatt(), row.amdahl()));
        }

        return builder.toString();
    }

    private static String number(double value) {
        return Double.isNaN(value) ? "-" : String.format(Locale.ROOT, "%.3f", value);
    }
}
