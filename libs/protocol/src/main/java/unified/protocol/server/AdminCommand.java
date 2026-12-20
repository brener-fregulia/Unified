package unified.protocol.server;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import unified.protocol.server.CompanionDiagnostics.Result;
import unified.protocol.server.CompanionDiagnostics.Source;

/**
 * The {@code /unified} administrative command (SC7, SC9.1), independent of any command framework: both adapters pass
 * the arguments after the label and print the returned lines. Registration, permissions and the sender are the
 * platform's. {@code help}, {@code status}, {@code validate}, {@code stats}, {@code player}, {@code config} and
 * {@code config get} are read-only; {@code config set} and {@code reload} change the configuration through
 * {@link LiveConfig} and run only for a {@link Caller} the platform found allowed to (the configuration permission,
 * Q-SC19). The platform also hides those two from callers without it; the check here is the second line.
 */
public final class AdminCommand {
    private AdminCommand() {
    }

    /** The preferred label; each platform also registers a namespaced form (see the adapters). */
    public static final String LABEL = "unified";
    public static final List<String> SUBCOMMANDS = List.of("help", "status", "validate", "stats", "player", "config",
            "reload");

    /**
     * Who runs the command and whether the platform granted the configuration permission ({@code unified:admin.config}
     * on Fabric, {@code unified.admin.config} on Paper; the console always has it).
     */
    public record Caller(LiveConfig.Actor actor, boolean mayChange) {
        public static Caller console() {
            return new Caller(LiveConfig.Actor.console(), true);
        }

        /** A caller with the diagnostic permission only. */
        public static Caller readOnly(LiveConfig.Actor actor) {
            return new Caller(actor, false);
        }
    }

    /** The lines to print and whether the command succeeded (a FAIL check, an unknown player or bad usage do not). */
    public record Reply(boolean success, List<String> lines, Set<Integer> headings) {
        public Reply(boolean success, List<String> lines) {
            this(success, lines, Set.of());
        }

        public Reply {
            lines = List.copyOf(lines);
            headings = Set.copyOf(headings);
        }
    }

    /**
     * Runs {@code args} (the words after the label, possibly none).
     *
     * @param label how the sender reached the command, without the slash, for usage lines
     */
    public static Reply run(Source source, String label, String... args) {
        return run(source, Caller.readOnly(LiveConfig.Actor.console()), label, args);
    }

