package bg.sofia.uni.fmi.mpr.dfs.protocol;

public record Limits(int maxVertices, int maxEdges, int maxThreads, int maxRuns, int maxGraphs,
                     long maxTotalAdjacencyEntries) {

    public static final Limits DEFAULT = new Limits(10_000_000, 50_000_000, 64, 20, 16, 200_000_000L);

    public Limits {
        if (maxVertices < 1 || maxEdges < 0 || maxThreads < 1 || maxRuns < 1 || maxGraphs < 1
            || maxTotalAdjacencyEntries < 1) {
            throw new IllegalArgumentException("All limits must be positive");
        }
    }
}
