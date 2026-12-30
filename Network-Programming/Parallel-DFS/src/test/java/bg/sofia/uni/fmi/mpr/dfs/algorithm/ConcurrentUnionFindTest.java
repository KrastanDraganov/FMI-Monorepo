package bg.sofia.uni.fmi.mpr.dfs.algorithm;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ConcurrentUnionFindTest {

    @Test
    void unionsAreTransitive() {
        ConcurrentUnionFind unionFind = newSets(6);

        unionFind.union(0, 1);
        unionFind.union(4, 5);
        unionFind.union(1, 5);

        assertEquals(unionFind.find(0), unionFind.find(4));
        assertNotEquals(unionFind.find(0), unionFind.find(2));
        assertEquals(0, unionFind.find(5), "the smallest index becomes the representative");
    }

    @Test
    void concurrentUnionsProduceOneSetPerResidueClass() throws Exception {
        int size = 100_000;
        int classes = 7;
        int threads = 8;
        ConcurrentUnionFind unionFind = newSets(size);
        CyclicBarrier barrier = new CyclicBarrier(threads);
        List<Thread> workers = new ArrayList<>();

        for (int t = 0; t < threads; t++) {
            int offset = t;

            Thread worker = new Thread(() -> {
                try {
                    barrier.await();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }

                for (int i = offset; i + classes < size; i += threads) {
                    unionFind.union(i + classes, i);
                }
            });

            workers.add(worker);
            worker.start();
        }

        for (Thread worker : workers) {
            worker.join();
        }

        for (int i = 0; i < size; i++) {
            assertEquals(i % classes, unionFind.find(i));
        }
    }

    private static ConcurrentUnionFind newSets(int size) {
        ConcurrentUnionFind unionFind = new ConcurrentUnionFind(size);

        for (int i = 0; i < size; i++) {
            unionFind.makeSet(i);
        }

        return unionFind;
    }
}
