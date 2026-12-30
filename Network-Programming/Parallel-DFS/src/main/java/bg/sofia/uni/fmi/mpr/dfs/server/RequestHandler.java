package bg.sofia.uni.fmi.mpr.dfs.server;

import bg.sofia.uni.fmi.mpr.dfs.algorithm.CancellationToken;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.ComponentsResult;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.DfsAlgorithm;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.DfsResult;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.ForkJoinPoolRegistry;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.ParallelDfs;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.SequentialDfs;
import bg.sofia.uni.fmi.mpr.dfs.algorithm.TraversalCancelledException;
import bg.sofia.uni.fmi.mpr.dfs.benchmark.BenchmarkReport;
import bg.sofia.uni.fmi.mpr.dfs.benchmark.BenchmarkRunner;
import bg.sofia.uni.fmi.mpr.dfs.benchmark.BenchmarkSettings;
import bg.sofia.uni.fmi.mpr.dfs.graph.AdjacencyListParser;
import bg.sofia.uni.fmi.mpr.dfs.graph.Graph;
import bg.sofia.uni.fmi.mpr.dfs.protocol.ErrorCode;
import bg.sofia.uni.fmi.mpr.dfs.protocol.InvalidRequestException;
import bg.sofia.uni.fmi.mpr.dfs.protocol.Request;
import bg.sofia.uni.fmi.mpr.dfs.protocol.RequestParser;
import bg.sofia.uni.fmi.mpr.dfs.protocol.Response;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Executes one request line and always returns a {@link Response}; it never throws for bad input.
 * Called concurrently from the Reactor's worker threads, so it keeps no per-request state in fields.
 */
public final class RequestHandler {

    private static final int BENCH_WARMUP_RUNS = 2;
    private static final int PATH_PREVIEW = 50;

    private static final List<String> HELP = List.of(
        "PING",
        "LIST",
        "INFO <name>",
        "DROP <name>",
        "LOAD <name> <DIRECTED|UNDIRECTED> <vertices> [adjacency, e.g. 0:1,2;1:2;2:]",
        "GENERATE <name> RANDOM <vertices> <edges> <seed> [DIRECTED|UNDIRECTED]",
        "GENERATE <name> GRID <width> <height>",
        "GENERATE <name> TREE <vertices> <seed>",
        "GENERATE <name> PATH <vertices>",
        "DFS <name> <source> <threads, 0 = sequential> [target]",
        "COMPONENTS <name> <threads, 0 = sequential>",
        "BENCH <name> <TRAVERSE|COMPONENTS> <maxThreads> <runs> [source]",
        "QUIT");

    private final RequestParser parser;
    private final GraphRepository repository;
    private final ForkJoinPoolRegistry pools;
    private final Duration computeTimeout;
    private final int maxEdges;
    private final Set<CancellationToken> activeTokens = ConcurrentHashMap.newKeySet();

    public RequestHandler(ServerConfig config, GraphRepository repository, ForkJoinPoolRegistry pools) {
        this.parser = new RequestParser(config.limits());
        this.repository = repository;
        this.pools = pools;
        this.computeTimeout = config.computeTimeout();
        this.maxEdges = config.limits().maxEdges();
    }

    public Response handle(String line) {
        try {
            return dispatch(parser.parse(line));
        } catch (InvalidRequestException | IllegalArgumentException e) {
            return Response.error(ErrorCode.BAD_REQUEST, e.getMessage());
        } catch (GraphNotFoundException e) {
            return Response.error(ErrorCode.NOT_FOUND, e.getMessage());
        } catch (RepositoryLimitException e) {
            return Response.error(ErrorCode.LIMIT_EXCEEDED, e.getMessage());
        } catch (TraversalCancelledException e) {
            return Response.error(ErrorCode.TIMEOUT,
                "Computation exceeded the limit of " + computeTimeout.toSeconds() + " s or the server is stopping");
        } catch (RuntimeException e) {
            ServerLog.error("Unexpected failure while handling a request", e);
            return Response.error(ErrorCode.INTERNAL, "Internal server error");
        }
    }

    /**
     * Aborts all running traversals, used on shutdown.
     */
    public void cancelAll() {
        activeTokens.forEach(CancellationToken::cancel);
    }

    private Response dispatch(Request request) {
        return switch (request) {
            case Request.Ping ignored -> Response.ok("PONG");
            case Request.Help ignored -> Response.ok("commands", HELP);
            case Request.Quit ignored -> Response.ok("BYE").closingConnection();
            case Request.ListGraphs ignored -> listGraphs();
            case Request.Info info -> info(info.graph());
            case Request.Drop drop -> drop(drop.graph());
            case Request.Load load -> load(load);
            case Request.Generate generate -> generate(generate);
            case Request.Dfs dfs -> dfs(dfs);
            case Request.Components components -> components(components);
            case Request.Bench bench -> bench(bench);
        };
    }

