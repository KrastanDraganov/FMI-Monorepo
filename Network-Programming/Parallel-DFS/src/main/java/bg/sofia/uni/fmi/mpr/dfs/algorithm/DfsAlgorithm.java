package bg.sofia.uni.fmi.mpr.dfs.algorithm;

import bg.sofia.uni.fmi.mpr.dfs.graph.Graph;

public interface DfsAlgorithm {

    int UNVISITED = -1;

    /**
     * Explores everything reachable from {@code source}. If {@code target} is not
     * {@link DfsResult#NO_TARGET}, the search stops as soon as the target is discovered.
     */
    DfsResult traverse(Graph graph, int source, int target, CancellationToken token);

    /**
     * Connected components of an undirected graph.
     */
    ComponentsResult components(Graph graph, CancellationToken token);

    int threads();
}
