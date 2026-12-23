package unified.protocol.server;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import unified.protocol.ProtocolLimits;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Grant;
import unified.protocol.message.Message;
import unified.protocol.negotiation.Negotiation;
import unified.protocol.negotiation.ServerOffer;

/**
 * Read-only administrative reports of a running server companion (SC7), shared by Unified Server Fabric and Unified
 * Server Paper: {@code status}, {@code validate}, {@code stats} and {@code player}. Every value comes from the
 * adapter's {@link Source}, read from the running server at the moment the command runs; nothing is cached, assumed or
 * written, no frame is sent and no world is touched. Output is plain lines, so both platforms print the same text.
 *
 * <p>{@link #validate} checks only what the server can see locally; it never reports a client connection as working.
 * Server thread only, like {@link CompanionEndpoint}.
 */
public final class CompanionDiagnostics {
    private CompanionDiagnostics() {
    }

    public enum Result {
        PASS, WARN, FAIL
    }

    /** One health check: a short name and what was actually observed. */
    public record Check(Result result, String name, String detail) {
        public static Check pass(String name, String detail) {
            return new Check(Result.PASS, name, detail);
        }

        public static Check warn(String name, String detail) {
            return new Check(Result.WARN, name, detail);
        }

        public static Check fail(String name, String detail) {
            return new Check(Result.FAIL, name, detail);
        }

        public String line() {
            return "[" + result + "] " + name + ": " + detail;
        }
    }

    /** An online player as the server sees them; {@code announcedChannel} is the client's own channel registration. */
    public record OnlinePlayer(String name, UUID id, boolean announcedChannel) {
    }

    /**
     * What the adapter reports about its running server. Every method reads the live state (never a value remembered
     * from start-up), so a report reflects the moment the command runs.
     */
    public interface Source {
        /** {@code Unified Server Fabric} or {@code Unified Server Paper}. */
        String companionName();

        String companionVersion();

        /** Server software and loader, as the server reports them. */
        String platform();

        String minecraftVersion();

        /** The configuration in use and how it was loaded. */
        CompanionConfig.Loaded config();

        /** The running endpoint, or {@code null} (companion disabled, or the server has not started it). */
        CompanionEndpoint<?> endpoint();

        /** Whether this companion's serverbound receiver for {@link ProtocolLimits#CHANNEL} is registered now. */
        boolean incomingChannelRegistered();

        /** Whether the clientbound direction of {@link ProtocolLimits#CHANNEL} is registered now. */
        boolean outgoingChannelRegistered();

        /** Provider and runtime-dependency checks only this platform can make; read-only and cheap. */
        List<Check> platformChecks();

        /** The online player with exactly this name (case-insensitive), or {@code null}. */
        OnlinePlayer player(String name);

        /**
         * SA4.1: whether the online player holds the Shulker Access permission now (a live check), or null where no
         * permission applies (the integrated host's owner) or the player is not online.
         */
        default Boolean shulkerAccessPermission(UUID player) {
            return null;
        }

        /** SA4.1: why Shulker Access is requested but not attached on this server (an unqualified build), or null. */
        default String shulkerAccessProblem() {
            return null;
        }

        /** UPD2: what the server's own update check knows, or null while {@code updates.check} is off. */
        default String updateStatus() {
            return null;
        }

        /** The live configuration (SC9.1), or {@code null} where changes are not supported (tests, the client host). */
        default LiveConfig liveConfig() {
            return null;
        }
    }

    /** The one start-up line: version, enabled state, protocol, channel and capabilities. */
    public static String startupLine(String companionName, String version, CompanionConfig.Loaded loaded) {
        CompanionConfig config = loaded.config();
        String origin = switch (loaded.origin()) {
            case FILE -> loaded.warnings().isEmpty() ? "" : "; " + loaded.warnings().size() + " config warning(s)";
            case CREATED -> "; default " + loaded.file().getFileName() + " written";
            case UNREADABLE -> "; " + loaded.file().getFileName() + " unreadable, defaults in use";
        };
        if (!config.enabled()) {
            return companionName + " " + version + " disabled by " + loaded.file().getFileName()
                    + ": no channel registered, no capability advertised" + origin;
        }
        return companionName + " " + version + " enabled: protocol " + ProtocolLimits.PROTOCOL_VERSION + ", channel "
                + ProtocolLimits.CHANNEL + ", capabilities " + capabilities(CompanionEndpoint.grants(config)) + origin;
    }

