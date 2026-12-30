package bg.sofia.uni.fmi.mpr.dfs.server;

import bg.sofia.uni.fmi.mpr.dfs.protocol.Limits;
import bg.sofia.uni.fmi.mpr.dfs.util.CliArguments;

import java.time.Duration;
import java.util.Set;

/**
 * @param workerThreads       size of the Reactor's request-handling thread pool
 * @param workerQueueCapacity requests that may wait for a worker before new ones are rejected with BUSY
 * @param maxPendingRequests  pipelined requests one client may have queued
 * @param maxRequestBytes     maximum length of one request line
 * @param idleTimeout         clients that send nothing for this long are disconnected
 * @param computeTimeout      maximum duration of a single traversal
 */
public record ServerConfig(String host, int port, int workerThreads, int workerQueueCapacity, int maxClients,
                           int maxPendingRequests, int maxRequestBytes, Duration idleTimeout,
                           Duration computeTimeout, Limits limits) {

    public static final int DEFAULT_PORT = 7777;

    private static final Set<String> OPTIONS = Set.of("host", "port", "workers", "queue", "max-clients",
        "max-pending", "max-request-mb", "idle-timeout", "compute-timeout", "max-threads", "max-vertices",
        "max-edges", "max-graphs");

    public static ServerConfig defaults() {
        return new ServerConfig("localhost", DEFAULT_PORT, 4, 64, 64, 16, 16 * 1024 * 1024,
            Duration.ofMinutes(5), Duration.ofMinutes(2), Limits.DEFAULT);
    }

    public static ServerConfig fromArgs(String[] args) {
        CliArguments cli = CliArguments.parse(args, OPTIONS);
        ServerConfig base = defaults();
        Limits baseLimits = base.limits();

        Limits limits = new Limits(
            cli.integer("max-vertices", baseLimits.maxVertices(), 1, 100_000_000),
            cli.integer("max-edges", baseLimits.maxEdges(), 0, 500_000_000),
            cli.integer("max-threads", baseLimits.maxThreads(), 1, 256),
            baseLimits.maxRuns(),
            cli.integer("max-graphs", baseLimits.maxGraphs(), 1, 1024),
            baseLimits.maxTotalAdjacencyEntries());

        return new ServerConfig(
            cli.string("host", base.host()),
            cli.integer("port", base.port(), 0, 65_535),
            cli.integer("workers", base.workerThreads(), 1, 256),
            cli.integer("queue", base.workerQueueCapacity(), 1, 10_000),
            cli.integer("max-clients", base.maxClients(), 1, 10_000),
            cli.integer("max-pending", base.maxPendingRequests(), 1, 1_000),
            cli.integer("max-request-mb", base.maxRequestBytes() / (1024 * 1024), 1, 1024) * 1024 * 1024,
            cli.seconds("idle-timeout", base.idleTimeout()),
            cli.seconds("compute-timeout", base.computeTimeout()),
            limits);
    }

    public ServerConfig withPort(int newPort) {
        return new ServerConfig(host, newPort, workerThreads, workerQueueCapacity, maxClients, maxPendingRequests,
            maxRequestBytes, idleTimeout, computeTimeout, limits);
    }

    public ServerConfig withRequestLimits(int newMaxRequestBytes, Duration newIdleTimeout) {
        return new ServerConfig(host, port, workerThreads, workerQueueCapacity, maxClients, maxPendingRequests,
            newMaxRequestBytes, newIdleTimeout, computeTimeout, limits);
    }
}
