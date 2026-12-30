package bg.sofia.uni.fmi.mpr.dfs.server;

public class FrameTooLongException extends Exception {

    public FrameTooLongException(int maxBytes) {
        super("Request line exceeds the limit of " + maxBytes + " bytes");
    }
}
