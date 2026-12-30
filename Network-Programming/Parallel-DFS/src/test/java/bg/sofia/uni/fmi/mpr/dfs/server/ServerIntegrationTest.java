package bg.sofia.uni.fmi.mpr.dfs.server;

import bg.sofia.uni.fmi.mpr.dfs.algorithm.ForkJoinPoolRegistry;
import bg.sofia.uni.fmi.mpr.dfs.client.AdjacencyFileReader;
import bg.sofia.uni.fmi.mpr.dfs.client.ClientConfig;
import bg.sofia.uni.fmi.mpr.dfs.client.DfsClient;
import bg.sofia.uni.fmi.mpr.dfs.client.ServerReply;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(60)
class ServerIntegrationTest {

    private final List<AutoCloseable> resources = new ArrayList<>();

    @AfterEach
    void tearDown() throws Exception {
        for (AutoCloseable resource : resources.reversed()) {
            resource.close();
        }
    }

    @Test
    void servesGraphLifecycleOverTcp() throws Exception {
        DfsClient client = client(startServer(ServerConfig.defaults().withPort(0)));

        assertEquals("PONG", client.send("PING").message());

        ServerReply generated = client.send("GENERATE grid GRID 100 100");
        assertTrue(generated.ok(), generated.format());

        ServerReply dfs = client.send("DFS grid 0 4 9999");
        assertTrue(dfs.ok(), dfs.format());
        assertTrue(dfs.message().contains("threads=4"));
        assertTrue(dfs.body().getFirst().contains("found=true"));

        ServerReply components = client.send("COMPONENTS grid 2");
        assertTrue(components.message().contains("components=1 largest=10000"), components.format());

        ServerReply list = client.send("LIST");
        assertEquals(List.of("grid: directed=false vertices=10000 edges=19800"), list.body());

        ServerReply bench = client.send("BENCH grid TRAVERSE 2 1");
        assertTrue(bench.ok(), bench.format());
        assertTrue(bench.body().stream().anyMatch(line -> line.startsWith("parallel")));

        assertTrue(client.send("DROP grid").ok());
        assertEquals("NOT_FOUND", client.send("INFO grid").errorCode());
    }

    @Test
    void reportsValidationErrorsWithoutDroppingTheConnection() throws Exception {
        DfsClient client = client(startServer(ServerConfig.defaults().withPort(0)));

        assertEquals("BAD_REQUEST", client.send("DFS bad;name 0 1").errorCode());
        assertEquals("BAD_REQUEST", client.send("LOAD g UNDIRECTED 3 0:7").errorCode());
        assertEquals("BAD_REQUEST", client.send("DFS g 0 1000").errorCode());

        assertTrue(client.send("LOAD g UNDIRECTED 3 0:1").ok());
        assertEquals("BAD_REQUEST", client.send("DFS g 5 1").errorCode());
        assertTrue(client.send("PING").ok());
    }

    @Test
    void loadsGraphFromAdjacencyFile(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("graph.txt");
        Files.writeString(file, """
            # small directed graph
            vertices 5
            directed true
            0: 1 2
            1: 3
            2:
            3: 4
            """);

        DfsClient client = client(startServer(ServerConfig.defaults().withPort(0)));

        assertTrue(client.send(AdjacencyFileReader.toLoadRequest("file", file)).ok());

        ServerReply reply = client.send("DFS file 0 0 4");
        assertTrue(reply.message().contains("visited="), reply.format());
        assertEquals("path=0 1 3 4", reply.body().get(1));
    }

    @Test
    void handlesManyConcurrentClients() throws Exception {
        int port = startServer(ServerConfig.defaults().withPort(0));
        client(port).send("GENERATE shared RANDOM 20000 80000 1");

        int clients = 16;
        ExecutorService executor = Executors.newFixedThreadPool(clients);
        resources.add(executor::shutdownNow);
        List<Future<String>> results = new ArrayList<>();

        for (int i = 0; i < clients; i++) {
            int threads = 1 + i % 4;

            results.add(executor.submit(() -> {
                try (DfsClient client = new DfsClient(clientConfig(port), message -> { })) {
                    String visited = null;

                    for (int round = 0; round < 5; round++) {
                        ServerReply reply = client.send("DFS shared 0 " + threads);
                        assertTrue(reply.ok(), reply.format());
                        visited = reply.message().replaceAll(".*visited=(\\d+).*", "$1");
                    }

                    return visited;
                }
            }));
        }

        String expected = results.getFirst().get();

        for (Future<String> result : results) {
            assertEquals(expected, result.get());
        }
    }

