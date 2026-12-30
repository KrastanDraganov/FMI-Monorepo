package bg.sofia.uni.fmi.mpr.dfs.server;

public class GraphNotFoundException extends RuntimeException {

    public GraphNotFoundException(String name) {
        super("No graph named '" + name + "', use LIST to see the loaded graphs");
    }
}
