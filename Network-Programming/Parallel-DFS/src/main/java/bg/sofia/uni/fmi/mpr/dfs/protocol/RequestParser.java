package bg.sofia.uni.fmi.mpr.dfs.protocol;

import bg.sofia.uni.fmi.mpr.dfs.algorithm.DfsResult;
import bg.sofia.uni.fmi.mpr.dfs.benchmark.BenchmarkMode;
import bg.sofia.uni.fmi.mpr.dfs.graph.GeneratorSpec;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Turns one request line into a validated {@link Request}. Everything that comes from the
 * network is checked here against a whitelist: graph names, keywords and numeric ranges.
 */
public final class RequestParser {

    private static final Pattern GRAPH_NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final int MAX_TOKENS = 8;
    private static final int MAX_NUMBER_LENGTH = 20;
    private static final int MAX_ECHO_LENGTH = 32;

    private final Limits limits;

    public RequestParser(Limits limits) {
        this.limits = limits;
    }

    public Request parse(String line) {
        if (line == null || line.isBlank()) {
            throw new InvalidRequestException("Empty request");
        }

        String[] tokens = WHITESPACE.split(line.strip(), MAX_TOKENS + 1);

        if (tokens.length > MAX_TOKENS) {
            throw new InvalidRequestException("Too many arguments");
        }

        String keyword = tokens[0].toUpperCase(Locale.ROOT);

        return switch (keyword) {
            case "PING" -> withArgs(tokens, 0, new Request.Ping());
            case "HELP" -> withArgs(tokens, 0, new Request.Help());
            case "QUIT" -> withArgs(tokens, 0, new Request.Quit());
            case "LIST" -> withArgs(tokens, 0, new Request.ListGraphs());
            case "INFO" -> new Request.Info(singleGraphName(tokens, "INFO <name>"));
            case "DROP" -> new Request.Drop(singleGraphName(tokens, "DROP <name>"));
            case "LOAD" -> parseLoad(tokens);
            case "GENERATE" -> parseGenerate(tokens);
            case "DFS" -> parseDfs(tokens);
            case "COMPONENTS" -> parseComponents(tokens);
            case "BENCH" -> parseBench(tokens);
            default -> throw new InvalidRequestException("Unknown command '" + echo(tokens[0]) + "', try HELP");
        };
    }

    private Request parseLoad(String[] tokens) {
        requireArgs(tokens, 3, 4, "LOAD <name> <DIRECTED|UNDIRECTED> <vertices> [adjacency]");

        String name = graphName(tokens[1]);
        boolean directed = direction(tokens[2]);
        int vertices = integer(tokens[3], "vertex count", 1, limits.maxVertices());
        String adjacency = tokens.length == 5 ? tokens[4] : "";

        return new Request.Load(name, directed, vertices, adjacency);
    }

    private Request parseGenerate(String[] tokens) {
        if (tokens.length < 3) {
            throw usage("GENERATE <name> <RANDOM|GRID|TREE|PATH> <parameters...>");
        }

        String name = graphName(tokens[1]);
        String kind = tokens[2].toUpperCase(Locale.ROOT);

        GeneratorSpec spec = switch (kind) {
            case "RANDOM" -> {
                requireArgs(tokens, 5, 6, "GENERATE <name> RANDOM <vertices> <edges> <seed> [DIRECTED|UNDIRECTED]");
                int vertices = integer(tokens[3], "vertex count", 1, limits.maxVertices());
                int edges = integer(tokens[4], "edge count", 0, limits.maxEdges());
                long seed = seed(tokens[5]);
                boolean directed = tokens.length == 7 && direction(tokens[6]);
                yield new GeneratorSpec.RandomGraph(vertices, edges, seed, directed);
            }
            case "GRID" -> {
                requireArgs(tokens, 4, 4, "GENERATE <name> GRID <width> <height>");
                int width = integer(tokens[3], "width", 1, limits.maxVertices());
                int height = integer(tokens[4], "height", 1, limits.maxVertices());

                if ((long) width * height > limits.maxVertices()) {
                    throw new InvalidRequestException("Grid has more than " + limits.maxVertices() + " vertices");
                }

                yield new GeneratorSpec.Grid(width, height);
            }
            case "TREE" -> {
                requireArgs(tokens, 4, 4, "GENERATE <name> TREE <vertices> <seed>");
                yield new GeneratorSpec.RandomTree(
                    integer(tokens[3], "vertex count", 1, limits.maxVertices()), seed(tokens[4]));
            }
            case "PATH" -> {
                requireArgs(tokens, 3, 3, "GENERATE <name> PATH <vertices>");
                yield new GeneratorSpec.Path(integer(tokens[3], "vertex count", 1, limits.maxVertices()));
            }
            default -> throw new InvalidRequestException("Unknown graph kind '" + echo(tokens[2])
                + "', expected RANDOM, GRID, TREE or PATH");
        };

        return new Request.Generate(name, spec);
    }

