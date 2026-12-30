package bg.sofia.uni.fmi.mpr.dfs.client;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.InterruptedIOException;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Blocking TCP client for the DFS server. Every request is retried with exponential back-off
 * when the connection cannot be established, breaks mid-request, times out, or the server
 * answers {@code ERROR BUSY}. All protocol commands are idempotent, so re-sending is safe.
 */
public final class DfsClient implements AutoCloseable {

    private static final String TERMINATOR = "END";
    private static final long MAX_REPLY_CHARS = 16L * 1024 * 1024;
    private static final Duration MAX_BACKOFF = Duration.ofSeconds(10);

    private final ClientConfig config;
    private final Consumer<String> retryListener;

    private Socket socket;
    private BufferedReader reader;
    private BufferedWriter writer;

    public DfsClient(ClientConfig config) {
        this(config, message -> System.err.println("[client] " + message));
    }

    public DfsClient(ClientConfig config, Consumer<String> retryListener) {
        this.config = config;
        this.retryListener = retryListener;
    }

    public ServerReply send(String request) throws IOException {
        if (request == null || request.isBlank() || request.indexOf('\n') >= 0 || request.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("A request must be a single non-empty line");
        }

        int attempts = config.maxRetries() + 1;
        IOException lastFailure = null;

        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                connectIfNeeded();
                writer.write(request);
                writer.write('\n');
                writer.flush();

                ServerReply reply = readReply();

                if (reply.isRetryable() && attempt < attempts) {
                    backOff(attempt, attempts, "server is busy (" + reply.message() + ")");
                    continue;
                }

                return reply;
            } catch (MalformedReplyException e) {
                disconnect();
                throw e;
            } catch (IOException e) {
                lastFailure = e;
                disconnect();

                if (attempt < attempts) {
                    backOff(attempt, attempts, describe(e));
                }
            }
        }

        throw new IOException("Request failed after " + attempts + " attempt(s): " + describe(lastFailure),
            lastFailure);
    }

    public boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    @Override
    public void close() {
        disconnect();
    }

    private void connectIfNeeded() throws IOException {
        if (isConnected()) {
            return;
        }

        Socket fresh = new Socket();

        try {
            fresh.connect(new InetSocketAddress(config.host(), config.port()), (int) config.connectTimeout().toMillis());
            fresh.setSoTimeout((int) config.readTimeout().toMillis());
            fresh.setTcpNoDelay(true);
        } catch (IOException e) {
            fresh.close();
            throw e;
        }

        socket = fresh;
        reader = new BufferedReader(new InputStreamReader(fresh.getInputStream(), StandardCharsets.UTF_8));
        writer = new BufferedWriter(new OutputStreamWriter(fresh.getOutputStream(), StandardCharsets.UTF_8));
    }

    private ServerReply readReply() throws IOException {
        String status = reader.readLine();

        if (status == null) {
            throw new EOFException("Server closed the connection");
        }

        List<String> body = new ArrayList<>();
        long totalChars = status.length();
        String line;

        while (!TERMINATOR.equals(line = reader.readLine())) {
            if (line == null) {
                throw new EOFException("Server closed the connection in the middle of a reply");
            }

            totalChars += line.length();

            if (totalChars > MAX_REPLY_CHARS) {
                throw new MalformedReplyException("Reply exceeds " + MAX_REPLY_CHARS + " characters");
            }

            body.add(line);
        }

        return ServerReply.parse(status, body);
    }

    private void backOff(int attempt, int attempts, String reason) throws InterruptedIOException {
        long delay = Math.min(config.initialBackoff().toMillis() << (attempt - 1), MAX_BACKOFF.toMillis());
        retryListener.accept(reason + "; retrying in " + delay + " ms (attempt " + (attempt + 1) + " of " + attempts + ")");

        try {
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while waiting to retry");
        }
    }

    private void disconnect() {
        if (socket == null) {
            return;
        }

        try {
            socket.close();
        } catch (IOException ignored) {
            // the socket is being discarded anyway
        }

        socket = null;
        reader = null;
        writer = null;
    }

    private static String describe(IOException e) {
        if (e == null) {
            return "unknown error";
        }

        return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
    }
}
