package bg.sofia.uni.fmi.mpr.dfs.protocol;

import bg.sofia.uni.fmi.mpr.dfs.benchmark.BenchmarkMode;
import bg.sofia.uni.fmi.mpr.dfs.graph.GeneratorSpec;

public sealed interface Request {

    /**
     * Thread count that selects the sequential implementation in DFS / COMPONENTS requests.
     */
    int SEQUENTIAL = 0;

    record Ping() implements Request {
    }

    record Help() implements Request {
    }

    record Quit() implements Request {
    }

    record ListGraphs() implements Request {
    }

    record Info(String graph) implements Request {
    }

    record Drop(String graph) implements Request {
    }

    record Load(String graph, boolean directed, int vertexCount, String adjacency) implements Request {
    }

    record Generate(String graph, GeneratorSpec spec) implements Request {
    }

    record Dfs(String graph, int source, int threads, int target) implements Request {
    }

    record Components(String graph, int threads) implements Request {
    }

    record Bench(String graph, BenchmarkMode mode, int maxThreads, int runs, int source) implements Request {
    }
}
