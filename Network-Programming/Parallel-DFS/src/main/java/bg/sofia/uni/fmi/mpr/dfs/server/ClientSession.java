package bg.sofia.uni.fmi.mpr.dfs.server;

import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.SocketChannel;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Per-connection state, attached to the client's {@link SelectionKey}.
 *
 * <p>Thread ownership: the framer, the output queue and {@code closeAfterFlush} are touched only
 * by the selector thread. The request inbox is handed over to worker threads; the
 * {@code processing} flag guarantees that at most one worker drains a session at a time, so the
 * responses of one client are produced in request order.
 */
final class ClientSession {

    private final SocketChannel channel;
    private final SelectionKey key;
    private final LineFramer framer;
    private final String remoteAddress;
    private final int maxPendingRequests;

    private final Queue<String> inbox = new ConcurrentLinkedQueue<>();
    private final AtomicInteger inboxSize = new AtomicInteger();
    private final AtomicBoolean processing = new AtomicBoolean();
    private final AtomicBoolean closed = new AtomicBoolean();

    private final Deque<ByteBuffer> outbox = new ArrayDeque<>();
    private boolean closeAfterFlush;

    private volatile long lastActivityNanos = System.nanoTime();

    ClientSession(SocketChannel channel, SelectionKey key, LineFramer framer, String remoteAddress,
                  int maxPendingRequests) {
        this.channel = channel;
        this.key = key;
        this.framer = framer;
        this.remoteAddress = remoteAddress;
        this.maxPendingRequests = maxPendingRequests;
    }

    SocketChannel channel() {
        return channel;
    }

    SelectionKey key() {
        return key;
    }

    LineFramer framer() {
        return framer;
    }

    String remoteAddress() {
        return remoteAddress;
    }

    boolean offerRequest(String line) {
        if (inboxSize.incrementAndGet() > maxPendingRequests) {
            inboxSize.decrementAndGet();
            return false;
        }

        inbox.add(line);
        return true;
    }

    String pollRequest() {
        String line = inbox.poll();

        if (line != null) {
            inboxSize.decrementAndGet();
        }

        return line;
    }

    boolean hasPendingRequests() {
        return !inbox.isEmpty();
    }

    int clearRequests() {
        int dropped = 0;

        while (pollRequest() != null) {
            dropped++;
        }

        return dropped;
    }

    boolean tryStartProcessing() {
        return processing.compareAndSet(false, true);
    }

    void finishProcessing() {
        processing.set(false);
    }

    boolean isProcessing() {
        return processing.get();
    }

    void queueOutput(ByteBuffer data, boolean closeWhenFlushed) {
        outbox.add(data);
        closeAfterFlush |= closeWhenFlushed;
    }

    ByteBuffer peekOutput() {
        return outbox.peek();
    }

    void removeOutput() {
        outbox.poll();
    }

    boolean hasPendingOutput() {
        return !outbox.isEmpty();
    }

    boolean closeAfterFlush() {
        return closeAfterFlush;
    }

    boolean markClosed() {
        return closed.compareAndSet(false, true);
    }

    boolean isClosed() {
        return closed.get();
    }

    void touch() {
        lastActivityNanos = System.nanoTime();
    }

    long idleNanos(long now) {
        return now - lastActivityNanos;
    }
}
