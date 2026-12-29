package unified.protocol.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import unified.protocol.ProtocolLimits;

/**
 * A server companion's own policy file (Q-SC11), the same keys and bounds on every platform: Fabric reads
 * {@code config/unified-server.json}, Paper {@code plugins/UnifiedServer/config.json}. Read once at start, independent
 * of Unified Settings and of every client setting. Invalid values fall back to the default or are clamped into
 * bounds, with one warning each; an unreadable file is left untouched and the defaults apply. The file is written
 * only when it does not exist (atomically), never periodically.
 *
 * <p>This library has no JSON parser (JDK only): the adapter passes its platform's parser (Gson on Fabric and Paper),
 * which must turn JSON objects into {@link Map}s, numbers into {@link Number}s and booleans into {@link Boolean}s.
 *
 * <p>{@code providers.shulker_summary} is off by default [Approved 2026-12-11, SC8]: the provider checks the box's own
 * lock, spawn protection, the world border and pending loot, but not third-party protection plugins or mods, so an
 * administrator opts in. It governs remote players only; the owner of an integrated server is always answered.
 *
 * <p>{@code providers.entity_owner} and {@code providers.entity_owner_names} are on by default [Approved 2026-12-13,
 * TI-O1 D3]: the first answers who owns a targeted tamed animal (owner UUID), the second also discloses the owner's
 * name from the server's local cache. Both apply to every player, the integrated server's owner included.
 *
 * <p>{@code providers.block_progress} is on by default [TI-B1, 2026-12-13]: furnace, brewing, beehive, comparator and
 * lectern progress of a targeted block; never items or book text. {@code providers.entity_timers} is on by default
 * [TI-E1, 2026-12-13]: growth, breeding, love, conversion, egg and scute timers and villager restocks.
 */