    private Request parseDfs(String[] tokens) {
        requireArgs(tokens, 3, 4, "DFS <name> <source> <threads|0 for sequential> [target]");

        String name = graphName(tokens[1]);
        int source = integer(tokens[2], "source", 0, limits.maxVertices() - 1);
        int threads = integer(tokens[3], "thread count", Request.SEQUENTIAL, limits.maxThreads());
        int target = tokens.length == 5
            ? integer(tokens[4], "target", 0, limits.maxVertices() - 1)
            : DfsResult.NO_TARGET;

        return new Request.Dfs(name, source, threads, target);
    }

    private Request parseComponents(String[] tokens) {
        requireArgs(tokens, 2, 2, "COMPONENTS <name> <threads|0 for sequential>");

        return new Request.Components(graphName(tokens[1]),
            integer(tokens[2], "thread count", Request.SEQUENTIAL, limits.maxThreads()));
    }

    private Request parseBench(String[] tokens) {
        requireArgs(tokens, 4, 5, "BENCH <name> <TRAVERSE|COMPONENTS> <maxThreads> <runs> [source]");

        String name = graphName(tokens[1]);
        BenchmarkMode mode = benchmarkMode(tokens[2]);
        int maxThreads = integer(tokens[3], "max thread count", 1, limits.maxThreads());
        int runs = integer(tokens[4], "run count", 1, limits.maxRuns());
        int source = tokens.length == 6 ? integer(tokens[5], "source", 0, limits.maxVertices() - 1) : 0;

        return new Request.Bench(name, mode, maxThreads, runs, source);
    }

    private static String singleGraphName(String[] tokens, String usage) {
        requireArgs(tokens, 1, 1, usage);

        return graphName(tokens[1]);
    }

    private static Request withArgs(String[] tokens, int expected, Request request) {
        if (tokens.length - 1 != expected) {
            throw new InvalidRequestException(
                tokens[0].toUpperCase(Locale.ROOT) + " expects " + expected + " argument(s)");
        }

        return request;
    }

    private static void requireArgs(String[] tokens, int min, int max, String usage) {
        int args = tokens.length - 1;

        if (args < min || args > max) {
            throw usage(usage);
        }
    }

    private static InvalidRequestException usage(String usage) {
        return new InvalidRequestException("Usage: " + usage);
    }

    private static String graphName(String token) {
        if (!GRAPH_NAME.matcher(token).matches()) {
            throw new InvalidRequestException("Graph name must be 1-32 characters from [A-Za-z0-9_-]");
        }

        return token;
    }

    private static boolean direction(String token) {
        return switch (token.toUpperCase(Locale.ROOT)) {
            case "DIRECTED" -> true;
            case "UNDIRECTED" -> false;
            default -> throw new InvalidRequestException("Expected DIRECTED or UNDIRECTED, got '" + echo(token) + "'");
        };
    }

    private static BenchmarkMode benchmarkMode(String token) {
        try {
            return BenchmarkMode.valueOf(token.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("Expected TRAVERSE or COMPONENTS, got '" + echo(token) + "'");
        }
    }

    private static int integer(String token, String what, int min, int max) {
        long value = number(token, what);

        if (value < min || value > max) {
            throw new InvalidRequestException(
                "The " + what + " must be between " + min + " and " + max + ", got " + value);
        }

        return (int) value;
    }

    private static long seed(String token) {
        return number(token, "seed");
    }

    private static long number(String token, String what) {
        if (token.length() > MAX_NUMBER_LENGTH) {
            throw new InvalidRequestException("The " + what + " is too long");
        }

        try {
            return Long.parseLong(token);
        } catch (NumberFormatException e) {
            throw new InvalidRequestException("The " + what + " must be an integer, got '" + echo(token) + "'");
        }
    }

    /**
     * Shortened, printable-ASCII-only copy of client input, safe to put into responses and logs.
     */
    static String echo(String token) {
        StringBuilder builder = new StringBuilder();

        for (int i = 0; i < token.length() && builder.length() < MAX_ECHO_LENGTH; i++) {
            char c = token.charAt(i);
            builder.append(c >= 0x20 && c < 0x7F ? c : '?');
        }

        if (token.length() > MAX_ECHO_LENGTH) {
            builder.append("...");
        }

        return builder.toString();
    }
}