    /**
     * The start-up notice when {@code providers.shulker_summary} is on [Approved 2026-12-11, SC8], or {@code null}:
     * the administrator must know that third-party protection is not consulted.
     */
    public static String shulkerNotice(String companionName, CompanionConfig config) {
        if (!config.enabled() || !config.shulkerSummary()) {
            return null;
        }
        return companionName + ": providers.shulker_summary is on. Players within reach can see a summary of placed "
                + "Shulker Boxes they may open by vanilla rules (lock, spawn protection, world border, no pending "
                + "loot); third-party protection plugins or mods (claims, regions) are NOT checked.";
    }

    /** One line naming every provider and whether it is on, from the file and what the endpoint offers. */
    static String providers(CompanionConfig config, CompanionEndpoint<?> endpoint) {
        return "Providers: trial_spawner_cooldown " + (config.trialSpawnerCooldown() ? "on" : "off")
                + ", shulker_summary " + shulkerState(config, endpoint)
                + ", entity_owner " + (config.entityOwner() ? "on" : "off")
                + " (names " + (config.entityOwnerNames() ? "on" : "off") + ")"
                + ", block_progress " + (config.blockProgress() ? "on" : "off")
                + ", entity_timers " + (config.entityTimers() ? "on" : "off")
                + ", shulker_access " + (endpoint != null && endpoint.shulkerAccess() != null
                        ? "on (authorized players, qualified storage)" : "off");
    }

    static String shulkerState(CompanionConfig config, CompanionEndpoint<?> endpoint) {
        boolean offered = endpoint != null && endpoint.offer().enabled().contains(ShulkerBoxSummary.GRANT);
        return config.shulkerSummary() ? "on (opt-in; third-party protection not checked)"
                : offered ? "off for remote players; on for this integrated server's host"
                : "off (default; opt-in)";
    }

    public static List<String> status(Source source) {
        CompanionConfig config = source.config().config();
        CompanionEndpoint<?> endpoint = source.endpoint();
        List<String> out = new ArrayList<>();
        out.add(source.companionName() + " " + source.companionVersion());
        out.add("Platform: " + source.platform() + "; Minecraft " + source.minecraftVersion());
        if (!config.enabled()) {
            out.add("Companion: disabled by " + source.config().file().getFileName()
                    + " (no channel registered, no capability advertised, clients stay client-only)");
        } else if (endpoint == null) {
            out.add("Companion: enabled in the configuration, but not running");
        } else {
            out.add("Companion: enabled and running");
        }
        if (endpoint != null) {
            ServerOffer offer = endpoint.offer();
            out.add("Protocol versions: " + range(offer.minProtocol(), offer.maxProtocol()));
        } else {
            out.add("Protocol versions: none offered (library supports " + ProtocolLimits.PROTOCOL_VERSION + ")");
        }
        out.add("Channel " + ProtocolLimits.CHANNEL + ": incoming " + registered(source.incomingChannelRegistered())
                + ", outgoing " + registered(source.outgoingChannelRegistered()));
        out.add(providers(config, endpoint));
        out.add("Capabilities: " + (endpoint == null ? "none advertised" : capabilities(endpoint.offer().enabled())));
        out.add("Active sessions: " + (endpoint == null ? 0 : endpoint.sessionCount()));
        out.add("Request limits: " + config.requestsPerSecond() + "/s per player (burst " + config.burst() + "), "
                + config.requestsPerTick() + " per tick, " + config.maxTickMicros() + " µs per tick, Shulker Access "
                + config.shulkerAccessTickMicros() + " µs per tick, "
                + ProtocolLimits.MAX_QUERY_ITEMS + " items per query");
        String updates = source.updateStatus();
        out.add("Updates: " + (updates == null ? "not checked (updates.check is off)" : updates));
        LiveConfig live = source.liveConfig();
        if (live != null) {
            out.add("Configuration: revision " + live.revision() + " (" + source.config().file().getFileName()
                    + "; changed live with /unified config set or reload)");
        }
        return out;
    }