public record CompanionConfig(boolean enabled, boolean trialSpawnerCooldown, boolean shulkerSummary,
        int requestsPerSecond, int burst,
        int requestsPerTick, int maxTickMicros, boolean logRejections, boolean entityOwner,
        boolean entityOwnerNames, boolean blockProgress, boolean entityTimers, boolean shulkerAccess,
        int shulkerAccessTickMicros, boolean updatesCheck) {
    public static final int MIN_RPS = 1, MAX_RPS = 20;
    public static final int MIN_BURST = 1, MAX_BURST = 64;
    public static final int MIN_PER_TICK = 1, MAX_PER_TICK = 256;
    public static final int MIN_MICROS = 50, MAX_MICROS = 5_000;
    /**
     * {@code limits.shulker_access_tick_micros} [Approved 2026-12-20, PO, SA4.1]: Shulker Access frames are admitted
     * against this budget alone, and {@code limits.max_tick_micros} keeps governing queries and admin requests.
     */
    public static final int DEFAULT_SHULKER_ACCESS_MICROS =
            (int) (ProtocolLimits.DEFAULT_SHULKER_ACCESS_NANOS_PER_TICK / 1_000);

    /** A configuration without the update check (off, its default), as before UPD2. */
    public CompanionConfig(boolean enabled, boolean trialSpawnerCooldown, boolean shulkerSummary, int requestsPerSecond,
            int burst, int requestsPerTick, int maxTickMicros, boolean logRejections, boolean entityOwner,
            boolean entityOwnerNames, boolean blockProgress, boolean entityTimers, boolean shulkerAccess,
            int shulkerAccessTickMicros) {
        this(enabled, trialSpawnerCooldown, shulkerSummary, requestsPerSecond, burst, requestsPerTick, maxTickMicros,
                logRejections, entityOwner, entityOwnerNames, blockProgress, entityTimers, shulkerAccess,
                shulkerAccessTickMicros, false);
    }

    /** A configuration with Shulker Access's own time budget at its default (SA4.1), as before it existed. */
    public CompanionConfig(boolean enabled, boolean trialSpawnerCooldown, boolean shulkerSummary, int requestsPerSecond,
            int burst, int requestsPerTick, int maxTickMicros, boolean logRejections, boolean entityOwner,
            boolean entityOwnerNames, boolean blockProgress, boolean entityTimers, boolean shulkerAccess) {
        this(enabled, trialSpawnerCooldown, shulkerSummary, requestsPerSecond, burst, requestsPerTick, maxTickMicros,
                logRejections, entityOwner, entityOwnerNames, blockProgress, entityTimers, shulkerAccess,
                DEFAULT_SHULKER_ACCESS_MICROS);
    }

    /** SA3 mutations default off, including for all older constructors and files. */
    public CompanionConfig(boolean enabled, boolean trialSpawnerCooldown, boolean shulkerSummary, int requestsPerSecond,
            int burst, int requestsPerTick, int maxTickMicros, boolean logRejections, boolean entityOwner,
            boolean entityOwnerNames, boolean blockProgress, boolean entityTimers) {
        this(enabled, trialSpawnerCooldown, shulkerSummary, requestsPerSecond, burst, requestsPerTick, maxTickMicros,
                logRejections, entityOwner, entityOwnerNames, blockProgress, entityTimers, false);
    }

    /** A configuration with entity timers at their default (on), as before TI-E1. */
    public CompanionConfig(boolean enabled, boolean trialSpawnerCooldown, boolean shulkerSummary, int requestsPerSecond,
            int burst, int requestsPerTick, int maxTickMicros, boolean logRejections, boolean entityOwner,
            boolean entityOwnerNames, boolean blockProgress) {
        this(enabled, trialSpawnerCooldown, shulkerSummary, requestsPerSecond, burst, requestsPerTick, maxTickMicros,
                logRejections, entityOwner, entityOwnerNames, blockProgress, true);
    }

    /** A configuration with block progress at its default (on), as before TI-B1. */
    public CompanionConfig(boolean enabled, boolean trialSpawnerCooldown, boolean shulkerSummary, int requestsPerSecond,
            int burst, int requestsPerTick, int maxTickMicros, boolean logRejections, boolean entityOwner,
            boolean entityOwnerNames) {
        this(enabled, trialSpawnerCooldown, shulkerSummary, requestsPerSecond, burst, requestsPerTick, maxTickMicros,
                logRejections, entityOwner, entityOwnerNames, true, true);
    }

    /** A configuration with the entity owner provider and names at their defaults (on), as before TI-O1. */
    public CompanionConfig(boolean enabled, boolean trialSpawnerCooldown, boolean shulkerSummary, int requestsPerSecond,
            int burst, int requestsPerTick, int maxTickMicros, boolean logRejections) {
        this(enabled, trialSpawnerCooldown, shulkerSummary, requestsPerSecond, burst, requestsPerTick, maxTickMicros,
                logRejections, true, true, true);
    }

    public static CompanionConfig defaults() {
        return new CompanionConfig(true, true, false, ProtocolLimits.DEFAULT_REQUESTS_PER_SECOND, ProtocolLimits.DEFAULT_BURST,
                ProtocolLimits.DEFAULT_REQUESTS_PER_TICK, (int) (ProtocolLimits.DEFAULT_NANOS_PER_TICK / 1_000), false,
                true, true, true, true);
    }

    /** Where the configuration in use came from, for startup logs and {@code /unified validate} (SC7). */
    public enum Origin {
        /** Read from the existing file; {@link Loaded#warnings} lists any value that fell back or was clamped. */
        FILE,
        /** The file did not exist; the defaults were written to it (or could not be: see the warnings). */
        CREATED,
        /** The file exists but could not be read or parsed; the defaults apply and the file was left unchanged. */
        UNREADABLE
    }

    /** The configuration in use, where it came from and every warning its loading produced. */
    public record Loaded(Path file, CompanionConfig config, Origin origin, List<String> warnings) {
        public Loaded {
            warnings = List.copyOf(warnings);
        }
    }

    /**
     * Reads {@code file}, writing the defaults first when it does not exist.
     *
     * @param parser the platform's JSON parser (see the class comment); may throw any runtime exception
     * @param warn receives one complete line per problem
     */
    public static CompanionConfig load(Path file, Function<String, Object> parser, Consumer<String> warn) {
        Loaded loaded = loadReport(file, parser);
        loaded.warnings().forEach(warn);
        return loaded.config();
    }

    /** Like {@link #load}, keeping the origin and the warnings (one complete line each) for diagnostics. */
    public static Loaded loadReport(Path file, Function<String, Object> parser) {
        List<String> warnings = new ArrayList<>();
        if (Files.notExists(file)) {
            CompanionConfig defaults = defaults();
            try {
                Files.createDirectories(file.getParent());
                Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
                Files.writeString(temporary, defaults.toJson(), StandardCharsets.UTF_8);
                try {
                    Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                warnings.add("Could not write the default " + file + ": " + e);
            }
            return new Loaded(file, defaults, Origin.CREATED, warnings);
        }
        try {
            List<String> problems = new ArrayList<>();
            CompanionConfig config = parse(parser.apply(Files.readString(file, StandardCharsets.UTF_8)), problems);
            problems.forEach(w -> warnings.add(file.getFileName() + ": " + w));
            return new Loaded(file, config, Origin.FILE, warnings);
        } catch (IOException | RuntimeException e) {
            warnings.add("Could not read " + file + " (" + e + "); using the defaults and leaving the file unchanged");
            return new Loaded(file, defaults(), Origin.UNREADABLE, warnings);
        }
    }

    /**
     * The strict reading of a parsed tree for live changes (SC9.1): {@code problems} lists every value that the lenient
     * {@link #parse} would replace or clamp; {@code unknownKeys} the keys it ignores, which a live change keeps in the
     * file untouched. {@code config} is meaningful only when {@code problems} is empty.
     */
    public record Strict(CompanionConfig config, List<String> problems, List<String> unknownKeys) {
        public Strict {
            problems = List.copyOf(problems);
            unknownKeys = List.copyOf(unknownKeys);
        }
    }

    /** Strict validation of a parsed tree; throws when the root is not an object. */
    public static Strict parseStrict(Object root) {
        List<String> warnings = new ArrayList<>();
        CompanionConfig config = parse(root, warnings);
        List<String> problems = new ArrayList<>(), unknown = new ArrayList<>();
        for (String w : warnings) {
            if (w.startsWith(UNKNOWN_PREFIX)) {
                unknown.add(w.substring(UNKNOWN_PREFIX.length(), w.length() - UNKNOWN_SUFFIX.length()));
            } else {
                problems.add(w);
            }
        }
        return new Strict(config, problems, unknown);
    }

    private static final String UNKNOWN_PREFIX = "unknown key ";
    private static final String UNKNOWN_SUFFIX = " ignored";

    /** Validation of a parsed tree; every problem adds one warning. Throws when the root is not an object. */
    public static CompanionConfig parse(Object root, List<String> warnings) {
        if (!(root instanceof Map<?, ?> o)) {
            throw new IllegalStateException("not a JSON object");
        }
        CompanionConfig d = defaults();
        unknown(o, Set.of("enabled", "providers", "limits", "diagnostics", "updates"), "", warnings);
        Map<?, ?> providers = section(o, "providers", warnings);
        Map<?, ?> limits = section(o, "limits", warnings);
        Map<?, ?> diagnostics = section(o, "diagnostics", warnings);
        Map<?, ?> updates = section(o, "updates", warnings);
        unknown(providers, Set.of("trial_spawner_cooldown", "shulker_summary", "entity_owner", "entity_owner_names",
                "block_progress", "entity_timers", "shulker_access"),
                "providers.", warnings);
        unknown(limits, Set.of("requests_per_second", "burst", "requests_per_tick", "max_tick_micros",
                "shulker_access_tick_micros"), "limits.", warnings);
        unknown(diagnostics, Set.of("log_rejections"), "diagnostics.", warnings);
        unknown(updates, Set.of("check"), "updates.", warnings);
        return new CompanionConfig(
                bool(o, "enabled", d.enabled(), warnings),
                bool(providers, "trial_spawner_cooldown", d.trialSpawnerCooldown(), warnings),
                bool(providers, "shulker_summary", d.shulkerSummary(), warnings),
                integer(limits, "requests_per_second", d.requestsPerSecond(), MIN_RPS, MAX_RPS, warnings),
                integer(limits, "burst", d.burst(), MIN_BURST, MAX_BURST, warnings),
                integer(limits, "requests_per_tick", d.requestsPerTick(), MIN_PER_TICK, MAX_PER_TICK, warnings),
                integer(limits, "max_tick_micros", d.maxTickMicros(), MIN_MICROS, MAX_MICROS, warnings),
                bool(diagnostics, "log_rejections", d.logRejections(), warnings),
                bool(providers, "entity_owner", d.entityOwner(), warnings),
                bool(providers, "entity_owner_names", d.entityOwnerNames(), warnings),
                bool(providers, "block_progress", d.blockProgress(), warnings),
                bool(providers, "entity_timers", d.entityTimers(), warnings),
                bool(providers, "shulker_access", d.shulkerAccess(), warnings),
                integer(limits, "shulker_access_tick_micros", d.shulkerAccessTickMicros(), MIN_MICROS, MAX_MICROS,
                        warnings),
                bool(updates, "check", d.updatesCheck(), warnings));
    }

    private static Map<?, ?> section(Map<?, ?> o, String key, List<String> warnings) {
        Object e = o.get(key);
        if (e == null) {
            return Map.of();
        }
        if (!(e instanceof Map<?, ?> map)) {
            warnings.add(key + " is not an object; using its defaults");
            return Map.of();
        }
        return map;
    }

    private static void unknown(Map<?, ?> o, Set<String> known, String prefix, List<String> warnings) {
        for (Object key : o.keySet()) {
            if (!known.contains(String.valueOf(key))) {
                warnings.add(UNKNOWN_PREFIX + prefix + key + UNKNOWN_SUFFIX);
            }
        }
    }

    private static boolean bool(Map<?, ?> o, String key, boolean fallback, List<String> warnings) {
        Object e = o.get(key);
        if (e == null) {
            return fallback;
        }
        if (e instanceof Boolean b) {
            return b;
        }
        warnings.add(key + " is not true or false; using " + fallback);
        return fallback;
    }

    private static int integer(Map<?, ?> o, String key, int fallback, int min, int max, List<String> warnings) {
        Object e = o.get(key);
        if (e == null) {
            return fallback;
        }
        if (!(e instanceof Number n)) {
            warnings.add(key + " is not a number; using " + fallback);
            return fallback;
        }
        double value = n.doubleValue();
        if (value != Math.rint(value)) {
            warnings.add(key + " is not a whole number; using " + fallback);
            return fallback;
        }
        if (value < min || value > max) {
            int clamped = (int) Math.max(min, Math.min(max, value));
            warnings.add(key + " must be between " + min + " and " + max + "; using " + clamped);
            return clamped;
        }
        return (int) value;
    }

    /** This configuration with the Shulker summary provider on or off (an integrated server's host, SC8). */
    public CompanionConfig withShulkerSummary(boolean on) {
        return new CompanionConfig(enabled, trialSpawnerCooldown, on, requestsPerSecond, burst, requestsPerTick,
                maxTickMicros, logRejections, entityOwner, entityOwnerNames, blockProgress, entityTimers, shulkerAccess,
                shulkerAccessTickMicros, updatesCheck);
    }

    /** This configuration with the trial spawner provider on or off (a server whose API cannot answer it). */
    public CompanionConfig withTrialSpawnerCooldown(boolean on) {
        return new CompanionConfig(enabled, on, shulkerSummary, requestsPerSecond, burst, requestsPerTick,
                maxTickMicros, logRejections, entityOwner, entityOwnerNames, blockProgress, entityTimers, shulkerAccess,
                shulkerAccessTickMicros, updatesCheck);
    }

    public String toJson() {
        return """
                {
                  "enabled": %s,
                  "providers": {
                    "trial_spawner_cooldown": %s,
                    "shulker_summary": %s,
                    "entity_owner": %s,
                    "entity_owner_names": %s,
                    "block_progress": %s,
                    "entity_timers": %s,
                    "shulker_access": %s
                  },
                  "limits": {
                    "requests_per_second": %d,
                    "burst": %d,
                    "requests_per_tick": %d,
                    "max_tick_micros": %d,
                    "shulker_access_tick_micros": %d
                  },
                  "diagnostics": {
                    "log_rejections": %s
                  },
                  "updates": {
                    "check": %s
                  }
                }
                """.formatted(enabled, trialSpawnerCooldown, shulkerSummary, entityOwner, entityOwnerNames, blockProgress, entityTimers, shulkerAccess, requestsPerSecond, burst, requestsPerTick, maxTickMicros,
                shulkerAccessTickMicros, logRejections, updatesCheck);
    }
}
