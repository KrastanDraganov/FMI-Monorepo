package bg.sofia.uni.fmi.mpr.dfs.client;

import java.io.IOException;

public class MalformedReplyException extends IOException {

    public MalformedReplyException(String message) {
        super(message);
    }
}
