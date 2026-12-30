package bg.sofia.uni.fmi.mpr.dfs.graph;

import java.util.SplittableRandom;

public final class GraphGenerator {

    private GraphGenerator() {
    }

    /**
     * Erdős–Rényi style G(n, m) graph: {@code edgeCount} edges with uniformly random endpoints.
     */
    public static Graph random(int vertexCount, int edgeCount, long seed, boolean directed) {
        SplittableRandom random = new SplittableRandom(seed);
        GraphBuilder builder = new GraphBuilder(vertexCount, directed, edgeCount);

        for (int i = 0; i < edgeCount; i++) {
            builder.addEdge(random.nextInt(vertexCount), random.nextInt(vertexCount));
        }

        return builder.build();
    }

    public static Graph grid(int width, int height) {
        long vertexCount = (long) width * height;

        if (width < 1 || height < 1 || vertexCount > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid grid size " + width + "x" + height);
        }

        long edgeCount = (long) (width - 1) * height + (long) width * (height - 1);
        GraphBuilder builder = new GraphBuilder((int) vertexCount, false, (int) Math.min(edgeCount, Integer.MAX_VALUE));

        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                int vertex = row * width + column;

                if (column + 1 < width) {
                    builder.addEdge(vertex, vertex + 1);
                }

                if (row + 1 < height) {
                    builder.addEdge(vertex, vertex + width);
                }
            }
        }

        return builder.build();
    }

    /**
     * Random recursive tree: every vertex {@code v > 0} is attached to a uniformly random earlier vertex.
     */
    public static Graph randomTree(int vertexCount, long seed) {
        SplittableRandom random = new SplittableRandom(seed);
        GraphBuilder builder = new GraphBuilder(vertexCount, false, vertexCount - 1);

        for (int v = 1; v < vertexCount; v++) {
            builder.addEdge(random.nextInt(v), v);
        }

        return builder.build();
    }

    public static Graph path(int vertexCount) {
        GraphBuilder builder = new GraphBuilder(vertexCount, false, vertexCount - 1);

        for (int v = 1; v < vertexCount; v++) {
            builder.addEdge(v - 1, v);
        }

        return builder.build();
    }
}
