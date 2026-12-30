package bg.sofia.uni.fmi.mpr.dfs.protocol;

import bg.sofia.uni.fmi.mpr.dfs.algorithm.DfsResult;
import bg.sofia.uni.fmi.mpr.dfs.benchmark.BenchmarkMode;
import bg.sofia.uni.fmi.mpr.dfs.graph.GeneratorSpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestParserTest {

    private final RequestParser parser = new RequestParser(new Limits(1000, 5000, 16, 10, 4, 100_000));

    @Test
    void parsesSimpleCommandsCaseInsensitively() {
        assertInstanceOf(Request.Ping.class, parser.parse("ping"));
        assertInstanceOf(Request.ListGraphs.class, parser.parse("  LIST  "));
        assertEquals(new Request.Info("g1"), parser.parse("info g1"));
    }

    @Test
    void parsesLoad() {
        Request.Load load = (Request.Load) parser.parse("LOAD my_graph directed 3 0:1;1:2");

        assertEquals("my_graph", load.graph());
        assertTrue(load.directed());
        assertEquals(3, load.vertexCount());
        assertEquals("0:1;1:2", load.adjacency());
        assertEquals("", ((Request.Load) parser.parse("LOAD g UNDIRECTED 5")).adjacency());
    }

    @Test
    void parsesGenerators() {
        assertEquals(new Request.Generate("r", new GeneratorSpec.RandomGraph(100, 400, -7, true)),
            parser.parse("GENERATE r RANDOM 100 400 -7 DIRECTED"));
        assertEquals(new Request.Generate("r", new GeneratorSpec.RandomGraph(100, 400, 7, false)),
            parser.parse("GENERATE r random 100 400 7"));
        assertEquals(new Request.Generate("g", new GeneratorSpec.Grid(20, 30)), parser.parse("GENERATE g GRID 20 30"));
        assertEquals(new Request.Generate("t", new GeneratorSpec.RandomTree(50, 1)), parser.parse("GENERATE t TREE 50 1"));
        assertEquals(new Request.Generate("p", new GeneratorSpec.Path(10)), parser.parse("GENERATE p PATH 10"));
    }

    @Test
    void parsesTraversalRequests() {
        assertEquals(new Request.Dfs("g", 3, 4, DfsResult.NO_TARGET), parser.parse("DFS g 3 4"));
        assertEquals(new Request.Dfs("g", 3, Request.SEQUENTIAL, 9), parser.parse("DFS g 3 0 9"));
        assertEquals(new Request.Components("g", 8), parser.parse("COMPONENTS g 8"));
        assertEquals(new Request.Bench("g", BenchmarkMode.TRAVERSE, 8, 5, 0), parser.parse("BENCH g traverse 8 5"));
        assertEquals(new Request.Bench("g", BenchmarkMode.COMPONENTS, 2, 1, 7), parser.parse("BENCH g COMPONENTS 2 1 7"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "",
        "   ",
        "FOO",
        "INFO",
        "INFO a b",
        "INFO ../etc/passwd",
        "INFO a;b",
        "INFO name_that_is_way_too_long_for_the_limit_x",
        "LOAD g SIDEWAYS 3",
        "LOAD g DIRECTED 0",
        "LOAD g DIRECTED 1001",
        "LOAD g DIRECTED 3 0:1 1:2",
        "GENERATE g RANDOM 100 5001 1",
        "GENERATE g GRID 100 100",
        "GENERATE g CUBE 3",
        "GENERATE g PATH",
        "DFS g -1 2",
        "DFS g 0 17",
        "DFS g 0 two",
        "DFS g 0 99999999999999999999999",
        "COMPONENTS g",
        "BENCH g TRAVERSE 0 5",
        "BENCH g TRAVERSE 4 11",
        "BENCH g SORT 4 2",
        "PING extra",
        "a b c d e f g h i j"
    })
    void rejectsInvalidRequests(String line) {
        assertThrows(InvalidRequestException.class, () -> parser.parse(line));
    }

    @Test
    void errorMessagesDoNotEchoControlCharacters() {
        InvalidRequestException e = assertThrows(InvalidRequestException.class,
            () -> parser.parse("BAD\u0007\u001b[31mCMD"));

        assertFalse(e.getMessage().contains("\u001b"));
        assertFalse(e.getMessage().contains("\u0007"));
    }

    @Test
    void responseWireFormatCannotBeBrokenByNewlines() {
        String wire = Response.ok("line\ninjected", java.util.List.of("END", "a\r\nb")).toWire();

        assertEquals("OK line injected\n END\na  b\nEND\n", wire);
        assertEquals("ERROR BUSY try later\nEND\n", Response.error(ErrorCode.BUSY, "try later").toWire());
    }
}
