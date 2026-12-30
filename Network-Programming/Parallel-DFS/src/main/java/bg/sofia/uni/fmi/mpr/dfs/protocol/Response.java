package bg.sofia.uni.fmi.mpr.dfs.protocol;

import java.util.List;

/**
 * Wire format (UTF-8, '\n' line endings):
 * <pre>
 * OK &lt;headline&gt;                     or   ERROR &lt;CODE&gt; &lt;message&gt;
 * &lt;zero or more body lines&gt;
 * END
 * </pre>
 */
public record Response(boolean ok, ErrorCode code, String headline, List<String> body, boolean closeConnection) {

    public static final String TERMINATOR = "END";

    public Response {
        body = List.copyOf(body);
    }

    public static Response ok(String headline) {
        return new Response(true, null, headline, List.of(), false);
    }

    public static Response ok(String headline, List<String> body) {
        return new Response(true, null, headline, body, false);
    }

    public static Response error(ErrorCode code, String message) {
        return new Response(false, code, message, List.of(), false);
    }

    public Response closingConnection() {
        return new Response(ok, code, headline, body, true);
    }

    public String toWire() {
        StringBuilder builder = new StringBuilder();

        if (ok) {
            builder.append("OK ").append(singleLine(headline));
        } else {
            builder.append("ERROR ").append(code.name()).append(' ').append(singleLine(headline));
        }

        builder.append('\n');

        for (String line : body) {
            String safe = singleLine(line);
            builder.append(safe.equals(TERMINATOR) ? " " + safe : safe).append('\n');
        }

        return builder.append(TERMINATOR).append('\n').toString();
    }

    private static String singleLine(String text) {
        return text.replace('\r', ' ').replace('\n', ' ');
    }
}
