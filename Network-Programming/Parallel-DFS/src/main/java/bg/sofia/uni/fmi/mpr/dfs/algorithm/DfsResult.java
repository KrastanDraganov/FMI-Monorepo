package bg.sofia.uni.fmi.mpr.dfs.algorithm;

/**
 * @param parents DFS forest: {@code parents[source] == source}, unvisited vertices hold {@link DfsAlgorithm#UNVISITED}
 * @param path    vertices from source to target, empty if there is no target or it is unreachable
 */
public record DfsResult(int source, int target, int visitedCount, int[] parents, int[] path,
                        long elapsedNanos, int threads) {

    public static final int NO_TARGET = -1;

    public boolean hasTarget() {
        return target != NO_TARGET;
    }

    public boolean targetFound() {
        return path.length > 0;
    }

    public double elapsedMillis() {
        return elapsedNanos / 1_000_000.0;
    }
}
