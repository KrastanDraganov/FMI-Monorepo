package bg.sofia.uni.fmi.mpr.dfs.client;

import bg.sofia.uni.fmi.mpr.dfs.util.CliArguments;

import java.time.Duration;
import java.util.Set;

/**
 * @param maxRetries     additional attempts after the first one when the connection fails or the server is busy
 * @param initialBackoff delay before the first retry; doubled after every failed attempt
 */
public record ClientConfig(String host, int port, Duration connectTimeout, Duration readTimeout, int maxRetries,
                           Duration initialBackoff) {

    private static final Set<String> OPTIONS =
        Set.of("host", "port", "connect-timeout", "read-timeout", "retries", "backoff-ms");

    public static ClientConfig defaults() {
        return new ClientConfig("localhost", 7777, Duration.ofSeconds(3), Duration.ofMinutes(10), 3,
            Duration.ofMillis(500));
    }

    public static ClientConfig fromArgs(String[] args) {
        CliArguments cli = CliArguments.parse(args, OPTIONS);
        ClientConfig base = defaults();

        return new ClientConfig(
            cli.string("host", base.host()),
            cli.integer("port", base.port(), 1, 65_535),
            cli.seconds("connect-timeout", base.connectTimeout()),
            cli.seconds("read-timeout", base.readTimeout()),
            cli.integer("retries", base.maxRetries(), 0, 20),
            Duration.ofMillis(cli.integer("backoff-ms", (int) base.initialBackoff().toMillis(), 1, 60_000)));
    }

    public ClientConfig withEndpoint(String newHost, int newPort) {
        return new ClientConfig(newHost, newPort, connectTimeout, readTimeout, maxRetries, initialBackoff);
    }

    public ClientConfig withRetries(int retries, Duration backoff) {
        return new ClientConfig(host, port, connectTimeout, readTimeout, retries, backoff);
    }
}
