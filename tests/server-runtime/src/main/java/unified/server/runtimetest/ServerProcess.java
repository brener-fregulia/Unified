package unified.server.runtimetest;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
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
 * A real dedicated server in its own process (its own JVM), for the network tests: the client joins it over TCP like
 * any player. Paper (SC4) or, since AT3.1, Fabric through the official Fabric server launcher. Runs only in an isolated
 * directory whose {@code eula.txt} a person accepted; this class never writes that file and never passes an EULA
 * flag. Commands go through the console (stdin), results come from its output.
 */
final class ServerProcess implements AutoCloseable {
    /** Log prefixes: "[12:00:00 INFO]: " (Paper), "[12:00:00] [Server thread/INFO]: " (vanilla), a logger (Forge). */
    private static final Pattern PREFIX = Pattern.compile("^\\[[^\\]]*\\]( \\[[^\\]]*\\]){0,2}: ");
    private static int markers;
    private static final Pattern ANSI = Pattern.compile("\u001B\\[[0-9;?]*[A-Za-z]");

    /** Paper: "The time is N"; vanilla 26.3: "The game time is N tick(s)". */
    private static final Pattern GAME_TIME = Pattern.compile("The (?:game )?time is (\\d+)");
    /** Newer servers (26.3, not 1.21.4) log command feedback to the console as "System chat: ...". */
    private static final String SYSTEM_CHAT = "System chat: ";
    /** Marks a warning or error line of a vanilla-style log; Paper's prefix has no "/WARN]". */
    private static final String PROBLEM = "\0";

    private final Process process;
    private final Writer console;
    private final List<String> lines = new ArrayList<>();
    /** Every output line since start, never cleared (AT3 reads command replies and audit lines from it). */
    private final List<String> history = new ArrayList<>();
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
    static ServerProcess startPaper(Path paperJar, Path dir, Path plugin, String pluginConfig) throws IOException {
        return startPaper(paperJar, dir, plugin, pluginConfig, List.of());
    }

