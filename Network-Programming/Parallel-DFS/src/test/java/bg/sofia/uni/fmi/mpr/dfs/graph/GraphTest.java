package bg.sofia.uni.fmi.mpr.dfs.graph;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GraphTest {

    @Test
    void undirectedEdgesAreStoredInBothDirections() {
        Graph graph = new GraphBuilder(3, false).addEdge(0, 1).addEdge(1, 2).build();

        assertEquals(2, graph.edgeCount());
        assertEquals(4, graph.adjacencyEntries());
        assertTrue(graph.hasEdge(1, 0));
        assertTrue(graph.hasEdge(2, 1));
        assertEquals(2, graph.degree(1));
    }

    @Test
    void directedEdgesAreStoredOnce() {
        Graph graph = new GraphBuilder(3, true).addEdge(0, 1).addEdge(1, 2).build();

        assertEquals(2, graph.edgeCount());
        assertTrue(graph.hasEdge(0, 1));
        assertFalse(graph.hasEdge(1, 0));
        assertEquals(0, graph.degree(2));
    }

    @Test
    void builderRejectsVerticesOutOfRange() {
        GraphBuilder builder = new GraphBuilder(2, false);

        assertThrows(IllegalArgumentException.class, () -> builder.addEdge(0, 2));
        assertThrows(IllegalArgumentException.class, () -> builder.addEdge(-1, 0));
    }

    @Test
    void builderGrowsBeyondInitialCapacity() {
        GraphBuilder builder = new GraphBuilder(1000, true, 1);

        for (int v = 1; v < 1000; v++) {
            builder.addEdge(0, v);
        }

        assertEquals(999, builder.build().degree(0));
    }

    @Test
    void gridHasExpectedShape() {
        Graph grid = GraphGenerator.grid(4, 3);

        assertEquals(12, grid.vertexCount());
        assertEquals(3 * 3 + 4 * 2, grid.edgeCount());
        assertEquals(new GeneratorSpec.Grid(4, 3).adjacencyEntries(), grid.adjacencyEntries());
        assertEquals(2, grid.degree(0));
        assertEquals(4, grid.degree(5));
    }

    @Test
    void generatorsAreDeterministicForTheSameSeed() {
        Graph first = GraphGenerator.random(100, 500, 7, false);
        Graph second = GraphGenerator.random(100, 500, 7, false);

        for (int v = 0; v < 100; v++) {
            assertEquals(first.degree(v), second.degree(v));
        }
    }

    @Test
    void treeHasNMinusOneEdges() {
        assertEquals(999, GraphGenerator.randomTree(1000, 1).edgeCount());
        assertEquals(999, GraphGenerator.path(1000).edgeCount());
    }
}
