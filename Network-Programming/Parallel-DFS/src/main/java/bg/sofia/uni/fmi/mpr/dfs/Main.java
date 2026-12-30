package bg.sofia.uni.fmi.mpr.dfs;

import bg.sofia.uni.fmi.mpr.dfs.benchmark.BenchmarkMain;
import bg.sofia.uni.fmi.mpr.dfs.client.ClientMain;
import bg.sofia.uni.fmi.mpr.dfs.server.ServerMain;

import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;

public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            usage();
            return;
        }

        String[] rest = Arrays.copyOfRange(args, 1, args.length);

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "server" -> ServerMain.main(rest);
            case "client" -> ClientMain.main(rest);
            case "benchmark" -> BenchmarkMain.main(rest);
            default -> usage();
        }
    }

    private static void usage() {
        System.err.println("Usage: java -jar parallel-dfs.jar <server|client|benchmark> [--option value ...]");
        System.exit(2);
    }
}