    /** Every check, in a fixed order; read-only and local to this server. */
    public static List<Check> checks(Source source) {
        List<Check> checks = new ArrayList<>();
        CompanionConfig.Loaded loaded = source.config();
        String file = String.valueOf(loaded.file().getFileName());
        checks.add(switch (loaded.origin()) {
            case FILE -> loaded.warnings().isEmpty() ? Check.pass("Configuration", file + " loaded, every value valid")
                    : Check.warn("Configuration", file + " loaded with " + loaded.warnings().size()
                            + " warning(s), defaults or clamped values in use: " + loaded.warnings().getFirst());
            case CREATED -> loaded.warnings().isEmpty()
                    ? Check.pass("Configuration", "no " + file + " existed; defaults written and in use")
                    : Check.warn("Configuration", "defaults in use, but " + loaded.warnings().getFirst());
            case UNREADABLE -> Check.fail("Configuration", file + " could not be read; defaults in use, file unchanged ("
                    + loaded.warnings().getFirst() + ")");
        });
        CompanionConfig config = loaded.config();
        if (!config.enabled()) {
            checks.add(Check.warn("Companion", "disabled by " + file + "; nothing else is checked"));
            return checks;
        }
        CompanionEndpoint<?> endpoint = source.endpoint();
        if (endpoint == null) {
            checks.add(Check.fail("Companion endpoint", "enabled in the configuration but not initialized"));
        } else {
            checks.add(Check.pass("Companion endpoint", "initialized; " + endpoint.sessionCount() + " active session(s)"));
            checks.add(protocol(endpoint.offer()));
        }
        checks.add(source.incomingChannelRegistered()
                ? Check.pass("Incoming channel", ProtocolLimits.CHANNEL + " receiver registered")
                : Check.fail("Incoming channel", ProtocolLimits.CHANNEL + " receiver not registered"));
        checks.add(source.outgoingChannelRegistered()
                ? Check.pass("Outgoing channel", ProtocolLimits.CHANNEL + " registered")
                : Check.fail("Outgoing channel", ProtocolLimits.CHANNEL + " not registered"));
        if (endpoint != null && providers(endpoint.offer().enabled()).isEmpty()) {
            checks.add(Check.warn("Capabilities", "every provider is disabled by " + file
                    + "; clients can negotiate but get no answers"));
        }
        checks.add(Check.pass("Shulker summary", shulkerState(config, endpoint)));
        checks.addAll(source.platformChecks());
        return checks;
    }

    /**
     * In-memory protocol self-test: the offer includes this library's protocol, and a HELLO and the WELCOME it would
     * get survive the codec. No frame is sent and no session is opened.
     */
    static Check protocol(ServerOffer offer) {
        int version = ProtocolLimits.PROTOCOL_VERSION;
        if (version < offer.minProtocol() || version > offer.maxProtocol()) {
            return Check.fail("Protocol", "offer " + range(offer.minProtocol(), offer.maxProtocol())
                    + " excludes protocol " + version);
        }
        try {
            byte[] hello = Codec.encode(new Message.Hello(version, version), Direction.SERVERBOUND);
            Message decoded = Codec.decode(hello, Direction.SERVERBOUND);
            Message answer = Negotiation.answer((Message.Hello) decoded, offer, 1);
            if (!(answer instanceof Message.Welcome welcome)) {
                return Check.fail("Protocol", "the offer refuses its own protocol: " + answer);
            }
            Message back = Codec.decode(Codec.encode(welcome, Direction.CLIENTBOUND), Direction.CLIENTBOUND);
            if (!welcome.equals(back)) {
                return Check.fail("Protocol", "WELCOME did not survive the codec");
            }
            return Check.pass("Protocol", "protocol " + version + " available; in-memory codec self-test passed");
        } catch (RuntimeException e) {
            return Check.fail("Protocol", "codec self-test failed: " + e);
        }
    }

    /** @param label the command label, for the hint line */
    public static List<String> validate(Source source, String label) {
        List<Check> checks = checks(source);
        List<String> out = new ArrayList<>();
        out.add(source.companionName() + " validation (local, read-only)");
        int pass = 0, warn = 0, fail = 0;
        for (Check check : checks) {
            out.add(check.line());
            switch (check.result()) {
                case PASS -> pass++;
                case WARN -> warn++;
                case FAIL -> fail++;
            }
        }
        out.add("Summary: " + pass + " PASS, " + warn + " WARN, " + fail + " FAIL");
        out.add("Local checks only: no client connection was tested. A working client connection is shown only by "
                + "/" + label + " player <name> for a player using Unified.");
        return out;
    }

