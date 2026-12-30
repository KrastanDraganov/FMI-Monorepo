package bg.sofia.uni.fmi.mpr.dfs.server;

import bg.sofia.uni.fmi.mpr.dfs.protocol.ErrorCode;
import bg.sofia.uni.fmi.mpr.dfs.protocol.Response;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.CancelledKeyException;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Reactor: a single selector thread demultiplexes accept/read/write readiness events for all
 * connections and dispatches complete request lines to a bounded worker {@link ThreadPoolExecutor}.
 * Workers never touch channels; they hand finished responses back to the selector thread through
 * a task queue and {@link Selector#wakeup()}, so all socket I/O stays non-blocking and
 * single-threaded.
 */
public final class DfsServer implements Runnable, AutoCloseable {

    private static final int READ_BUFFER_SIZE = 64 * 1024;
    private static final long SELECT_TIMEOUT_MS = 500;
    private static final long IDLE_CHECK_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1);
    private static final long STARTUP_TIMEOUT_SECONDS = 10;
    private static final long SHUTDOWN_TIMEOUT_SECONDS = 5;

    private final ServerConfig config;
    private final RequestHandler requestHandler;
    private final ThreadPoolExecutor workers;
    private final Queue<Runnable> selectorTasks = new ConcurrentLinkedQueue<>();
    private final ByteBuffer readBuffer = ByteBuffer.allocateDirect(READ_BUFFER_SIZE);
    private final CountDownLatch started = new CountDownLatch(1);
    private final CountDownLatch stopped = new CountDownLatch(1);

    private volatile boolean running;
    private volatile Selector selector;
    private volatile int localPort = -1;
    private volatile IOException startupFailure;

    private ServerSocketChannel serverChannel;
    private int sessionCount;
    private long lastIdleCheck = System.nanoTime();

    public DfsServer(ServerConfig config, RequestHandler requestHandler) {
        this.config = config;
        this.requestHandler = requestHandler;
        this.workers = new ThreadPoolExecutor(config.workerThreads(), config.workerThreads(),
            0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(config.workerQueueCapacity()),
            namedThreads(), new ThreadPoolExecutor.AbortPolicy());
    }

    @Override
    public void run() {
        try {
            open();
            ServerLog.info("Parallel DFS server listening on " + config.host() + ":" + localPort
                + " (workers=" + config.workerThreads() + ")");
            eventLoop();
        } catch (IOException e) {
            if (localPort < 0) {
                startupFailure = e;
            }

            ServerLog.error("Server failure", e);
        } finally {
            started.countDown();
            shutdownResources();
            stopped.countDown();
        }
    }

    /**
     * Blocks until the server socket is bound and returns the actual port (useful with port 0).
     */
    public int awaitStarted() throws IOException, InterruptedException {
        if (!started.await(STARTUP_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            throw new IOException("Server did not start in time");
        }

        if (startupFailure != null) {
            throw startupFailure;
        }

        return localPort;
    }

    public void stop() {
        running = false;
        requestHandler.cancelAll();

        Selector current = selector;

        if (current != null) {
            current.wakeup();
        }
    }

    @Override
    public void close() throws InterruptedException {
        stop();
        stopped.await(SHUTDOWN_TIMEOUT_SECONDS * 2, TimeUnit.SECONDS);
    }

    private void open() throws IOException {
        selector = Selector.open();
        serverChannel = ServerSocketChannel.open();
        serverChannel.setOption(StandardSocketOptions.SO_REUSEADDR, true);
        serverChannel.bind(new InetSocketAddress(config.host(), config.port()));
        serverChannel.configureBlocking(false);
        serverChannel.register(selector, SelectionKey.OP_ACCEPT);

        localPort = ((InetSocketAddress) serverChannel.getLocalAddress()).getPort();
        running = true;
        started.countDown();
    }

    private void eventLoop() throws IOException {
        while (running) {
            selector.select(SELECT_TIMEOUT_MS);
            runSelectorTasks();

            Iterator<SelectionKey> keys = selector.selectedKeys().iterator();

            while (keys.hasNext()) {
                SelectionKey key = keys.next();
                keys.remove();
                handleKey(key);
            }

            closeIdleSessions();
        }
    }

    private void handleKey(SelectionKey key) {
        ClientSession session = key.attachment() instanceof ClientSession s ? s : null;

        try {
            if (!key.isValid()) {
                return;
            }

            if (key.isAcceptable()) {
                accept();
                return;
            }

            if (key.isReadable()) {
                read(session);
            }

            if (key.isValid() && key.isWritable()) {
                flush(session);
            }
        } catch (IOException | CancelledKeyException e) {
            if (session != null) {
                closeSession(session, "connection error: " + e.getMessage());
            }
        }
    }

    private void accept() throws IOException {
        SocketChannel channel = serverChannel.accept();

        if (channel == null) {
            return;
        }

        channel.configureBlocking(false);
        channel.setOption(StandardSocketOptions.TCP_NODELAY, true);

        if (sessionCount >= config.maxClients()) {
            rejectConnection(channel);
            return;
        }

        String remote = String.valueOf(channel.getRemoteAddress());
        SelectionKey key = channel.register(selector, SelectionKey.OP_READ);
        key.attach(new ClientSession(channel, key, new LineFramer(config.maxRequestBytes()), remote,
            config.maxPendingRequests()));
        sessionCount++;

        ServerLog.info("Client connected: " + remote + " (" + sessionCount + " active)");
    }

    private void rejectConnection(SocketChannel channel) {
        try (channel) {
            byte[] message = Response.error(ErrorCode.BUSY, "Too many clients, retry later").toWire()
                .getBytes(StandardCharsets.UTF_8);
            channel.write(ByteBuffer.wrap(message));
        } catch (IOException e) {
            ServerLog.error("Failed to reject a connection cleanly", e);
        }
    }

    private void read(ClientSession session) throws IOException {
        readBuffer.clear();
        int bytesRead = session.channel().read(readBuffer);

        if (bytesRead == -1) {
            closeSession(session, "client closed the connection");
            return;
        }

        session.touch();
        readBuffer.flip();

        List<String> lines;

        try {
            lines = session.framer().feed(readBuffer);
        } catch (FrameTooLongException e) {
            rejectAndClose(session, Response.error(ErrorCode.TOO_LARGE, e.getMessage()));
            return;
        }

        boolean queued = false;

        for (String line : lines) {
            if (line.isBlank()) {
                continue;
            }

            if (!session.offerRequest(line)) {
                rejectAndClose(session, Response.error(ErrorCode.LIMIT_EXCEEDED,
                    "Too many pipelined requests (limit " + config.maxPendingRequests() + ")"));
                return;
            }

            queued = true;
        }

        if (queued) {
            scheduleProcessing(session);
        }
    }

    private void scheduleProcessing(ClientSession session) {
        if (!session.tryStartProcessing()) {
            return;
        }

        try {
            workers.execute(() -> drain(session));
        } catch (RejectedExecutionException e) {
            session.finishProcessing();
            int dropped = session.clearRequests();
            byte[] busy = Response.error(ErrorCode.BUSY, "Server is overloaded, retry later").toWire()
                .getBytes(StandardCharsets.UTF_8);

            for (int i = 0; i < dropped; i++) {
                enqueueOutput(session, busy, false);
            }
        }
    }

    /**
     * Runs on a worker thread. Processes the session's queued requests in order and re-checks
     * the queue after releasing the flag, so a request that arrived in between is not lost.
     */
    private void drain(ClientSession session) {
        do {
            try {
                String line;

                while (!session.isClosed() && (line = session.pollRequest()) != null) {
                    Response response = handleSafely(line);
                    deliver(session, response);

                    if (response.closeConnection()) {
                        session.clearRequests();
                        break;
                    }
                }
            } finally {
                session.finishProcessing();
            }
        } while (session.hasPendingRequests() && !session.isClosed() && session.tryStartProcessing());
    }

    private Response handleSafely(String line) {
        try {
            return requestHandler.handle(line);
        } catch (OutOfMemoryError e) {
            return Response.error(ErrorCode.TOO_LARGE, "Not enough server memory for this request");
        }
    }

    private void deliver(ClientSession session, Response response) {
        byte[] bytes = response.toWire().getBytes(StandardCharsets.UTF_8);

        selectorTasks.add(() -> enqueueOutput(session, bytes, response.closeConnection()));
        selector.wakeup();
    }

    private void runSelectorTasks() {
        Runnable task;

        while ((task = selectorTasks.poll()) != null) {
            task.run();
        }
    }

    private void enqueueOutput(ClientSession session, byte[] bytes, boolean closeWhenFlushed) {
        if (session.isClosed()) {
            return;
        }

        session.queueOutput(ByteBuffer.wrap(bytes), closeWhenFlushed);

        try {
            flush(session);
        } catch (IOException | CancelledKeyException e) {
            closeSession(session, "write failed: " + e.getMessage());
        }
    }

    private void flush(ClientSession session) throws IOException {
        ByteBuffer pending;

        while ((pending = session.peekOutput()) != null) {
            session.channel().write(pending);

            if (pending.hasRemaining()) {
                session.key().interestOps(session.key().interestOps() | SelectionKey.OP_WRITE);
                return;
            }

            session.removeOutput();
        }

        session.key().interestOps(session.key().interestOps() & ~SelectionKey.OP_WRITE);
        session.touch();

        if (session.closeAfterFlush()) {
            closeSession(session, "closed by server");
        }
    }

    private void rejectAndClose(ClientSession session, Response response) {
        session.key().interestOps(session.key().interestOps() & ~SelectionKey.OP_READ);
        session.clearRequests();
        enqueueOutput(session, response.toWire().getBytes(StandardCharsets.UTF_8), true);
    }

    private void closeIdleSessions() {
        long now = System.nanoTime();

        if (now - lastIdleCheck < IDLE_CHECK_INTERVAL_NANOS) {
            return;
        }

        lastIdleCheck = now;
        long limit = config.idleTimeout().toNanos();
        List<ClientSession> idle = new ArrayList<>();

        for (SelectionKey key : selector.keys()) {
            if (key.attachment() instanceof ClientSession session && !session.isClosed()
                && !session.isProcessing() && !session.hasPendingOutput() && session.idleNanos(now) > limit) {
                idle.add(session);
            }
        }

        for (ClientSession session : idle) {
            rejectAndClose(session, Response.error(ErrorCode.TIMEOUT,
                "Idle for more than " + config.idleTimeout().toSeconds() + " s, closing the connection"));
        }
    }

    private void closeSession(ClientSession session, String reason) {
        if (!session.markClosed()) {
            return;
        }

        session.key().cancel();
        session.clearRequests();

        try {
            session.channel().close();
        } catch (IOException e) {
            ServerLog.error("Failed to close " + session.remoteAddress(), e);
        }

        sessionCount--;
        ServerLog.info("Client " + session.remoteAddress() + " disconnected (" + reason + "), "
            + sessionCount + " active");
    }

    private void shutdownResources() {
        running = false;
        requestHandler.cancelAll();
        workers.shutdown();

        try {
            if (!workers.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                workers.shutdownNow();
            }
        } catch (InterruptedException e) {
            workers.shutdownNow();
            Thread.currentThread().interrupt();
        }

        Selector current = selector;

        if (current != null && current.isOpen()) {
            for (SelectionKey key : current.keys()) {
                if (key.attachment() instanceof ClientSession session) {
                    closeSession(session, "server shutdown");
                }
            }

            closeQuietly(current);
        }

        if (serverChannel != null) {
            closeQuietly(serverChannel);
        }

        ServerLog.info("Server stopped");
    }

    private static void closeQuietly(AutoCloseable closeable) {
        try {
            closeable.close();
        } catch (Exception e) {
            ServerLog.error("Failed to close " + closeable, e);
        }
    }

    private static ThreadFactory namedThreads() {
        AtomicInteger counter = new AtomicInteger();

        return runnable -> {
            Thread thread = new Thread(runnable, "request-worker-" + counter.incrementAndGet());
            thread.setDaemon(true);

            return thread;
        };
    }
}
