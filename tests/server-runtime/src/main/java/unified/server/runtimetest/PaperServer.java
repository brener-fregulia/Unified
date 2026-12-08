package unified.server.runtimetest;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A real Paper server in its own process, for SC4's network test: the client joins it over TCP like any player. Runs
 * only in an isolated directory whose {@code eula.txt} the person running the test accepted; this class never writes
 * that file and never passes an EULA flag. Commands go through the console (stdin), results come from its output.
 */
final class PaperServer implements AutoCloseable {
    private static final Pattern GAME_TIME = Pattern.compile("The time is (\\d+)");

    private final Process process;
    private final Writer console;
    private final List<String> lines = new ArrayList<>();
    final int port;

    /** Whether {@code dir/eula.txt} says {@code eula=true}; written only by a person. */
    static boolean eulaAccepted(Path dir) {
        try {
            return Files.readString(dir.resolve("eula.txt")).lines().anyMatch(l -> l.strip().equals("eula=true"));
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Prepares {@code dir} (server.properties, the plugin or none, the plugin's config.json) and starts Paper.
     *
     * @param plugin the Unified Server Paper JAR, or {@code null} for Paper without it
     * @param pluginConfig the plugin's config.json, or {@code null} for its defaults
     */
    static PaperServer start(Path paperJar, Path dir, Path plugin, String pluginConfig) throws IOException {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        Files.writeString(dir.resolve("server.properties"), String.join("\n",
                "online-mode=false", "server-ip=127.0.0.1", "server-port=" + port, "level-type=minecraft\\:flat",
                "generate-structures=false", "spawn-protection=0", "spawn-monsters=false", "view-distance=4",
                "simulation-distance=4", "max-players=4", "motd=Unified SC4 test", "enable-rcon=false",
                "enable-query=false", "") );
        Path plugins = Files.createDirectories(dir.resolve("plugins"));
        try (var old = Files.list(plugins)) {
            for (Path p : old.filter(p -> p.getFileName().toString().startsWith("unified-server-paper-")).toList()) {
                Files.delete(p);
            }
        }
        Path data = dir.resolve("plugins").resolve("UnifiedServer");
        Files.deleteIfExists(data.resolve("config.json"));
        if (plugin != null) {
            Files.copy(plugin, plugins.resolve(plugin.getFileName()));
            if (pluginConfig != null) {
                Files.createDirectories(data);
                Files.writeString(data.resolve("config.json"), pluginConfig);
            }
        }
        String java = ProcessHandle.current().info().command().orElse("java");
        Process process = new ProcessBuilder(java, "-Xms1G", "-Xmx1G",
                "-Dunified.test.instance=paper", "-jar", paperJar.toAbsolutePath().toString(),
                "--nogui").directory(dir.toFile()).redirectErrorStream(true).start();
        PaperServer server = new PaperServer(process, port);
        server.awaitLine(l -> l.contains("Done ("), 300);
        return server;
    }

    private PaperServer(Process process, int port) {
        this.process = process;
        this.port = port;
        this.console = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8);
        Thread reader = new Thread(() -> {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream(),
                    StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) {
                    ServerRuntimeGameTest.LOGGER.info("[paper] {}", line);
                    synchronized (lines) {
                        lines.add(line);
                        lines.notifyAll();
                    }
                }
            } catch (IOException ignored) {
                // process ended
            }
        }, "Paper output");
        reader.setDaemon(true);
        reader.start();
    }

    void command(String command) {
        try {
            console.write(command + "\n");
            console.flush();
        } catch (IOException e) {
            throw new AssertionError("Paper console closed", e);
        }
    }

    /** The first output line from now on that matches, waiting up to {@code seconds}. */
    String awaitLine(Predicate<String> match, int seconds) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        synchronized (lines) {
            int from = 0;
            while (true) {
                for (int i = from; i < lines.size(); i++) {
                    if (match.test(lines.get(i))) {
                        String found = lines.get(i);
                        lines.subList(0, i + 1).clear();
                        return found;
                    }
                }
                from = lines.size();
                long left = deadline - System.nanoTime();
                if (left <= 0 || !process.isAlive() && from == lines.size()) {
                    throw new AssertionError("Paper never printed the expected line (alive: " + process.isAlive()
                            + ")");
                }
                try {
                    lines.wait(Math.max(1, TimeUnit.NANOSECONDS.toMillis(left)));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                }
            }
        }
    }

    /** Clears output seen so far, so later waits only match new lines. */
    void forget() {
        synchronized (lines) {
            lines.clear();
        }
    }

    long gameTime() {
        forget();
        command("time query gametime");
        Matcher m = GAME_TIME.matcher(awaitLine(l -> GAME_TIME.matcher(l).find(), 30));
        m.find();
        return Long.parseLong(m.group(1));
    }

    /** Stops the server and returns once the process ended; the plugin's shutdown line is checked by the caller. */
    String stop(Predicate<String> shutdownLine) {
        forget();
        command("stop");
        String found = shutdownLine == null ? null : awaitLine(shutdownLine, 120);
        try {
            if (!process.waitFor(120, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return found;
    }

    @Override
    public void close() {
        if (process.isAlive()) {
            command("stop");
            try {
                if (!process.waitFor(120, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
            }
        }
    }
}
