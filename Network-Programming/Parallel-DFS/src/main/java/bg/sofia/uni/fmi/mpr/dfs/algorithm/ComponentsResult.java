package bg.sofia.uni.fmi.mpr.dfs.algorithm;

/**
 * @param labels {@code labels[v]} is the root vertex of the component that contains {@code v}
 */
public record ComponentsResult(int componentCount, int largestComponentSize, int[] labels,
                               long elapsedNanos, int threads) {

    public double elapsedMillis() {
        return elapsedNanos / 1_000_000.0;
    }
}
