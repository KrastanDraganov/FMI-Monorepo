package bg.sofia.uni.fmi.mpr.dfs.algorithm;

import bg.sofia.uni.fmi.mpr.dfs.graph.Graph;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Arrays;
import java.util.concurrent.CountedCompleter;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.RecursiveAction;
import java.util.concurrent.atomic.LongAdder;

import static bg.sofia.uni.fmi.mpr.dfs.algorithm.TraversalSupport.CANCEL_CHECK_MASK;

/**
 * Work-stealing parallel DFS on a {@link ForkJoinPool}.
 *
 * <p>
 * Every task runs an ordinary iterative DFS on a private stack. Vertices are
 * claimed with a
 * CAS on a shared {@code int[]}, so each vertex is expanded by exactly one
 * task. When the local
 * stack is large enough and the worker's deque has few queued tasks (i.e. other
 * workers may be
 * idle), the bottom half of the stack - the oldest entries, closest to the root
 * and therefore
 * usually the largest unexplored subtrees - is split off into a new forked
 * task. Idle workers
 * steal such tasks from the other end of the busy workers' deques.
 *
 * <p>
 * The resulting forest is a valid spanning forest of the reachable vertices,
 * but the visit
 * order is not the lexicographic DFS order of the sequential algorithm;
 * producing that order is
 * inherently sequential (P-complete).
 *
 * <p>
 * Connected components start DFS roots in parallel from disjoint vertex ranges.
 * When a search
 * reaches a vertex already claimed by a different root, the two roots are
 * merged in a
 * {@link ConcurrentUnionFind}; a final pass replaces every label with its set
 * representative.
 */
public final class ParallelDfs implements DfsAlgorithm {

    private static final VarHandle SLOTS = MethodHandles.arrayElementVarHandle(int[].class);

    private static final int NO_LABEL = -1;
    private static final int MIN_SPLIT_SIZE = 8;
    private static final int MAX_SURPLUS_TASKS = 2;
    private static final int MIN_RANGE_GRAIN = 4096;
    private static final int RANGES_PER_THREAD = 16;
    private static final int MERGE_CACHE_SIZE = 256;

    private final ForkJoinPool pool;

    public ParallelDfs(ForkJoinPool pool) {
        this.pool = pool;
    }

    @Override
    public DfsResult traverse(Graph graph, int source, int target, CancellationToken token) {
        TraversalSupport.validateTraversal(graph, source, target);

        int[] parents = TraversalSupport.newUnvisited(graph.vertexCount());
        Search search = new Search(graph, parents, target, token, null);
        long start = System.nanoTime();

        parents[source] = source;

        if (source == target) {
            search.targetFound = true;
        } else {
            pool.invoke(new DfsTask(null, search, LocalStack.of(source), NO_LABEL));
        }

        long elapsed = System.nanoTime() - start;

        if (search.aborted && !search.targetFound) {
            throw new TraversalCancelledException();
        }

        int visited = (int) search.claimed.sum() + 1;
        int[] path = TraversalSupport.buildPath(parents, source, target);

        return new DfsResult(source, target, visited, parents, path, elapsed, threads());
    }

    @Override
    public ComponentsResult components(Graph graph, CancellationToken token) {
        TraversalSupport.validateComponents(graph);

        int vertexCount = graph.vertexCount();
        int[] labels = TraversalSupport.newUnvisited(vertexCount);
        ConcurrentUnionFind unionFind = new ConcurrentUnionFind(vertexCount);
        Search search = new Search(graph, labels, DfsResult.NO_TARGET, token, unionFind);
        int grain = Math.max(MIN_RANGE_GRAIN, vertexCount / (threads() * RANGES_PER_THREAD));
        long start = System.nanoTime();

        pool.invoke(new RootSweepTask(null, search, 0, vertexCount, grain));

        if (search.aborted) {
            throw new TraversalCancelledException();
        }

        pool.invoke(new RelabelTask(labels, unionFind, 0, vertexCount, grain));

        long elapsed = System.nanoTime() - start;

        return TraversalSupport.summarizeComponents(labels, elapsed, threads());
    }

    @Override
    public int threads() {
        return pool.getParallelism();
    }

    /**
     * Depth-first exploration from the vertices on {@code stack}. Newly discovered
     * vertices get
     * {@code label} (components) or their parent (traversal). Work is shed to idle
     * workers by
     * forking the bottom half of the stack as a child of {@code owner}.
     *
     * <p>
     * In components mode, labels already merged with {@code label} are remembered
     * in a small
     * direct-mapped cache; sets only ever grow, so a cached merge never becomes
     * stale.
     *
     * @return the number of vertices claimed by this call
     */
    private static long explore(CountedCompleter<?> owner, Search search, LocalStack stack, int label) {
        Graph graph = search.graph;
        int[] slots = search.slots;
        int target = search.target;
        ConcurrentUnionFind unionFind = search.unionFind;
        int[] merged = null;
        long claimed = 0;
        int steps = 0;

        while (stack.size > 0) {
            if ((++steps & CANCEL_CHECK_MASK) == 0 && search.shouldStop()) {
                break;
            }

            int vertex = stack.pop();
            int value = label == NO_LABEL ? vertex : label;
            int end = graph.neighborsEnd(vertex);

            for (int i = graph.neighborsStart(vertex); i < end; i++) {
                int neighbor = graph.neighborAt(i);
                int seen = slots[neighbor];

                if (seen == UNVISITED) {
                    seen = (int) SLOTS.compareAndExchange(slots, neighbor, UNVISITED, value);

                    if (seen == UNVISITED) {
                        claimed++;

                        if (neighbor == target) {
                            search.targetFound = true;
                            search.stopped = true;
                            return claimed;
                        }

                        stack.push(neighbor);
                        continue;
                    }
                }

                if (unionFind != null && seen != label) {
                    if (merged == null) {
                        merged = new int[MERGE_CACHE_SIZE];
                        Arrays.fill(merged, UNVISITED);
                    }

                    int slot = seen & (MERGE_CACHE_SIZE - 1);

                    if (merged[slot] != seen) {
                        unionFind.union(label, seen);
                        merged[slot] = seen;
                    }
                }
            }

            if (stack.size >= MIN_SPLIT_SIZE && ForkJoinTask.getSurplusQueuedTaskCount() <= MAX_SURPLUS_TASKS) {
                owner.addToPendingCount(1);
                new DfsTask(owner, search, stack.splitBottomHalf(), label).fork();
            }
        }

        return claimed;
    }

