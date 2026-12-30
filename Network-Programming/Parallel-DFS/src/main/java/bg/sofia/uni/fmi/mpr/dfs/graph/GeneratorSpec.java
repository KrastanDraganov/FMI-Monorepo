package bg.sofia.uni.fmi.mpr.dfs.graph;

public sealed interface GeneratorSpec {

    Graph generate();

    int vertexCount();

    long adjacencyEntries();

    String describe();

    record RandomGraph(int vertexCount, int edgeCount, long seed, boolean directed) implements GeneratorSpec {

        @Override
        public Graph generate() {
            return GraphGenerator.random(vertexCount, edgeCount, seed, directed);
        }

        @Override
        public long adjacencyEntries() {
            return directed ? edgeCount : 2L * edgeCount;
        }

        @Override
        public String describe() {
            return "RANDOM n=" + vertexCount + " m=" + edgeCount + " seed=" + seed + " directed=" + directed;
        }
    }

    record Grid(int width, int height) implements GeneratorSpec {

        @Override
        public Graph generate() {
            return GraphGenerator.grid(width, height);
        }

        @Override
        public int vertexCount() {
            return width * height;
        }

        @Override
        public long adjacencyEntries() {
            return 2L * ((long) (width - 1) * height + (long) width * (height - 1));
        }

        @Override
        public String describe() {
            return "GRID " + width + "x" + height;
        }
    }

    record RandomTree(int vertexCount, long seed) implements GeneratorSpec {

        @Override
        public Graph generate() {
            return GraphGenerator.randomTree(vertexCount, seed);
        }

        @Override
        public long adjacencyEntries() {
            return 2L * (vertexCount - 1);
        }

        @Override
        public String describe() {
            return "TREE n=" + vertexCount + " seed=" + seed;
        }
    }

    record Path(int vertexCount) implements GeneratorSpec {

        @Override
        public Graph generate() {
            return GraphGenerator.path(vertexCount);
        }

        @Override
        public long adjacencyEntries() {
            return 2L * (vertexCount - 1);
        }

        @Override
        public String describe() {
            return "PATH n=" + vertexCount;
        }
    }
}
