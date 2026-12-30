package bg.sofia.uni.fmi.mpr.dfs.protocol;

public enum ErrorCode {
    BAD_REQUEST(false),
    NOT_FOUND(false),
    LIMIT_EXCEEDED(false),
    TOO_LARGE(false),
    TIMEOUT(false),
    BUSY(true),
    INTERNAL(false);

    private final boolean retryable;

    ErrorCode(boolean retryable) {
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
