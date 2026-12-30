package bg.sofia.uni.fmi.mpr.dfs.benchmark;

/**
 * @param speedup     T_seq / T_p, relative to the sequential implementation
 * @param selfSpeedup T_par(1) / T_p, relative to the parallel implementation on one thread
 * @param karpFlatt   experimentally determined serial fraction (1/S - 1/p) / (1 - 1/p)
 * @param amdahl      speedup predicted by Amdahl's law with the fitted parallel fraction
 */
public record Measurement(String implementation, int threads, double meanMillis, double stdDevMillis,
                          double speedup, double selfSpeedup, double efficiency, double karpFlatt,
                          double amdahl) {
}
