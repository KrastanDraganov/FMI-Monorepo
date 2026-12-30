package bg.sofia.uni.fmi.mpr.dfs.algorithm;

import bg.sofia.uni.fmi.mpr.dfs.graph.Graph;

import java.util.Arrays;

import static bg.sofia.uni.fmi.mpr.dfs.algorithm.TraversalSupport.CANCEL_CHECK_MASK;

/**
 * Iterative DFS with an explicit stack. Vertices are claimed when discovered, so every
 * vertex enters the stack at most once and the stack never exceeds {@code n} entries.
 * This is the serial baseline (T1) for the speedup measurements.
 */
public final class SequentialDfs implements DfsAlgorithm {

    private static final int NO_LABEL = -1;
    private static final int INITIAL_STACK = 16;

    @Override
    public DfsResult traverse(Graph graph, int source, int target, CancellationToken token) {
        TraversalSupport.validateTraversal(graph, source, target);

        int[] parents = TraversalSupport.newUnvisited(graph.vertexCount());
        long start = System.nanoTime();

        parents[source] = source;
        int visited = 1;

        if (source != target) {
            visited += explore(graph, parents, source, NO_LABEL, target, token);
        }

        long elapsed = System.nanoTime() - start;
        int[] path = TraversalSupport.buildPath(parents, source, target);

        return new DfsResult(source, target, visited, parents, path, elapsed, threads());
    }

    @Override
    public ComponentsResult components(Graph graph, CancellationToken token) {
        TraversalSupport.validateComponents(graph);

        int[] labels = TraversalSupport.newUnvisited(graph.vertexCount());
        long start = System.nanoTime();

        for (int v = 0; v < labels.length; v++) {
            if ((v & CANCEL_CHECK_MASK) == 0 && token.isCancelled()) {
                throw new TraversalCancelledException();
            }

            if (labels[v] != UNVISITED) {
                continue;
            }

            labels[v] = v;

            if (graph.degree(v) > 0) {
                explore(graph, labels, v, v, DfsResult.NO_TARGET, token);
            }
        }

        long elapsed = System.nanoTime() - start;

        return TraversalSupport.summarizeComponents(labels, elapsed, threads());
    }

    @Override
    public int threads() {
        return 1;
    }

    private static int explore(Graph graph, int[] slots, int root, int label, int target, CancellationToken token) {
        int[] stack = new int[INITIAL_STACK];
        int size = 0;
        int claimed = 0;
        int steps = 0;

        stack[size++] = root;

        while (size > 0) {
            if ((++steps & CANCEL_CHECK_MASK) == 0 && token.isCancelled()) {
                throw new TraversalCancelledException();
            }

            int vertex = stack[--size];
            int value = label == NO_LABEL ? vertex : label;
            int end = graph.neighborsEnd(vertex);

            for (int i = graph.neighborsStart(vertex); i < end; i++) {
                int neighbor = graph.neighborAt(i);

                if (slots[neighbor] != UNVISITED) {
                    continue;
                }

                slots[neighbor] = value;
                claimed++;

                if (neighbor == target) {
                    return claimed;
                }

                if (size == stack.length) {
                    stack = Arrays.copyOf(stack, size * 2);
                }

                stack[size++] = neighbor;
            }
        }

        return claimed;
    }
}
