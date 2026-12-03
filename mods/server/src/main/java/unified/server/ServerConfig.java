package unified.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import unified.protocol.ProtocolLimits;

/**
 * The companion's own policy file, {@code config/unified-server.json} (Q-SC11), read once at start. Independent of
 * Unified Settings and of every client setting. Invalid values fall back to the default or are clamped into bounds,
 * with one warning each; an unreadable file is left untouched and the defaults apply. The file is written only when it
 * does not exist (atomically), never periodically.
 */
public record ServerConfig(boolean enabled, boolean trialSpawnerCooldown, int requestsPerSecond, int burst,
        int requestsPerTick, int maxTickMicros, boolean logRejections) {
    public static final String FILE_NAME = "unified-server.json";

    static final int MIN_RPS = 1, MAX_RPS = 20;
    static final int MIN_BURST = 1, MAX_BURST = 64;
    static final int MIN_PER_TICK = 1, MAX_PER_TICK = 256;
    static final int MIN_MICROS = 50, MAX_MICROS = 5_000;

    public static ServerConfig defaults() {
        return new ServerConfig(true, true, ProtocolLimits.DEFAULT_REQUESTS_PER_SECOND, ProtocolLimits.DEFAULT_BURST,
                ProtocolLimits.DEFAULT_REQUESTS_PER_TICK, (int) (ProtocolLimits.DEFAULT_NANOS_PER_TICK / 1_000), false);
    }

    /** Reads {@code file}, writing the defaults first when it does not exist. */
    public static ServerConfig load(Path file, Logger logger) {
        if (Files.notExists(file)) {
            ServerConfig defaults = defaults();
            try {
                Files.createDirectories(file.getParent());
                Path temporary = file.resolveSibling(FILE_NAME + ".tmp");
                Files.writeString(temporary, defaults.toJson(), StandardCharsets.UTF_8);
                try {
                    Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                logger.warn("Could not write the default {}: {}", file, e.toString());
            }
            return defaults;
        }
        try {
            List<String> warnings = new ArrayList<>();
            ServerConfig config = parse(Files.readString(file, StandardCharsets.UTF_8), warnings);
            warnings.forEach(w -> logger.warn("{}: {}", file.getFileName(), w));
            return config;
        } catch (IOException | JsonParseException | IllegalStateException e) {
            logger.warn("Could not read {} ({}); using the defaults and leaving the file unchanged", file, e.toString());
            return defaults();
        }
    }

    /** Pure parsing with validation; every problem adds one warning. */
    static ServerConfig parse(String json, List<String> warnings) {
        JsonElement root = JsonParser.parseString(json);
        if (!root.isJsonObject()) {
            throw new IllegalStateException("not a JSON object");
        }
        JsonObject o = root.getAsJsonObject();
        ServerConfig d = defaults();
        unknown(o, Set.of("enabled", "providers", "limits", "diagnostics"), "", warnings);
        JsonObject providers = section(o, "providers", warnings);
        JsonObject limits = section(o, "limits", warnings);
        JsonObject diagnostics = section(o, "diagnostics", warnings);
        unknown(providers, Set.of("trial_spawner_cooldown"), "providers.", warnings);
        unknown(limits, Set.of("requests_per_second", "burst", "requests_per_tick", "max_tick_micros"), "limits.",
                warnings);
        unknown(diagnostics, Set.of("log_rejections"), "diagnostics.", warnings);
        return new ServerConfig(
                bool(o, "enabled", d.enabled(), warnings),
                bool(providers, "trial_spawner_cooldown", d.trialSpawnerCooldown(), warnings),
                integer(limits, "requests_per_second", d.requestsPerSecond(), MIN_RPS, MAX_RPS, warnings),
                integer(limits, "burst", d.burst(), MIN_BURST, MAX_BURST, warnings),
                integer(limits, "requests_per_tick", d.requestsPerTick(), MIN_PER_TICK, MAX_PER_TICK, warnings),
                integer(limits, "max_tick_micros", d.maxTickMicros(), MIN_MICROS, MAX_MICROS, warnings),
                bool(diagnostics, "log_rejections", d.logRejections(), warnings));
    }

    private static JsonObject section(JsonObject o, String key, List<String> warnings) {
        JsonElement e = o.get(key);
        if (e == null) {
            return new JsonObject();
        }
        if (!e.isJsonObject()) {
            warnings.add(key + " is not an object; using its defaults");
            return new JsonObject();
        }
        return e.getAsJsonObject();
    }

    private static void unknown(JsonObject o, Set<String> known, String prefix, List<String> warnings) {
        for (String key : o.keySet()) {
            if (!known.contains(key)) {
                warnings.add("unknown key " + prefix + key + " ignored");
            }
        }
    }

    private static boolean bool(JsonObject o, String key, boolean fallback, List<String> warnings) {
        JsonElement e = o.get(key);
        if (e == null) {
            return fallback;
        }
        if (e instanceof JsonPrimitive p && p.isBoolean()) {
            return p.getAsBoolean();
        }
        warnings.add(key + " is not true or false; using " + fallback);
        return fallback;
    }

    private static int integer(JsonObject o, String key, int fallback, int min, int max, List<String> warnings) {
        JsonElement e = o.get(key);
        if (e == null) {
            return fallback;
        }
        if (!(e instanceof JsonPrimitive p) || !p.isNumber()) {
            warnings.add(key + " is not a number; using " + fallback);
            return fallback;
        }
        double value = p.getAsDouble();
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

    String toJson() {
        return """
                {
                  "enabled": %s,
                  "providers": {
                    "trial_spawner_cooldown": %s
                  },
                  "limits": {
                    "requests_per_second": %d,
                    "burst": %d,
                    "requests_per_tick": %d,
                    "max_tick_micros": %d
                  },
                  "diagnostics": {
                    "log_rejections": %s
                  }
                }
                """.formatted(enabled, trialSpawnerCooldown, requestsPerSecond, burst, requestsPerTick, maxTickMicros,
                logRejections);
    }
}
