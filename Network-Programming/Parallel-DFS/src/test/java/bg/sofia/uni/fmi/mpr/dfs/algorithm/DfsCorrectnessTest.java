package bg.sofia.uni.fmi.mpr.dfs.algorithm;

import bg.sofia.uni.fmi.mpr.dfs.graph.Graph;
import bg.sofia.uni.fmi.mpr.dfs.graph.GraphBuilder;
import bg.sofia.uni.fmi.mpr.dfs.graph.GraphGenerator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import static bg.sofia.uni.fmi.mpr.dfs.algorithm.DfsAlgorithm.UNVISITED;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DfsCorrectnessTest {

    private static final int[] THREAD_COUNTS = {1, 2, 4, 8};

    private static ForkJoinPoolRegistry pools;

    @BeforeAll
    static void createPools() {
        pools = new ForkJoinPoolRegistry(8);
    }

    @AfterAll
    static void closePools() {
        pools.close();
    }

    static Stream<Arguments> graphs() {
        return Stream.of(
            Arguments.of("random undirected", GraphGenerator.random(50_000, 200_000, 1, false)),
            Arguments.of("random directed", GraphGenerator.random(50_000, 150_000, 2, true)),
            Arguments.of("sparse random (many components)", GraphGenerator.random(50_000, 20_000, 3, false)),
            Arguments.of("grid", GraphGenerator.grid(200, 150)),
            Arguments.of("tree", GraphGenerator.randomTree(40_000, 4)),
            Arguments.of("path", GraphGenerator.path(30_000)),
            Arguments.of("single vertex", new GraphBuilder(1, false).build()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("graphs")
    void parallelTraversalVisitsExactlyTheSequentialReachableSet(String name, Graph graph) {
        DfsResult expected = new SequentialDfs().traverse(graph, 0, DfsResult.NO_TARGET, CancellationToken.none());
        assertValidForest(graph, expected.parents(), 0);

        for (int threads : THREAD_COUNTS) {
            DfsResult actual = new ParallelDfs(pools.get(threads))
                .traverse(graph, 0, DfsResult.NO_TARGET, CancellationToken.none());

            assertEquals(expected.visitedCount(), actual.visitedCount(), "visited count, threads=" + threads);
            assertEquals(threads, actual.threads());

            for (int v = 0; v < graph.vertexCount(); v++) {
                assertEquals(expected.parents()[v] != UNVISITED, actual.parents()[v] != UNVISITED,
                    "reachability of " + v + ", threads=" + threads);
            }

            assertValidForest(graph, actual.parents(), 0);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("graphs")
    void parallelComponentsMatchSequentialPartition(String name, Graph graph) {
        if (graph.isDirected()) {
            return;
        }

        ComponentsResult expected = new SequentialDfs().components(graph, CancellationToken.none());

        for (int threads : THREAD_COUNTS) {
            ComponentsResult actual = new ParallelDfs(pools.get(threads)).components(graph, CancellationToken.none());

            assertEquals(expected.componentCount(), actual.componentCount(), "threads=" + threads);
            assertEquals(expected.largestComponentSize(), actual.largestComponentSize(), "threads=" + threads);
            assertSamePartition(expected.labels(), actual.labels());
        }
    }

    @Test
    void pathToTargetIsAValidPath() {
        Graph graph = GraphGenerator.grid(300, 300);
        int target = graph.vertexCount() - 1;

        for (int threads : THREAD_COUNTS) {
            DfsResult result = new ParallelDfs(pools.get(threads)).traverse(graph, 0, target, CancellationToken.none());

            assertTrue(result.targetFound());
            assertEquals(0, result.path()[0]);
            assertEquals(target, result.path()[result.path().length - 1]);

            for (int i = 1; i < result.path().length; i++) {
                assertTrue(graph.hasEdge(result.path()[i - 1], result.path()[i]));
            }
        }
    }

    @Test
    void unreachableTargetIsReported() {
        Graph graph = new GraphBuilder(4, true).addEdge(0, 1).addEdge(2, 3).build();

        DfsResult sequential = new SequentialDfs().traverse(graph, 0, 3, CancellationToken.none());
        DfsResult parallel = new ParallelDfs(pools.get(4)).traverse(graph, 0, 3, CancellationToken.none());

        assertEquals(false, sequential.targetFound());
        assertEquals(false, parallel.targetFound());
        assertEquals(2, parallel.visitedCount());
    }

    @Test
    void sourceEqualToTargetGivesSingleVertexPath() {
        Graph graph = GraphGenerator.path(10);

        assertArrayEquals(new int[] {5}, new ParallelDfs(pools.get(2)).traverse(graph, 5, 5, CancellationToken.none()).path());
        assertArrayEquals(new int[] {5}, new SequentialDfs().traverse(graph, 5, 5, CancellationToken.none()).path());
    }

    @Test
    void expiredTokenCancelsTraversal() {
        Graph graph = GraphGenerator.grid(500, 500);
        CancellationToken expired = CancellationToken.withTimeout(Duration.ZERO);

        assertThrows(TraversalCancelledException.class,
            () -> new ParallelDfs(pools.get(4)).traverse(graph, 0, DfsResult.NO_TARGET, expired));
        assertThrows(TraversalCancelledException.class,
            () -> new SequentialDfs().traverse(graph, 0, DfsResult.NO_TARGET, expired));
        assertThrows(TraversalCancelledException.class,
            () -> new ParallelDfs(pools.get(4)).components(graph, expired));
    }

    @Test
    void invalidArgumentsAreRejected() {
        Graph directed = new GraphBuilder(3, true).addEdge(0, 1).build();
        ParallelDfs parallel = new ParallelDfs(pools.get(2));

        assertThrows(IllegalArgumentException.class,
            () -> parallel.traverse(directed, 3, DfsResult.NO_TARGET, CancellationToken.none()));
        assertThrows(IllegalArgumentException.class,
            () -> parallel.traverse(directed, 0, 7, CancellationToken.none()));
        assertThrows(IllegalArgumentException.class, () -> parallel.components(directed, CancellationToken.none()));
        assertThrows(IllegalArgumentException.class, () -> pools.get(9));
    }

    private static void assertValidForest(Graph graph, int[] parents, int source) {
        assertEquals(source, parents[source]);

        for (int v = 0; v < parents.length; v++) {
            if (v == source || parents[v] == UNVISITED) {
                continue;
            }

            int parent = parents[v];
            assertTrue(parents[parent] != UNVISITED, "parent of " + v + " must be visited");
            assertTrue(graph.hasEdge(parent, v), "tree edge " + parent + "->" + v + " must exist");
        }
    }

    private static void assertSamePartition(int[] expected, int[] actual) {
        Map<Integer, Integer> mapping = new HashMap<>();

        for (int v = 0; v < expected.length; v++) {
            Integer previous = mapping.putIfAbsent(expected[v], actual[v]);

            if (previous != null) {
                assertEquals(previous.intValue(), actual[v], "vertex " + v + " is in a different component");
            }
        }

        assertEquals(mapping.size(), mapping.values().stream().distinct().count(), "components were merged");
    }
}
