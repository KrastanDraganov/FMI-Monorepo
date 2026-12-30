package bg.sofia.uni.fmi.mpr.dfs.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Interactive (or piped) command line client. Besides the server commands it understands
 * {@code LOADFILE <name> <path>}, which reads an adjacency list file and sends it as LOAD.
 */
public final class ClientMain {

    private static final String PROMPT = "dfs> ";

    private ClientMain() {
    }

    public static void main(String[] args) {
        ClientConfig config;

        try {
            config = ClientConfig.fromArgs(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Invalid arguments: " + e.getMessage());
            System.exit(2);
            return;
        }

        boolean interactive = System.console() != null;

        if (interactive) {
            System.out.println("Parallel DFS client for " + config.host() + ":" + config.port()
                + ". Type HELP for the server commands, LOADFILE <name> <path> to upload a file, QUIT to exit.");
        }

        try (DfsClient client = new DfsClient(config);
             BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            repl(client, input, interactive);
        } catch (IOException e) {
            System.err.println("Failed to read input: " + e.getMessage());
        }
    }

    private static void repl(DfsClient client, BufferedReader input, boolean interactive) throws IOException {
        while (true) {
            if (interactive) {
                System.out.print(PROMPT);
                System.out.flush();
            }

            String line = input.readLine();

            if (line == null) {
                return;
            }

            line = line.strip();

            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }

            if (!interactive) {
                System.out.println(PROMPT + abbreviate(line));
            }

            execute(client, line);

            if (line.equalsIgnoreCase("QUIT")) {
                return;
            }
        }
    }

    private static void execute(DfsClient client, String line) {
        try {
            String request = line.toUpperCase(Locale.ROOT).startsWith("LOADFILE ") ? loadFileRequest(line) : line;

            long start = System.nanoTime();
            ServerReply reply = client.send(request);
            double roundTripMillis = (System.nanoTime() - start) / 1_000_000.0;

            System.out.println(reply.format());
            System.out.printf(Locale.ROOT, "  (round trip %.1f ms)%n", roundTripMillis);
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid input: " + e.getMessage());
        } catch (IOException e) {
            System.out.println("Request failed: " + e.getMessage());
        }
    }

    private static String loadFileRequest(String line) throws IOException {
        String[] parts = line.split("\\s+", 3);

        if (parts.length != 3) {
            throw new IllegalArgumentException("Usage: LOADFILE <name> <path>");
        }

        return AdjacencyFileReader.toLoadRequest(parts[1], Path.of(parts[2]));
    }

    private static String abbreviate(String line) {
        return line.length() <= 120 ? line : line.substring(0, 117) + "...";
    }
}
