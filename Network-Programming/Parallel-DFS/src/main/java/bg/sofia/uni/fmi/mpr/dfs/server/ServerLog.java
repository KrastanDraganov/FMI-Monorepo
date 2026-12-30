package bg.sofia.uni.fmi.mpr.dfs.server;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

final class ServerLog {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private ServerLog() {
    }

    static void info(String message) {
        System.out.println(prefix() + message);
    }

    static void error(String message, Throwable cause) {
        System.err.println(prefix() + message + ": " + cause);
    }

    private static String prefix() {
        return "[" + LocalTime.now().format(TIME) + "] [" + Thread.currentThread().getName() + "] ";
    }
}
