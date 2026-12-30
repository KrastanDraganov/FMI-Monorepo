package bg.sofia.uni.fmi.mpr.dfs.protocol;

public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