    /**
     * State shared by all tasks of one traversal. Only the slot array and the
     * union-find are
     * written concurrently (through CAS); the flags are monotonic (false to true)
     * and the
     * counter is a {@link LongAdder}.
     */
    private static final class Search {

        final Graph graph;
        final int[] slots;
        final int target;
        final CancellationToken token;
        final ConcurrentUnionFind unionFind;
        final LongAdder claimed = new LongAdder();

        volatile boolean stopped;
        volatile boolean aborted;
        volatile boolean targetFound;

        Search(Graph graph, int[] slots, int target, CancellationToken token, ConcurrentUnionFind unionFind) {
            this.graph = graph;
            this.slots = slots;
            this.target = target;
            this.token = token;
            this.unionFind = unionFind;
        }

        boolean shouldStop() {
            if (stopped) {
                return true;
            }

            if (token.isCancelled()) {
                aborted = true;
                stopped = true;
            }

            return stopped;
        }
    }

    /**
     * Growable int stack owned by a single task.
     */
    private static final class LocalStack {

        private static final int INITIAL_CAPACITY = 16;

        int[] data;
        int size;

        LocalStack(int[] data, int size) {
            this.data = data;
            this.size = size;
        }

        static LocalStack empty() {
            return new LocalStack(new int[INITIAL_CAPACITY], 0);
        }

        static LocalStack of(int vertex) {
            LocalStack stack = empty();
            stack.push(vertex);

            return stack;
        }

        void push(int vertex) {
            if (size == data.length) {
                data = Arrays.copyOf(data, size * 2);
            }

            data[size++] = vertex;
        }

        int pop() {
            return data[--size];
        }

        void clear() {
            size = 0;
        }

        LocalStack splitBottomHalf() {
            int half = size / 2;
            int[] stolen = Arrays.copyOf(data, Math.max(INITIAL_CAPACITY, half));

            System.arraycopy(data, half, data, 0, size - half);
            size -= half;

            return new LocalStack(stolen, half);
        }
    }

    private static final class DfsTask extends CountedCompleter<Void> {

        private final Search search;
        private final LocalStack stack;
        private final int label;

        DfsTask(CountedCompleter<?> completer, Search search, LocalStack stack, int label) {
            super(completer);
            this.search = search;
            this.stack = stack;
            this.label = label;
        }

        @Override
        public void compute() {
            search.claimed.add(explore(this, search, stack, label));
            tryComplete();
        }
    }

    /**
     * Recursively splits the vertex range, then scans its part: every vertex that
     * is still
     * unclaimed becomes the root of a new DFS. Its union-find set is created before
     * the claim so
     * that any task observing the new label can already use it.
     */
    private static final class RootSweepTask extends CountedCompleter<Void> {

        private final Search search;
        private final int from;
        private final int to;
        private final int grain;

        RootSweepTask(CountedCompleter<?> completer, Search search, int from, int to, int grain) {
            super(completer);
            this.search = search;
            this.from = from;
            this.to = to;
            this.grain = grain;
        }

        @Override
        public void compute() {
            int low = from;
            int high = to;

            while (high - low > grain) {
                int middle = (low + high) >>> 1;
                addToPendingCount(1);
                new RootSweepTask(this, search, middle, high, grain).fork();
                high = middle;
            }

            Graph graph = search.graph;
            int[] labels = search.slots;
            LocalStack stack = LocalStack.empty();

            for (int v = low; v < high; v++) {
                if (search.stopped || (v & CANCEL_CHECK_MASK) == 0 && search.shouldStop()) {
                    break;
                }

                if (labels[v] != UNVISITED) {
                    continue;
                }

                search.unionFind.makeSet(v);

                if (!SLOTS.compareAndSet(labels, v, UNVISITED, v) || graph.degree(v) == 0) {
                    continue;
                }

                stack.push(v);
                explore(this, search, stack, v);
                stack.clear();
            }

            tryComplete();
        }
    }

    private static final class RelabelTask extends RecursiveAction {

        private final int[] labels;
        private final ConcurrentUnionFind unionFind;
        private final int from;
        private final int to;
        private final int grain;

        RelabelTask(int[] labels, ConcurrentUnionFind unionFind, int from, int to, int grain) {
            this.labels = labels;
            this.unionFind = unionFind;
            this.from = from;
            this.to = to;
            this.grain = grain;
        }

        @Override
        protected void compute() {
            if (to - from > grain) {
                int middle = (from + to) >>> 1;
                invokeAll(new RelabelTask(labels, unionFind, from, middle, grain),
                        new RelabelTask(labels, unionFind, middle, to, grain));
                return;
            }

            for (int v = from; v < to; v++) {
                labels[v] = unionFind.find(labels[v]);
            }
        }
    }
}
