package bg.sofia.uni.fmi.mpr.dfs.graph;

/**
 * Parses the wire adjacency format {@code 0:1,2;1:2;2:} - entries separated by {@code ;},
 * each entry is {@code vertex:neighbour,neighbour,...}. Whitespace is not allowed.
 */
public final class AdjacencyListParser {

    private static final int MAX_DIGITS = 10;

    private AdjacencyListParser() {
    }

    public static Graph parse(int vertexCount, boolean directed, String adjacency, int maxEdges) {
        GraphBuilder builder = new GraphBuilder(vertexCount, directed);

        if (adjacency == null || adjacency.isEmpty()) {
            return builder.build();
        }

        Tokenizer tokenizer = new Tokenizer(adjacency, vertexCount);

        while (!tokenizer.atEnd()) {
            if (tokenizer.peek() == ';') {
                tokenizer.advance();
                continue;
            }

            int from = tokenizer.readVertex();
            tokenizer.expect(':');

            while (!tokenizer.atEnd() && tokenizer.peek() != ';') {
                int to = tokenizer.readVertex();

                if (builder.edgeCount() >= maxEdges) {
                    throw new IllegalArgumentException("Too many edges, the limit is " + maxEdges);
                }

                builder.addEdge(from, to);

                if (!tokenizer.atEnd() && tokenizer.peek() == ',') {
                    tokenizer.advance();
                    tokenizer.requireDigit();
                } else if (!tokenizer.atEnd() && tokenizer.peek() != ';') {
                    throw tokenizer.unexpected();
                }
            }
        }

        return builder.build();
    }

    private static final class Tokenizer {

        private final String text;
        private final int vertexCount;
        private int position;

        Tokenizer(String text, int vertexCount) {
            this.text = text;
            this.vertexCount = vertexCount;
        }

        boolean atEnd() {
            return position >= text.length();
        }

        char peek() {
            return text.charAt(position);
        }

        void advance() {
            position++;
        }

        void expect(char expected) {
            if (atEnd() || peek() != expected) {
                throw atEnd()
                    ? new IllegalArgumentException("Expected '" + expected + "' at end of adjacency list")
                    : unexpected();
            }

            position++;
        }

        void requireDigit() {
            if (atEnd() || !Character.isDigit(peek())) {
                throw new IllegalArgumentException("Expected vertex id at position " + position);
            }
        }

        int readVertex() {
            requireDigit();

            long value = 0;
            int digits = 0;

            while (!atEnd() && peek() >= '0' && peek() <= '9') {
                if (++digits > MAX_DIGITS) {
                    throw new IllegalArgumentException("Vertex id too long at position " + position);
                }

                value = value * 10 + (peek() - '0');
                position++;
            }

            if (value >= vertexCount) {
                throw new IllegalArgumentException(
                    "Vertex " + value + " is out of range [0, " + vertexCount + ")");
            }

            return (int) value;
        }

        IllegalArgumentException unexpected() {
            char c = peek();
            String shown = c >= 0x20 && c < 0x7F ? "'" + c + "'" : "code " + (int) c;

            return new IllegalArgumentException("Unexpected character " + shown + " at position " + position);
        }
    }
}
