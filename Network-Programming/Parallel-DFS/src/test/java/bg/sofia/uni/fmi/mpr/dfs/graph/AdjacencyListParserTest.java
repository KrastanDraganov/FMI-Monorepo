package bg.sofia.uni.fmi.mpr.dfs.graph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdjacencyListParserTest {

    @Test
    void parsesAdjacencyList() {
        Graph graph = AdjacencyListParser.parse(4, true, "0:1,2;1:3;2:;3:0", 100);

        assertEquals(4, graph.edgeCount());
        assertTrue(graph.hasEdge(0, 2));
        assertTrue(graph.hasEdge(3, 0));
        assertEquals(0, graph.degree(2));
    }

    @Test
    void emptyAdjacencyGivesIsolatedVertices() {
        Graph graph = AdjacencyListParser.parse(5, false, "", 100);

        assertEquals(5, graph.vertexCount());
        assertEquals(0, graph.edgeCount());
    }

    @Test
    void toleratesEmptyEntries() {
        assertEquals(1, AdjacencyListParser.parse(2, false, ";;0:1;;", 100).edgeCount());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "0:5",
        "0:1,",
        "0:1,,2",
        "0-1",
        "0",
        "0:1 2",
        "x:1",
        "0:1;DROP TABLE",
        "0:99999999999999",
        "0:1\u0000"
    })
    void rejectsMalformedInput(String adjacency) {
        assertThrows(IllegalArgumentException.class, () -> AdjacencyListParser.parse(3, false, adjacency, 100));
    }

    @Test
    void enforcesEdgeLimit() {
        assertThrows(IllegalArgumentException.class, () -> AdjacencyListParser.parse(3, false, "0:1,2;1:2", 2));
    }
}