    public static List<String> stats(Source source) {
        CompanionEndpoint<?> endpoint = source.endpoint();
        List<String> out = new ArrayList<>();
        if (endpoint == null) {
            out.add(source.companionName() + ": no statistics (companion "
                    + (source.config().config().enabled() ? "not running" : "disabled") + ")");
            return out;
        }
        CompanionEndpoint.Stats s = endpoint.stats();
        out.add(source.companionName() + " statistics since the companion started (counters only)");
        out.add("Active sessions: " + endpoint.sessionCount() + " (HELLO throttle entries: " + endpoint.helloEntries()
                + ")");
        out.add("Queries: " + s.queries() + ", answers: " + s.answered() + ", busy responses: " + s.busy());
        out.add("Frames dropped: " + s.dropped() + ", ignored: " + s.ignored() + ", malformed: " + s.malformed());
        out.add("Provider failures: " + s.providerFailures());
        out.add("Processing time of admitted frames: " + millis(s.processedNanos()) + " ms"
                + (s.queries() > 0 ? " (" + s.processedNanos() / s.queries() / 1_000 + " µs per query on average)"
                        : ""));
        ValidationStep last = endpoint.lastStep();
        out.add("Last query outcome: " + (last == null ? "none yet" : last.name().toLowerCase(java.util.Locale.ROOT)));
        if (SaProfile.ENABLED) out.addAll(List.of(SaProfile.summary().split("\n")));
        return out;
    }

    /**
     * The player's Unified state, from evidence only: a negotiated session, a HELLO handled without a session, the
     * client's own channel announcement, or nothing. Shows no payload, session id or other personal data.
     */
    public static List<String> player(Source source, String name) {
        List<String> out = new ArrayList<>();
        OnlinePlayer player = source.player(name);
        if (player == null) {
            out.add("No online player named " + name);
            return out;
        }
        CompanionEndpoint<?> endpoint = source.endpoint();
        String channel = player.announcedChannel() ? "announced " + ProtocolLimits.CHANNEL
                : "has not announced " + ProtocolLimits.CHANNEL;
        if (endpoint == null) {
            out.add(player.name() + ": no Unified session (companion "
                    + (source.config().config().enabled() ? "not running" : "disabled") + ")");
            out.add("Client channel: " + channel);
            return out;
        }
        CompanionEndpoint.SessionView session = endpoint.session(player.id());
        if (session != null) {
            out.add(player.name() + ": negotiated Unified session");
            out.add("Protocol: " + session.protocol());
            out.add("Granted capabilities: " + capabilities(session.grants()));
            List<String> access = endpoint.accessReport(player.id(), source.shulkerAccessPermission(player.id()),
                    source.shulkerAccessProblem());
            if (access != null) out.addAll(access);
        } else if (endpoint.helloSeen(player.id())) {
            out.add(player.name() + ": no active session, but a HELLO was handled during this connection"
                    + " (negotiation refused, or the session ended by BYE or malformed frames)");
        } else if (player.announcedChannel()) {
            out.add(player.name() + ": pending or unknown; the client announced " + ProtocolLimits.CHANNEL
                    + " but has sent no HELLO (still joining, or its server features are off)");
        } else {
            out.add(player.name() + ": no Unified session; no HELLO received and " + ProtocolLimits.CHANNEL
                    + " not announced (a client without Unified, or with the channel off)");
        }
        out.add("Client channel: " + channel);
        return out;
    }

    /** The provider grants only: SC9.2 extension capabilities are protocol plumbing, not data a player can see. */
    static List<Grant> providers(List<Grant> grants) {
        return grants.stream().filter(g -> !unified.protocol.negotiation.Extensions.isExtension(g.id())).toList();
    }

    static String capabilities(List<Grant> all) {
        List<Grant> grants = providers(all);
        if (grants.isEmpty()) {
            return "none";
        }
        StringBuilder b = new StringBuilder();
        for (Grant g : grants) {
            if (!b.isEmpty()) {
                b.append(", ");
            }
            b.append(g.id()).append(" (schema ").append(g.schema()).append(')');
        }
        return b.toString();
    }

    private static String range(int min, int max) {
        return min == max ? String.valueOf(min) : min + "–" + max;
    }

    private static String registered(boolean registered) {
        return registered ? "registered" : "not registered";
    }

    private static String millis(long nanos) {
        return String.format(java.util.Locale.ROOT, "%.1f", nanos / 1_000_000.0);
    }
}
