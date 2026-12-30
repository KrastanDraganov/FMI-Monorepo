package bg.sofia.uni.fmi.mpr.dfs.algorithm;

import bg.sofia.uni.fmi.mpr.dfs.graph.Graph;

import java.util.Arrays;

import static bg.sofia.uni.fmi.mpr.dfs.algorithm.DfsAlgorithm.UNVISITED;

final class TraversalSupport {

    static final int CANCEL_CHECK_MASK = 0x3FF;

    private TraversalSupport() {
    }

    static void validateTraversal(Graph graph, int source, int target) {
        if (!graph.isVertex(source)) {
            throw new IllegalArgumentException(
                "Source " + source + " is out of range [0, " + graph.vertexCount() + ")");
        }

        if (target != DfsResult.NO_TARGET && !graph.isVertex(target)) {
            throw new IllegalArgumentException(
                "Target " + target + " is out of range [0, " + graph.vertexCount() + ")");
        }
    }

    static void validateComponents(Graph graph) {
        if (graph.isDirected()) {
            throw new IllegalArgumentException("Connected components require an undirected graph");
        }
    }

    static int[] newUnvisited(int size) {
        int[] slots = new int[size];
        Arrays.fill(slots, UNVISITED);

        return slots;
    }

    static int[] buildPath(int[] parents, int source, int target) {
        if (target == DfsResult.NO_TARGET || parents[target] == UNVISITED) {
            return new int[0];
        }

        int length = 1;

        for (int v = target; v != source; v = parents[v]) {
            length++;

            if (length > parents.length) {
                throw new IllegalStateException("Parent links contain a cycle");
            }
        }

        int[] path = new int[length];
        int v = target;

        for (int i = length - 1; i >= 0; i--) {
            path[i] = v;
            v = parents[v];
        }

        return path;
    }

    static ComponentsResult summarizeComponents(int[] labels, long elapsedNanos, int threads) {
        int[] sizes = new int[labels.length];
        int count = 0;
        int largest = 0;

        for (int v = 0; v < labels.length; v++) {
            if (labels[v] == v) {
                count++;
            }

            largest = Math.max(largest, ++sizes[labels[v]]);
        }

        return new ComponentsResult(count, largest, labels, elapsedNanos, threads);
    }
}
