package unified.protocol.server;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import unified.protocol.server.CompanionDiagnostics.Result;
import unified.protocol.server.CompanionDiagnostics.Source;

/**
 * The {@code /unified} administrative command (SC7), independent of any command framework: both adapters pass the
 * arguments after the label and print the returned lines. Registration, permissions and the sender are the
 * platform's; everything here is read-only.
 */
public final class AdminCommand {
    private AdminCommand() {
    }

    /** The preferred label; each platform also registers a namespaced form (see the adapters). */
    public static final String LABEL = "unified";
    public static final List<String> SUBCOMMANDS = List.of("help", "status", "validate", "stats", "player");

    /** The lines to print and whether the command succeeded (a FAIL check, an unknown player or bad usage do not). */
    public record Reply(boolean success, List<String> lines) {
        public Reply {
            lines = List.copyOf(lines);
        }
    }

    /**
     * Runs {@code args} (the words after the label, possibly none).
     *
     * @param label how the sender reached the command, without the slash, for usage lines
     */
    public static Reply run(Source source, String label, String... args) {
        if (args.length == 0) {
            return new Reply(true, help(label));
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("player")) {
            if (args.length != 2) {
                return usage("Usage: /" + label + " player <name>");
            }
            List<String> lines = CompanionDiagnostics.player(source, args[1]);
            return new Reply(source.player(args[1]) != null, lines);
        }
        if (!SUBCOMMANDS.contains(sub)) {
            return usage("Unknown subcommand " + args[0] + "; see /" + label + " help");
        }
        if (args.length != 1) {
            return usage("Usage: /" + label + " " + sub);
        }
        return switch (sub) {
            case "status" -> new Reply(true, CompanionDiagnostics.status(source));
            case "validate" -> new Reply(CompanionDiagnostics.checks(source).stream()
                    .noneMatch(c -> c.result() == Result.FAIL), CompanionDiagnostics.validate(source, label));
            case "stats" -> new Reply(true, CompanionDiagnostics.stats(source));
            default -> new Reply(true, help(label));
        };
    }

    private static Reply usage(String line) {
        return new Reply(false, List.of(line));
    }

    public static List<String> help(String label) {
        String l = "/" + label;
        return List.of(
                "Unified Server administration (read-only)",
                l + " help - this list",
                l + " status - version, platform, protocol, channel, capabilities, sessions and limits",
                l + " validate - local health checks (PASS, WARN or FAIL); never tests a client connection",
                l + " stats - runtime counters since the companion started",
                l + " player <name> - whether an online player has a negotiated Unified session");
    }

    /**
     * Completions for the word being typed: subcommands first, then online player names after {@code player}.
     *
     * @param args the words typed after the label; the last one may be empty (a trailing space)
     */
    public static List<String> suggest(Collection<String> onlinePlayers, String... args) {
        List<String> out = new ArrayList<>();
        if (args.length <= 1) {
            String prefix = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(prefix)) {
                    out.add(sub);
                }
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("player")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            for (String name : onlinePlayers) {
                if (name.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    out.add(name);
                }
            }
        }
        return out;
    }
}
