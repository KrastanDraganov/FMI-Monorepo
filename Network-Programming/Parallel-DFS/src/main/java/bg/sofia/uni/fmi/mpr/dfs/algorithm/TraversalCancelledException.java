package bg.sofia.uni.fmi.mpr.dfs.algorithm;

public class TraversalCancelledException extends RuntimeException {

    public TraversalCancelledException() {
        super("Traversal was cancelled or exceeded its time limit");
    }
}
