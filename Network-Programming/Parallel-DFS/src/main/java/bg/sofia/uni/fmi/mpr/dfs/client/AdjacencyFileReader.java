package bg.sofia.uni.fmi.mpr.dfs.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Converts a human-friendly adjacency list file into a LOAD request.
 * <pre>
 * # comments and blank lines are ignored
 * vertices 5
 * directed false
 * 0: 1 2
 * 1: 3
 * 3: 4
 * </pre>
 * The header lines must come before the adjacency lines; {@code directed} defaults to false.
 */
public final class AdjacencyFileReader {

    private AdjacencyFileReader() {
    }

    public static String toLoadRequest(String graphName, Path file) throws IOException {
        Integer vertices = null;
        boolean directed = false;
        StringBuilder adjacency = new StringBuilder();
        int lineNumber = 0;

        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;

            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String trimmed = line.strip();

                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }

                String lower = trimmed.toLowerCase(Locale.ROOT);

                if (lower.startsWith("vertices")) {
                    vertices = parseNumber(trimmed.substring("vertices".length()).strip(), lineNumber);
                } else if (lower.startsWith("directed")) {
                    directed = Boolean.parseBoolean(trimmed.substring("directed".length()).strip());
                } else {
                    appendAdjacency(adjacency, trimmed, lineNumber);
                }
            }
        }

        if (vertices == null) {
            throw new IllegalArgumentException("Missing 'vertices <n>' header in " + file);
        }

        return "LOAD " + graphName + " " + (directed ? "DIRECTED" : "UNDIRECTED") + " " + vertices
            + (adjacency.isEmpty() ? "" : " " + adjacency);
    }

    private static void appendAdjacency(StringBuilder adjacency, String line, int lineNumber) {
        int colon = line.indexOf(':');

        if (colon < 0) {
            throw new IllegalArgumentException("Line " + lineNumber + ": expected '<vertex>: <neighbours...>'");
        }

        int vertex = parseNumber(line.substring(0, colon).strip(), lineNumber);
        String rest = line.substring(colon + 1).strip();

        if (!adjacency.isEmpty()) {
            adjacency.append(';');
        }

        adjacency.append(vertex).append(':');

        if (rest.isEmpty()) {
            return;
        }

        String[] neighbours = rest.split("[\\s,]+");

        for (int i = 0; i < neighbours.length; i++) {
            if (i > 0) {
                adjacency.append(',');
            }

            adjacency.append(parseNumber(neighbours[i], lineNumber));
        }
    }

    private static int parseNumber(String token, int lineNumber) {
        try {
            int value = Integer.parseInt(token);

            if (value < 0) {
                throw new NumberFormatException();
            }

            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Line " + lineNumber + ": '" + token + "' is not a vertex id");
        }
    }
}
