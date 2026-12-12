package unified.server.runtimetest;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;

/**
 * What the scenarios do to the server they test, independent of where it runs: the integrated server inside the client
 * JVM ({@link #inProcess}) or a dedicated server in its own JVM ({@link #process}, AT3.1), driven only through its
 * console like an administrator would. Companion state comes from the companion's own commands on a dedicated server.
 */
interface ServerSide {
    Pattern SESSIONS = Pattern.compile("Active sessions: (\\d+)");
    Pattern QUERIES = Pattern.compile("Queries: (\\d+), answers: (\\d+)");
    Pattern GAME_TIME = Pattern.compile("The (?:game )?time is (\\d+)");

    /** Runs a command as the server console and returns once the server has executed it. */
    void command(String command);

    /** Runs a console command and returns its reply lines. */
    List<String> console(String command);

    long gameTime();

    /** Unified Server sessions, or -1 when no companion runs on this server. */
    int sessions();

    /** Queries the companion has received, or -1 when no companion runs on this server. */
    long queries();

    static ServerSide inProcess(TestServerContext server, boolean companion) {
        return new ServerSide() {
            @Override
            public void command(String command) {
                server.runCommand(command);
            }

            @Override
            public List<String> console(String command) {
                return server.computeOnServer(s -> ConsoleCommands.run(s, command));
            }

            @Override
            public long gameTime() {
                return server.computeOnServer(s -> s.overworld().getGameTime());
            }

            @Override
            public int sessions() {
                return companion ? server.computeOnServer(s -> CompanionProbe.sessions()) : -1;
            }

            @Override
            public long queries() {
                return companion ? server.computeOnServer(s -> CompanionProbe.queries()) : -1;
            }
        };
    }

    static ServerSide process(ServerProcess server, boolean companion) {
        return new ServerSide() {
            @Override
            public void command(String command) {
                server.runChecked(command);
            }

            @Override
            public List<String> console(String command) {
                return server.run(command);
            }

            @Override
            public long gameTime() {
                return Long.parseLong(find(GAME_TIME, server.run("time query gametime")));
            }

            @Override
            public int sessions() {
                return companion ? Integer.parseInt(find(SESSIONS, server.run("unified status"))) : -1;
            }

            @Override
            public long queries() {
                return companion ? Long.parseLong(find(QUERIES, server.run("unified stats"))) : -1;
            }
        };
    }

    private static String find(Pattern pattern, List<String> lines) {
        for (String line : lines) {
            Matcher m = pattern.matcher(line);
            if (m.find()) {
                return m.group(1);
            }
        }
        throw new AssertionError("no " + pattern + " in " + lines);
    }
}
