package bg.sofia.uni.fmi.mpr.dfs.util;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Minimal {@code --key value} command line parser that rejects unknown options.
 */
public final class CliArguments {

    private final Map<String, String> values;

    private CliArguments(Map<String, String> values) {
        this.values = values;
    }

    public static CliArguments parse(String[] args, Set<String> allowedKeys) {
        Map<String, String> values = new HashMap<>();

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];

            if (!arg.startsWith("--")) {
                throw new IllegalArgumentException("Expected an option like --key, got '" + arg + "'");
            }

            String key = arg.substring(2);

            if (!allowedKeys.contains(key)) {
                throw new IllegalArgumentException("Unknown option --" + key + ", allowed: " + allowedKeys);
            }

            if (i + 1 >= args.length) {
                throw new IllegalArgumentException("Missing value for --" + key);
            }

            values.put(key, args[++i]);
        }

        return new CliArguments(values);
    }

    public String string(String key, String defaultValue) {
        return values.getOrDefault(key, defaultValue);
    }

    public int integer(String key, int defaultValue, int min, int max) {
        long value = longValue(key, defaultValue);

        if (value < min || value > max) {
            throw new IllegalArgumentException("--" + key + " must be between " + min + " and " + max);
        }

        return (int) value;
    }

    public long longValue(String key, long defaultValue) {
        String raw = values.get(key);

        if (raw == null) {
            return defaultValue;
        }

        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("--" + key + " must be an integer, got '" + raw + "'");
        }
    }

    public Duration seconds(String key, Duration defaultValue) {
        String raw = values.get(key);

        if (raw == null) {
            return defaultValue;
        }

        long seconds = longValue(key, 0);

        if (seconds < 1) {
            throw new IllegalArgumentException("--" + key + " must be a positive number of seconds");
        }

        return Duration.ofSeconds(seconds);
    }
}
