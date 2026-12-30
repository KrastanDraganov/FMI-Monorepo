package bg.sofia.uni.fmi.mpr.dfs.server;

import bg.sofia.uni.fmi.mpr.dfs.algorithm.ForkJoinPoolRegistry;

public final class ServerMain {

    private ServerMain() {
    }

    public static void main(String[] args) {
        ServerConfig config;

        try {
            config = ServerConfig.fromArgs(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Invalid arguments: " + e.getMessage());
            System.exit(2);
            return;
        }

        GraphRepository repository = new GraphRepository(config.limits().maxGraphs(),
            config.limits().maxTotalAdjacencyEntries());
        ForkJoinPoolRegistry pools = new ForkJoinPoolRegistry(config.limits().maxThreads());
        DfsServer server = new DfsServer(config, new RequestHandler(config, repository, pools));

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                server.close();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                pools.close();
            }
        }, "shutdown-hook"));

        server.run();
    }
}
