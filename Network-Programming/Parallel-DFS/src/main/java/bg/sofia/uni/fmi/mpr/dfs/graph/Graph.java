package bg.sofia.uni.fmi.mpr.dfs.graph;

/**
 * Immutable graph stored in CSR (compressed sparse row) form.
 * The neighbours of vertex {@code v} are {@code targets[offsets[v] .. offsets[v + 1])}.
 * Undirected edges are stored once in each direction.
 */
public final class Graph {

    private final int vertexCount;
    private final boolean directed;
    private final int[] offsets;
    private final int[] targets;

    Graph(int vertexCount, boolean directed, int[] offsets, int[] targets) {
        this.vertexCount = vertexCount;
        this.directed = directed;
        this.offsets = offsets;
        this.targets = targets;
    }

    public int vertexCount() {
        return vertexCount;
    }

    public boolean isDirected() {
        return directed;
    }

    public long edgeCount() {
        return directed ? targets.length : targets.length / 2L;
    }

    public long adjacencyEntries() {
        return targets.length;
    }

    public int neighborsStart(int vertex) {
        return offsets[vertex];
    }

    public int neighborsEnd(int vertex) {
        return offsets[vertex + 1];
    }

    public int neighborAt(int index) {
        return targets[index];
    }

    public int degree(int vertex) {
        return offsets[vertex + 1] - offsets[vertex];
    }

    public boolean isVertex(int vertex) {
        return vertex >= 0 && vertex < vertexCount;
    }

    public boolean hasEdge(int from, int to) {
        for (int i = offsets[from]; i < offsets[from + 1]; i++) {
            if (targets[i] == to) {
                return true;
            }
        }

        return false;
    }

    public int maxDegree() {
        int max = 0;

        for (int v = 0; v < vertexCount; v++) {
            max = Math.max(max, degree(v));
        }

        return max;
    }

    public String describe() {
        return "directed=" + directed + " vertices=" + vertexCount + " edges=" + edgeCount();
    }
}