    @Test
    void pipelinedRequestsAreAnsweredInOrder() throws Exception {
        int port = startServer(ServerConfig.defaults().withPort(0));

        try (Socket socket = new Socket("localhost", port)) {
            OutputStream out = socket.getOutputStream();
            out.write("LOAD a UNDIRECTED 2 0:1\nINFO a\nPING\nINFO missing\n".getBytes(StandardCharsets.UTF_8));
            out.flush();

            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

            assertTrue(readStatus(in).startsWith("OK loaded a"));
            assertTrue(readStatus(in).startsWith("OK a:"));
            assertEquals("OK PONG", readStatus(in));
            assertTrue(readStatus(in).startsWith("ERROR NOT_FOUND"));
        }
    }

    @Test
    void oversizedRequestIsRejectedAndConnectionClosed() throws Exception {
        int port = startServer(ServerConfig.defaults().withPort(0).withRequestLimits(1024, Duration.ofMinutes(1)));

        try (Socket socket = new Socket("localhost", port)) {
            OutputStream out = socket.getOutputStream();
            out.write("LOAD g UNDIRECTED 3 ".repeat(200).getBytes(StandardCharsets.UTF_8));
            out.flush();

            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

            assertTrue(readStatus(in).startsWith("ERROR TOO_LARGE"));
            assertNull(in.readLine(), "server must close the connection");
        }
    }

    @Test
    void idleClientsAreDisconnected() throws Exception {
        int port = startServer(ServerConfig.defaults().withPort(0).withRequestLimits(1024, Duration.ofSeconds(1)));

        try (Socket socket = new Socket("localhost", port)) {
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

            assertTrue(readStatus(in).startsWith("ERROR TIMEOUT"));
            assertNull(in.readLine());
        }
    }

    @Test
    void clientReconnectsAfterServerClosedTheConnection() throws Exception {
        DfsClient client = client(startServer(ServerConfig.defaults().withPort(0)));

        assertEquals("BYE", client.send("QUIT").message());
        assertEquals("PONG", client.send("PING").message());
    }

    @Test
    void clientRetriesUntilServerBecomesAvailable() throws Exception {
        int port;

        try (ServerSocket probe = new ServerSocket(0)) {
            port = probe.getLocalPort();
        }

        List<String> retries = new ArrayList<>();
        DfsClient client = new DfsClient(clientConfig(port).withRetries(10, Duration.ofMillis(100)), retries::add);
        resources.add(client);

        Thread delayedStart = new Thread(() -> {
            try {
                Thread.sleep(400);
                startServer(ServerConfig.defaults().withPort(port));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        delayedStart.start();

        assertEquals("PONG", client.send("PING").message());
        assertFalse(retries.isEmpty(), "the first attempts should have failed and been retried");
        delayedStart.join();
    }

    @Test
    void clientGivesUpAfterConfiguredRetries() throws Exception {
        int port;

        try (ServerSocket probe = new ServerSocket(0)) {
            port = probe.getLocalPort();
        }

        List<String> retries = new ArrayList<>();

        try (DfsClient client = new DfsClient(clientConfig(port).withRetries(2, Duration.ofMillis(10)), retries::add)) {
            IOException e = org.junit.jupiter.api.Assertions.assertThrows(IOException.class, () -> client.send("PING"));
            assertTrue(e.getMessage().contains("3 attempt(s)"));
            assertEquals(2, retries.size());
        }
    }

    private synchronized int startServer(ServerConfig config) throws Exception {
        ForkJoinPoolRegistry pools = new ForkJoinPoolRegistry(config.limits().maxThreads());
        GraphRepository repository = new GraphRepository(config.limits().maxGraphs(),
            config.limits().maxTotalAdjacencyEntries());
        DfsServer server = new DfsServer(config, new RequestHandler(config, repository, pools));

        Thread thread = new Thread(server, "test-server");
        thread.start();

        resources.add(pools);
        resources.add(server);

        return server.awaitStarted();
    }

    private DfsClient client(int port) {
        DfsClient client = new DfsClient(clientConfig(port), message -> { });
        resources.add(client);

        return client;
    }

    private static ClientConfig clientConfig(int port) {
        return ClientConfig.defaults().withEndpoint("localhost", port);
    }

    private static String readStatus(BufferedReader in) throws IOException {
        String status = in.readLine();
        String line;

        while ((line = in.readLine()) != null && !line.equals("END")) {
            // skip the body
        }

        return status;
    }
}
