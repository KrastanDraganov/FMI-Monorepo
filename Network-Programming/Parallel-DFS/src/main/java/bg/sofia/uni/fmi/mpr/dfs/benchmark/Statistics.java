package bg.sofia.uni.fmi.mpr.dfs.benchmark;

import java.util.List;

final class Statistics {

    private Statistics() {
    }

    static double mean(double[] values) {
        double sum = 0;

        for (double value : values) {
            sum += value;
        }

        return sum / values.length;
    }

    static double sampleStdDev(double[] values) {
        if (values.length < 2) {
            return 0;
        }

        double mean = mean(values);
        double squares = 0;

        for (double value : values) {
            squares += (value - mean) * (value - mean);
        }

        return Math.sqrt(squares / (values.length - 1));
    }

    /**
     * Least-squares fit of Amdahl's law {@code 1/S = (1 - a) + a/p}, rewritten as
     * {@code 1/S - 1 = a * (1/p - 1)}, over all measurements with {@code p > 1}.
     *
     * @return the parallel fraction {@code a} clamped to [0, 1], or NaN without multi-threaded data
     */
    static double fitParallelFraction(List<Integer> threads, List<Double> speedups) {
        double numerator = 0;
        double denominator = 0;

        for (int i = 0; i < threads.size(); i++) {
            int p = threads.get(i);

            if (p < 2) {
                continue;
            }

            double x = 1.0 / p - 1;
            double y = 1.0 / speedups.get(i) - 1;

            numerator += x * y;
            denominator += x * x;
        }

        if (denominator == 0) {
            return Double.NaN;
        }

        return Math.clamp(numerator / denominator, 0.0, 1.0);
    }

    static double amdahl(double parallelFraction, int threads) {
        return 1.0 / ((1 - parallelFraction) + parallelFraction / threads);
    }

    static double karpFlatt(double speedup, int threads) {
        if (threads < 2) {
            return Double.NaN;
        }

        return (1.0 / speedup - 1.0 / threads) / (1 - 1.0 / threads);
    }
}
