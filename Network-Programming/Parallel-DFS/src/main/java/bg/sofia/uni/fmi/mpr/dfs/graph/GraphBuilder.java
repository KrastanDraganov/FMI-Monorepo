package bg.sofia.uni.fmi.mpr.dfs.graph;

import java.util.Arrays;

public final class GraphBuilder {

    private static final int INITIAL_CAPACITY = 16;
    private static final long MAX_ADJACENCY_ENTRIES = Integer.MAX_VALUE - 8;

    private final int vertexCount;
    private final boolean directed;

    private int[] sources;
    private int[] destinations;
    private int edgeCount;

    public GraphBuilder(int vertexCount, boolean directed) {
        this(vertexCount, directed, INITIAL_CAPACITY);
    }

    public GraphBuilder(int vertexCount, boolean directed, int expectedEdges) {
        if (vertexCount < 1) {
            throw new IllegalArgumentException("Graph must have at least one vertex");
        }

        if (expectedEdges < 0) {
            throw new IllegalArgumentException("Expected edge count must not be negative");
        }

        int capacity = Math.max(INITIAL_CAPACITY, expectedEdges);

        this.vertexCount = vertexCount;
        this.directed = directed;
        this.sources = new int[capacity];
        this.destinations = new int[capacity];
    }

    public GraphBuilder addEdge(int from, int to) {
        checkVertex(from);
        checkVertex(to);

        long entries = (edgeCount + 1L) * (directed ? 1 : 2);

        if (entries > MAX_ADJACENCY_ENTRIES) {
            throw new IllegalStateException("Too many edges for a single graph");
        }

        ensureCapacity(edgeCount + 1);

        sources[edgeCount] = from;
        destinations[edgeCount] = to;
        edgeCount++;

        return this;
    }

    public int edgeCount() {
        return edgeCount;
    }

    public Graph build() {
        int entries = directed ? edgeCount : edgeCount * 2;
        int[] offsets = new int[vertexCount + 1];

        for (int i = 0; i < edgeCount; i++) {
            offsets[sources[i] + 1]++;

            if (!directed) {
                offsets[destinations[i] + 1]++;
            }
        }

        for (int v = 0; v < vertexCount; v++) {
            offsets[v + 1] += offsets[v];
        }

        int[] cursor = Arrays.copyOf(offsets, vertexCount);
        int[] targets = new int[entries];

        for (int i = 0; i < edgeCount; i++) {
            int from = sources[i];
            int to = destinations[i];

            targets[cursor[from]++] = to;

            if (!directed) {
                targets[cursor[to]++] = from;
            }
        }

        return new Graph(vertexCount, directed, offsets, targets);
    }

    private void checkVertex(int vertex) {
        if (vertex < 0 || vertex >= vertexCount) {
            throw new IllegalArgumentException(
                "Vertex " + vertex + " is out of range [0, " + vertexCount + ")");
        }
    }

    private void ensureCapacity(int required) {
        if (required <= sources.length) {
            return;
        }

        int newCapacity = (int) Math.min(Math.max(required, sources.length * 2L), MAX_ADJACENCY_ENTRIES);

        sources = Arrays.copyOf(sources, newCapacity);
        destinations = Arrays.copyOf(destinations, newCapacity);
    }
}
