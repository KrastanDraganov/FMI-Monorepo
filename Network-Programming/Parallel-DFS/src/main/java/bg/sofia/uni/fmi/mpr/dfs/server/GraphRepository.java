package bg.sofia.uni.fmi.mpr.dfs.server;

import bg.sofia.uni.fmi.mpr.dfs.graph.Graph;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * The only state shared between client sessions. Graphs are immutable, so readers only need the
 * {@link ConcurrentHashMap}; writers take a lock because the capacity check and the insertion
 * must happen atomically.
 */
public final class GraphRepository {

    private final int maxGraphs;
    private final long maxTotalEntries;

    private final Map<String, Graph> graphs = new ConcurrentHashMap<>();
    private final ReentrantLock writeLock = new ReentrantLock();

    private long totalEntries;

    public GraphRepository(int maxGraphs, long maxTotalEntries) {
        this.maxGraphs = maxGraphs;
        this.maxTotalEntries = maxTotalEntries;
    }

    public Graph get(String name) {
        Graph graph = graphs.get(name);

        if (graph == null) {
            throw new GraphNotFoundException(name);
        }

        return graph;
    }

    /**
     * Fails fast before an expensive graph construction that could not be stored anyway.
     */
    public void checkCapacity(String name, long adjacencyEntries) {
        writeLock.lock();

        try {
            ensureFits(name, adjacencyEntries);
        } finally {
            writeLock.unlock();
        }
    }

    public void put(String name, Graph graph) {
        writeLock.lock();

        try {
            ensureFits(name, graph.adjacencyEntries());

            Graph previous = graphs.put(name, graph);
            totalEntries += graph.adjacencyEntries() - (previous == null ? 0 : previous.adjacencyEntries());
        } finally {
            writeLock.unlock();
        }
    }

    public boolean remove(String name) {
        writeLock.lock();

        try {
            Graph removed = graphs.remove(name);

            if (removed != null) {
                totalEntries -= removed.adjacencyEntries();
            }

            return removed != null;
        } finally {
            writeLock.unlock();
        }
    }

    public List<String> describeAll() {
        return graphs.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> entry.getKey() + ": " + entry.getValue().describe())
            .toList();
    }

    private void ensureFits(String name, long adjacencyEntries) {
        Graph existing = graphs.get(name);

        if (existing == null && graphs.size() >= maxGraphs) {
            throw new RepositoryLimitException("At most " + maxGraphs + " graphs can be stored, DROP one first");
        }

        long freed = existing == null ? 0 : existing.adjacencyEntries();

        if (totalEntries - freed + adjacencyEntries > maxTotalEntries) {
            throw new RepositoryLimitException("Server graph storage is full (" + maxTotalEntries
                + " adjacency entries), DROP a graph first");
        }
    }
}