    /**
     * As {@link #start(Path, Path, Path, String)} with fixture plugins (AT3: LuckPerms) copied into {@code plugins/}.
     * Paperclip's Mojang server, patched JAR and libraries go to {@code unified_server.test.paper.cache} when set
     * (AT3: a runner-owned cache outside the EULA fixture, so the fixture holds only disposable state).
     */
    static ServerProcess startPaper(Path paperJar, Path dir, Path plugin, String pluginConfig, List<Path> extraPlugins)
            throws IOException {
        int port = ServerRuntimeGameTest.freePort();
        Files.writeString(dir.resolve("server.properties"), String.join("\n",
                "online-mode=false", "server-ip=127.0.0.1", "server-port=" + port, "level-type=minecraft\\:flat",
                "generate-structures=false", "spawn-protection=0", "difficulty=peaceful", "view-distance=4",
                // Not spawn-monsters=false: where Minecraft still has that property, Paper then refuses a summoned monster too.
                "simulation-distance=4", "max-players=4", "motd=Unified SC4 test", "enable-rcon=false",
                "enable-query=false", "white-list=false", "") );
        Path plugins = Files.createDirectories(dir.resolve("plugins"));
        try (var old = Files.list(plugins)) {
            for (Path p : old.filter(p -> p.getFileName().toString().startsWith("unified-server-")
                    || p.getFileName().toString().startsWith("LuckPerms-")
                    || p.getFileName().toString().startsWith("unified-sa4-")).toList()) {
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
        for (Path extra : extraPlugins) {
            Files.copy(extra, plugins.resolve(extra.getFileName()));
        }
        String java = ProcessHandle.current().info().command().orElse("java");
        List<String> command = new ArrayList<>(List.of(java, "-Xms1G", "-Xmx1G", "-Dunified.test.instance=paper",
                // Console replies (LuckPerms too) are matched as text: English whatever the desktop locale.
                "-Duser.language=en", "-Duser.country=US"));
        String cache = System.getProperty("unified_server.test.paper.cache");
        if (cache != null) {
            Files.createDirectories(Path.of(cache));
            command.add("-DbundlerRepoDir=" + cache);
        }
        command.addAll(List.of("-jar", paperJar.toAbsolutePath().toString(), "--nogui"));
        return launch(command, dir, port, "paper");
    }

    /**
     * AT3.1: a Fabric dedicated server in its own JVM, started like a production install: the official Fabric server
     * launcher of {@code install} (from the pinned Fabric installer), its vanilla {@code server.jar} and bundled
     * libraries kept outside {@code dir} ({@code fabric.gameJarPath}, {@code bundlerRepoDir}), and the given mod JARs
     * unchanged through {@code fabric.addMods} (nothing is copied into the fixture). {@code dir} is the server's game
     * directory: world, config, logs, ops.json. {@code server.properties} is written for loopback on {@code port}.
     */
    static ServerProcess startFabric(Path install, Path dir, List<Path> mods, int port) throws IOException {
        return startFabric(install, dir, mods, port, 0);
    }

    /** As above with vanilla's spawn protection radius (it applies once the server has an operator). */
    static ServerProcess startFabric(Path install, Path dir, List<Path> mods, int port, int spawnProtection)
            throws IOException {
        String loader = System.getProperty("unified_server.test.loader", "fabric");
        if (!loader.equals("fabric")) {
            return startForgeFamily(loader, install, dir, mods, port, spawnProtection);
        }
        Files.writeString(dir.resolve("server.properties"), String.join("\n",
                "online-mode=false", "server-ip=127.0.0.1", "server-port=" + port, "level-type=minecraft\\:flat",
                "generate-structures=false", "spawn-protection=" + spawnProtection, "spawn-monsters=false", "view-distance=4",
                "simulation-distance=4", "max-players=4", "motd=Unified AT3.1 Fabric", "enable-rcon=false",
                "enable-query=false", "op-permission-level=4", "white-list=false", ""));
        String java = ProcessHandle.current().info().command().orElse("java");
        List<String> command = new ArrayList<>(List.of(java, "-Xms1G", "-Xmx1G",
                "-Dunified.test.instance=fabric-server",
                // Console replies are matched as text: keep them in English whatever the desktop locale.
                "-Duser.language=en", "-Duser.country=US",
                "-Dfabric.gameJarPath=" + install.resolve("server.jar").toAbsolutePath(),
                "-DbundlerRepoDir=" + install.resolve("bundler").toAbsolutePath()));
        if (!mods.isEmpty()) {
            command.add("-Dfabric.addMods=" + String.join(File.pathSeparator,
                    mods.stream().map(p -> p.toAbsolutePath().toString()).toList()));
        }
        command.addAll(List.of("-jar", install.resolve("fabric-server-launch.jar").toAbsolutePath().toString(),
                "nogui"));
        return launch(command, dir, port, "fabric");
    }

    /**
     * A NeoForge or Forge dedicated server as its official installer leaves it: the installer's own argument file, with
     * its paths made absolute because the working directory is the fixture and the libraries stay outside it. The mod
     * JARs are copied, unchanged, into the fixture's {@code mods} folder, the only place these loaders look.
     */
    private static ServerProcess startForgeFamily(String loader, Path install, Path dir, List<Path> mods, int port,
            int spawnProtection) throws IOException {
        Files.writeString(dir.resolve("server.properties"), String.join("\n",
                "online-mode=false", "server-ip=127.0.0.1", "server-port=" + port, "level-type=minecraft\\:flat",
                "generate-structures=false", "spawn-protection=" + spawnProtection, "spawn-monsters=false", "view-distance=4",
                "simulation-distance=4", "max-players=4", "motd=Unified " + loader, "enable-rcon=false",
                "enable-query=false", "op-permission-level=4", "white-list=false", ""));
        Path modsDir = Files.createDirectories(dir.resolve("mods"));
        try (var old = Files.list(modsDir)) {
            for (Path p : old.filter(p -> p.getFileName().toString().startsWith("unified-server-")).toList()) {
                Files.delete(p);
            }
        }
        for (Path mod : mods) {
            Files.copy(mod, modsDir.resolve(mod.getFileName()));
        }
        Path root = install.toAbsolutePath();
        if (loader.equals("forge") && !Files.exists(dir.resolve("libraries"))) {
            // Forge's shim JAR reads "libraries/" from the working directory and offers no other way.
            Files.createSymbolicLink(dir.resolve("libraries"), root.resolve("libraries"));
        }
        Path arguments;
        try (var files = Files.walk(root.resolve("libraries"))) {
            arguments = files.filter(p -> p.getFileName().toString().equals("unix_args.txt")).findFirst().orElseThrow();
        }
        // Separators and "=" come before a relative path; the shim JAR is Forge's only path outside libraries/.
        String text = Files.readString(arguments).replaceAll("(?m)(^|[\\s:=])libraries(?=[/\\s])", "$1" + root + "/libraries")
                .replaceAll("-jar (?=forge-)", "-jar " + root + "/");
        Path absolute = dir.resolve("unified-test-args.txt");
        Files.writeString(absolute, text);
        String java = ProcessHandle.current().info().command().orElse("java");
        return launch(new ArrayList<>(List.of(java, "-Xms1G", "-Xmx1G", "-Dunified.test.instance=" + loader + "-server",
                "-Duser.language=en", "-Duser.country=US", "@" + absolute, "nogui")), dir, port, loader);
    }

    /**
     * SA3.4: Mojang's own dedicated server, as an unmodded install runs it: the {@code server.jar} of the pinned Fabric
     * install (the official Mojang bundler, unchanged), no loader and no mod. {@code dir} is the PO-authorized fixture
     * the Fabric cases use; its {@code eula.txt} is checked by the caller. {@code server.properties} as for Fabric.
     */
    static ServerProcess startVanilla(Path install, Path dir, int port) throws IOException {
        Files.writeString(dir.resolve("server.properties"), String.join("\n",
                "online-mode=false", "server-ip=127.0.0.1", "server-port=" + port, "level-type=minecraft\\:flat",
                "generate-structures=false", "spawn-protection=0", "spawn-monsters=false", "view-distance=4",
                "simulation-distance=4", "max-players=4", "motd=Unified SA3.4 vanilla", "enable-rcon=false",
                "enable-query=false", "op-permission-level=4", "white-list=false", ""));
        String java = ProcessHandle.current().info().command().orElse("java");
        List<String> command = new ArrayList<>(List.of(java, "-Xms1G", "-Xmx1G",
                "-Dunified.test.instance=vanilla-server", "-Duser.language=en", "-Duser.country=US",
                "-DbundlerRepoDir=" + install.resolve("bundler").toAbsolutePath(),
                "-jar", install.resolve("server.jar").toAbsolutePath().toString(), "nogui"));
        return launch(command, dir, port, "vanilla");
    }

    private static ServerProcess launch(List<String> command, Path dir, int port, String label) throws IOException {
        if ("1".equals(System.getenv("UNIFIED_SA_PROFILE"))) {
            // SA4.1 development measurement (off by default): section timings appended to /unified stats.
            command.add(1, "-Dunified.dev.saProfile=true");
        }
        Process process = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).start();
        ServerProcess server = new ServerProcess(process, port, label);
        server.awaitLine(l -> l.contains("Done ("), 300);
        return server;
    }

    /** The server's process id, for the evidence (a different JVM from the client). */
    long pid() {
        return process.pid();
    }

    private final String label;

    private ServerProcess(Process process, int port, String label) {
        this.process = process;
        this.port = port;
        this.label = label;
        this.console = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8);
        Thread reader = new Thread(() -> {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream(),
                    StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) {
                    // Paper colours its console with ANSI escapes even without a terminal; compare plain text.
                    line = ANSI.matcher(line).replaceAll("");
                    ServerRuntimeGameTest.LOGGER.info("[{}] {}", label, line);
                    synchronized (lines) {
                        lines.add(line);
                        history.add(line);
                        lines.notifyAll();
                    }
                }
            } catch (IOException ignored) {
                // process ended
            }
        }, label + " server output");
        reader.setDaemon(true);
        reader.start();
    }

    void command(String command) {
        try {
            console.write(command + "\n");
            console.flush();
        } catch (IOException e) {
            throw new AssertionError(label + " console closed", e);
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
                    throw new AssertionError(label + " never printed the expected line (alive: " + process.isAlive()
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

    /** The output line count so far, for {@link #since(int)}. */
    int mark() {
        synchronized (lines) {
            return history.size();
        }
    }

    /** Output lines after {@code mark}, without the log prefix. */
    List<String> since(int mark) {
        synchronized (lines) {
            return history.subList(Math.min(mark, history.size()), history.size()).stream()
                    .map(l -> PREFIX.matcher(l).replaceFirst("")).map(ServerProcess::unwrap).toList();
        }
    }

    private static String unwrap(String line) {
        return line.startsWith(SYSTEM_CHAT) ? line.substring(SYSTEM_CHAT.length()) : line;
    }

    /** Every output line since start, raw (with the log prefix and level), for audit-line checks. */
    List<String> rawSince(int mark) {
        synchronized (lines) {
            return List.copyOf(history.subList(Math.min(mark, history.size()), history.size()));
        }
    }

    /**
     * Runs a console command and returns exactly its reply lines: the command is followed by an unknown marker
     * command, which the console processes in order and answers with "...at3end&lt;n&gt;&lt;--[HERE]" (never shown
     * to players), so the reply is complete when the marker's error appears.
     */
    List<String> run(String command) {
        String marker = "at3end" + (++markers);
        int mark = mark();
        forget();
        command(command);
        command(marker);
        awaitLine(l -> l.contains(marker + "<--[HERE]"), 60);
        // Log entries: a line with the log prefix starts one, lines without it continue it (multi-line messages).
        List<List<String>> entries = new ArrayList<>();
        for (String raw : rawSince(mark)) {
            Matcher m = PREFIX.matcher(raw);
            if (m.lookingAt()) {
                boolean problem = m.group().contains("/WARN]") || m.group().contains("/ERROR]");
                entries.add(new ArrayList<>(List.of((problem ? PROBLEM : "") + raw.substring(m.end()))));
            } else if (entries.isEmpty()) {
                entries.add(new ArrayList<>(List.of(raw)));
            } else {
                entries.getLast().add(raw);
            }
        }
        // Newer servers log command feedback as "System chat: ..."; anything else there (a mod's own log lines, such as
        // the companion's audit line) is not part of the reply. Older versions have no such prefix (the
        // marker's own error shows it), so there warnings, which no reply is,
        // and the companion's two kinds of information lines are left out.
        // Paper 26.3 has it for the game's own feedback only: a plugin's reply comes without it.
        boolean prefixed = !label.equals("paper")
                && entries.stream().anyMatch(e -> e.getFirst().startsWith(SYSTEM_CHAT + "Unknown or incomplete"));
        List<String> reply = new ArrayList<>();
        for (List<String> entry : entries) {
            String first = entry.getFirst();
            if (first.contains(marker) || first.startsWith("Unknown or incomplete command")
                    || first.startsWith(SYSTEM_CHAT + "Unknown or incomplete command")) {
                break;
            }
            if (prefixed ? !first.startsWith(SYSTEM_CHAT)
                    : first.startsWith(PROBLEM) || first.startsWith("Unified Server configuration ")
                            || first.startsWith("Update check: ")) {
                continue;
            }
            reply.add(unwrap(first));
            reply.addAll(entry.subList(1, entry.size()));
        }
        ServerRuntimeGameTest.LOGGER.info("[server-runtime] {} console {} -> {}", label, command, reply);
        return List.copyOf(reply);
    }

    /** As {@link #run(String)} for a world command that must succeed: a syntax error is a test defect, not ignored. */
    List<String> runChecked(String command) {
        List<String> reply = run(command);
        ServerRuntimeGameTest.check(reply.stream().noneMatch(l -> l.startsWith("Incorrect argument")
                || l.startsWith("Unknown or incomplete command") || l.contains("<--[HERE]")),
                label + " rejected the command " + command + ": " + reply);
        return reply;
    }

    /** Runs a console command and returns the lines printed until one contains {@code last} (30 s at most). */
    List<String> console(String command, String last) {
        int mark = mark();
        forget();
        command(command);
        awaitLine(l -> l.contains(last), 30);
        List<String> out = since(mark);
        ServerRuntimeGameTest.LOGGER.info("[server-runtime] paper console {} -> {}", command, out);
        return out;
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
