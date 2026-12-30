package bg.sofia.uni.fmi.mpr.dfs.algorithm;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lazily creates and caches one {@link ForkJoinPool} per requested parallelism level,
 * so repeated requests with the same thread count do not pay thread start-up costs.
 */
public final class ForkJoinPoolRegistry implements AutoCloseable {

    private final int maxParallelism;
    private final ConcurrentMap<Integer, ForkJoinPool> pools = new ConcurrentHashMap<>();

    public ForkJoinPoolRegistry(int maxParallelism) {
        if (maxParallelism < 1) {
            throw new IllegalArgumentException("Max parallelism must be positive");
        }

        this.maxParallelism = maxParallelism;
    }

    public ForkJoinPool get(int parallelism) {
        if (parallelism < 1 || parallelism > maxParallelism) {
            throw new IllegalArgumentException(
                "Thread count must be between 1 and " + maxParallelism + ", got " + parallelism);
        }

        return pools.computeIfAbsent(parallelism, ForkJoinPoolRegistry::createPool);
    }

    @Override
    public void close() {
        pools.values().forEach(ForkJoinPool::shutdownNow);

        for (ForkJoinPool pool : pools.values()) {
            try {
                pool.awaitTermination(1, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private static ForkJoinPool createPool(int parallelism) {
        AtomicInteger counter = new AtomicInteger();

        ForkJoinPool.ForkJoinWorkerThreadFactory factory = pool -> {
            ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(pool);
            thread.setName("dfs-p" + parallelism + "-worker-" + counter.incrementAndGet());

            return thread;
        };

        return new ForkJoinPool(parallelism, factory, null, false);
    }
}
