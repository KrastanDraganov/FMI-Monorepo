package bg.sofia.uni.fmi.mpr.dfs.client;

import java.util.List;

/**
 * @param errorCode null for successful replies
 */
public record ServerReply(boolean ok, String errorCode, String message, List<String> body) {

    private static final String OK_PREFIX = "OK";
    private static final String ERROR_PREFIX = "ERROR";
    private static final String BUSY = "BUSY";

    public ServerReply {
        body = List.copyOf(body);
    }

    public static ServerReply parse(String statusLine, List<String> body) throws MalformedReplyException {
        if (statusLine.equals(OK_PREFIX) || statusLine.startsWith(OK_PREFIX + " ")) {
            return new ServerReply(true, null, statusLine.substring(OK_PREFIX.length()).strip(), body);
        }

        if (statusLine.startsWith(ERROR_PREFIX + " ")) {
            String rest = statusLine.substring(ERROR_PREFIX.length() + 1);
            int space = rest.indexOf(' ');
            String code = space < 0 ? rest : rest.substring(0, space);
            String message = space < 0 ? "" : rest.substring(space + 1);

            return new ServerReply(false, code, message, body);
        }

        throw new MalformedReplyException("Unexpected status line from server: " + statusLine);
    }

    public boolean isRetryable() {
        return BUSY.equals(errorCode);
    }

    public String format() {
        StringBuilder builder = new StringBuilder(ok ? "OK " + message : "ERROR " + errorCode + ": " + message);

        for (String line : body) {
            builder.append(System.lineSeparator()).append("  ").append(line);
        }

        return builder.toString();
    }
}