    /**
     * Runs {@code args} for {@code caller}.
     *
     * @param label how the sender reached the command, without the slash, for usage lines
     */
    public static Reply run(Source source, Caller caller, String label, String... args) {
        if (args.length == 0) {
            return new Reply(true, help(label));
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("config")) {
            return config(source, caller, label, args);
        }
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
            case "reload" -> {
                Reply reply = change(source, caller, label, live -> live.reload(caller.actor()));
                if (reply.success()) {
                    yield reply;
                }
                List<String> lines = new ArrayList<>(List.of("Configuration reload failed"));
                lines.addAll(reply.lines());
                yield new Reply(false, lines);
            }
            default -> new Reply(true, help(label));
        };
    }

    private static Reply config(Source source, Caller caller, String label, String... args) {
        LiveConfig live = source.liveConfig();
        if (live == null) {
            return usage("Live configuration is not available on this server");
        }
        if (args.length == 1) {
            return listing(live);
        }
        String op = args[1].toLowerCase(Locale.ROOT);
        if (op.equals("get") && args.length == 3) {
            ConfigKey key = ConfigKey.byKey(args[2]);
            if (key == null) {
                return usage("Unknown key " + args[2] + "; known keys: " + String.join(", ", ConfigKey.keys()));
            }
            String domain = key.integer() ? key.min() + " to " + key.max() : "true or false";
            return new Reply(true, List.of(key.key(), "  Current: " + key.get(live.config()),
                    "  Type: " + key.type(), "  Default: " + key.get(CompanionConfig.defaults()),
                    "  Accepted: " + domain), Set.of(0));
        }
        if (op.equals("set") && args.length == 4) {
            return change(source, caller, label, l -> l.set(caller.actor(), args[2], args[3]));
        }
        return usage("Usage: /" + label + " config [get <key> | set <key> <value>]");
    }

    private static Reply change(Source source, Caller caller, String label,
            Function<LiveConfig, LiveConfig.Outcome> action) {
        LiveConfig live = source.liveConfig();
        if (live == null) {
            return usage("Live configuration is not available on this server");
        }
        if (!caller.mayChange()) {
            return usage("Changing the configuration needs the configuration permission; see /" + label + " help");
        }
        LiveConfig.Outcome outcome = action.apply(live);
        return new Reply(outcome.success(), outcome.lines());
    }

    /** The widest listing row, in characters, readable at the default chat width (SC9.1.1). */
    static final int ROW_WIDTH = 56;

    private static Reply listing(LiveConfig live) {
        List<String> lines = new ArrayList<>();
        Set<Integer> headings = new HashSet<>();
        CompanionConfig defaults = CompanionConfig.defaults();
        headings.add(lines.size());
        lines.add("Unified Server config (revision " + live.revision() + ")");
        String previousSection = "";
        for (ConfigKey key : ConfigKey.values()) {
            String section = key.section();
            if (!Objects.equals(section, previousSection)) {
                headings.add(lines.size());
                lines.add(section == null ? "General"
                        : section.substring(0, 1).toUpperCase(Locale.ROOT) + section.substring(1));
                previousSection = section;
            }
            String row = "  " + key.leaf() + " = " + key.get(live.config());
            String details = key.type() + " | default " + key.get(defaults);
            if (row.length() + 3 + details.length() <= ROW_WIDTH) {
                lines.add(row + " | " + details);
            } else {
                // A long key (limits.shulker_access_tick_micros, SA4.1) continues on an indented line, so every row
                // stays readable at the default chat width.
                lines.add(row);
                lines.add("      " + details);
            }
        }
        return new Reply(true, lines, headings);
    }

    private static Reply usage(String line) {
        return new Reply(false, List.of(line));
    }

    public static List<String> help(String label) {
        String l = "/" + label;
        return List.of(
                "Unified Server administration",
                l + " help - this list",
                l + " status - version, platform, protocol, channel, capabilities, sessions and limits",
                l + " validate - local health checks (PASS, WARN or FAIL); never tests a client connection",
                l + " stats - runtime counters since the companion started",
                l + " player <name> - whether an online player has a negotiated Unified session",
                l + " config - every configuration key, its value and its default",
                l + " config get <key> - one key",
                l + " config set <key> <value> - change a key now and save it (configuration permission)",
                l + " reload - apply the configuration file now, if every value is valid (configuration permission)");
    }

    /**
     * Completions for the word being typed: subcommands first, then online player names after {@code player}.
     *
     * @param args the words typed after the label; the last one may be empty (a trailing space)
     */
    public static List<String> suggest(Collection<String> onlinePlayers, String... args) {
        return suggest(onlinePlayers, false, args);
    }

    /**
     * As {@link #suggest(Collection, String...)}; {@code reload} and {@code config set} are offered only when
     * {@code mayChange}.
     */
    public static List<String> suggest(Collection<String> onlinePlayers, boolean mayChange, String... args) {
        List<String> out = new ArrayList<>();
        if (args.length <= 1) {
            String prefix = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(prefix) && (mayChange || !sub.equals("reload"))) {
                    out.add(sub);
                }
            }
        } else if (args[0].equalsIgnoreCase("config")) {
            String last = args[args.length - 1];
            if (args.length == 2) {
                for (String op : mayChange ? List.of("get", "set") : List.of("get")) {
                    if (op.startsWith(last.toLowerCase(Locale.ROOT))) {
                        out.add(op);
                    }
                }
            } else if (args.length == 3 && (args[1].equalsIgnoreCase("get")
                    || mayChange && args[1].equalsIgnoreCase("set"))) {
                for (String key : ConfigKey.keys()) {
                    if (key.startsWith(last)) {
                        out.add(key);
                    }
                }
            } else if (args.length == 4 && mayChange && args[1].equalsIgnoreCase("set")) {
                ConfigKey key = ConfigKey.byKey(args[2]);
                if (key != null) {
                    for (String value : key.suggestions()) {
                        if (value.startsWith(last.toLowerCase(Locale.ROOT))) {
                            out.add(value);
                        }
                    }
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