    private Response listGraphs() {
        List<String> graphs = repository.describeAll();

        return Response.ok(graphs.size() + " graph(s)", graphs);
    }

    private Response info(String name) {
        Graph graph = repository.get(name);

        return Response.ok(name + ": " + graph.describe() + " maxDegree=" + graph.maxDegree());
    }

    private Response drop(String name) {
        if (!repository.remove(name)) {
            throw new GraphNotFoundException(name);
        }

        return Response.ok("dropped " + name);
    }

    private Response load(Request.Load load) {
        Graph graph = AdjacencyListParser.parse(load.vertexCount(), load.directed(), load.adjacency(), maxEdges);
        repository.put(load.graph(), graph);

        return Response.ok("loaded " + load.graph() + ": " + graph.describe());
    }

    private Response generate(Request.Generate generate) {
        repository.checkCapacity(generate.graph(), generate.spec().adjacencyEntries());

        long start = System.nanoTime();
        Graph graph = generate.spec().generate();
        double millis = (System.nanoTime() - start) / 1_000_000.0;

        repository.put(generate.graph(), graph);

        return Response.ok(String.format(Locale.ROOT, "generated %s (%s): %s in %.1f ms",
            generate.graph(), generate.spec().describe(), graph.describe(), millis));
    }

    private Response dfs(Request.Dfs request) {
        Graph graph = repository.get(request.graph());
        DfsAlgorithm algorithm = algorithm(request.threads());

        DfsResult result = withToken(token ->
            algorithm.traverse(graph, request.source(), request.target(), token));

        String headline = String.format(Locale.ROOT, "DFS graph=%s source=%d threads=%s visited=%d time=%.3fms",
            request.graph(), result.source(), threadsLabel(request.threads()), result.visitedCount(),
            result.elapsedMillis());

        if (!result.hasTarget()) {
            return Response.ok(headline);
        }

        List<String> body = new ArrayList<>();
        body.add("target=" + result.target() + " found=" + result.targetFound()
            + " pathLength=" + Math.max(0, result.path().length - 1));

        if (result.targetFound()) {
            body.add("path=" + formatPath(result.path()));
        }

        return Response.ok(headline, body);
    }

    private Response components(Request.Components request) {
        Graph graph = repository.get(request.graph());
        DfsAlgorithm algorithm = algorithm(request.threads());

        ComponentsResult result = withToken(token -> algorithm.components(graph, token));

        return Response.ok(String.format(Locale.ROOT,
            "COMPONENTS graph=%s threads=%s components=%d largest=%d time=%.3fms",
            request.graph(), threadsLabel(request.threads()), result.componentCount(),
            result.largestComponentSize(), result.elapsedMillis()));
    }

    private Response bench(Request.Bench request) {
        Graph graph = repository.get(request.graph());
        List<CancellationToken> tokens = new ArrayList<>();

        Supplier<CancellationToken> tokenFactory = () -> {
            CancellationToken token = CancellationToken.withTimeout(computeTimeout);
            tokens.add(token);
            activeTokens.add(token);
            return token;
        };

        try {
            BenchmarkSettings settings = new BenchmarkSettings(request.mode(), request.source(),
                request.maxThreads(), BENCH_WARMUP_RUNS, request.runs());
            BenchmarkReport report = new BenchmarkRunner(pools, tokenFactory)
                .run(graph, request.graph() + " (" + graph.describe() + ")", settings);

            return Response.ok("BENCH graph=" + request.graph(), report.toTextLines());
        } finally {
            tokens.forEach(activeTokens::remove);
        }
    }

    private DfsAlgorithm algorithm(int threads) {
        return threads == Request.SEQUENTIAL ? new SequentialDfs() : new ParallelDfs(pools.get(threads));
    }

    private <T> T withToken(Function<CancellationToken, T> computation) {
        CancellationToken token = CancellationToken.withTimeout(computeTimeout);
        activeTokens.add(token);

        try {
            return computation.apply(token);
        } finally {
            activeTokens.remove(token);
        }
    }

    private static String threadsLabel(int threads) {
        return threads == Request.SEQUENTIAL ? "sequential" : Integer.toString(threads);
    }

    private static String formatPath(int[] path) {
        StringJoiner joiner = new StringJoiner(" ");

        if (path.length <= 2 * PATH_PREVIEW) {
            for (int vertex : path) {
                joiner.add(Integer.toString(vertex));
            }

            return joiner.toString();
        }

        for (int i = 0; i < PATH_PREVIEW; i++) {
            joiner.add(Integer.toString(path[i]));
        }

        joiner.add("... (" + (path.length - 2 * PATH_PREVIEW) + " more) ...");

        for (int i = path.length - PATH_PREVIEW; i < path.length; i++) {
            joiner.add(Integer.toString(path[i]));
        }

        return joiner.toString();
    }
}
