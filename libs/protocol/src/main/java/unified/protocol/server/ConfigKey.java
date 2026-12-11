package unified.protocol.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The companion's configuration keys (SC9.1): the single registry behind {@code /unified config}, live changes, strict
 * validation and completion. Keys, types and bounds are those of {@link CompanionConfig}; adding a key means adding
 * it there and here. Every key applies live (docs/specifications/unified-server-administration-v1.md §1).
 */
public enum ConfigKey {
    ENABLED("enabled", false, 0, 0),
    TRIAL_SPAWNER_COOLDOWN("providers.trial_spawner_cooldown", false, 0, 0),
    SHULKER_SUMMARY("providers.shulker_summary", false, 0, 0),
    REQUESTS_PER_SECOND("limits.requests_per_second", true, CompanionConfig.MIN_RPS, CompanionConfig.MAX_RPS),
    BURST("limits.burst", true, CompanionConfig.MIN_BURST, CompanionConfig.MAX_BURST),
    REQUESTS_PER_TICK("limits.requests_per_tick", true, CompanionConfig.MIN_PER_TICK, CompanionConfig.MAX_PER_TICK),
    MAX_TICK_MICROS("limits.max_tick_micros", true, CompanionConfig.MIN_MICROS, CompanionConfig.MAX_MICROS),
    LOG_REJECTIONS("diagnostics.log_rejections", false, 0, 0);

    private static final ConfigKey[] VALUES = values();

    private final String key;
    private final boolean integer;
    private final int min;
    private final int max;

    ConfigKey(String key, boolean integer, int min, int max) {
        this.key = key;
        this.integer = integer;
        this.min = min;
        this.max = max;
    }

    /** The dotted key as written in the file and typed in commands, e.g. {@code providers.shulker_summary}. */
    public String key() {
        return key;
    }

    /** The JSON section holding the key, or {@code null} for a top-level key. */
    String section() {
        int dot = key.indexOf('.');
        return dot < 0 ? null : key.substring(0, dot);
    }

    /** The key's name inside its section (or the whole key at top level). */
    String leaf() {
        return key.substring(key.indexOf('.') + 1);
    }

    public boolean integer() {
        return integer;
    }

    public int min() {
        return min;
    }

    public int max() {
        return max;
    }

    /** The key with exactly this name (case-sensitive, like the file), or {@code null}. */
    public static ConfigKey byKey(String key) {
        for (ConfigKey k : VALUES) {
            if (k.key.equals(key)) {
                return k;
            }
        }
        return null;
    }

    /** Every key name, in file order, for completion and listings. */
    public static List<String> keys() {
        List<String> keys = new ArrayList<>(VALUES.length);
        for (ConfigKey k : VALUES) {
            keys.add(k.key);
        }
        return keys;
    }

    /** The value of this key in {@code config}: a {@link Boolean} or an {@link Integer}. */
    public Object get(CompanionConfig config) {
        return switch (this) {
            case ENABLED -> config.enabled();
            case TRIAL_SPAWNER_COOLDOWN -> config.trialSpawnerCooldown();
            case SHULKER_SUMMARY -> config.shulkerSummary();
            case REQUESTS_PER_SECOND -> config.requestsPerSecond();
            case BURST -> config.burst();
            case REQUESTS_PER_TICK -> config.requestsPerTick();
            case MAX_TICK_MICROS -> config.maxTickMicros();
            case LOG_REJECTIONS -> config.logRejections();
        };
    }

    /** {@code config} with this key set to {@code value}, which must already be {@link #parse valid}. */
    public CompanionConfig with(CompanionConfig c, Object value) {
        boolean b = value instanceof Boolean flag && flag;
        int i = value instanceof Integer n ? n : 0;
        return switch (this) {
            case ENABLED -> new CompanionConfig(b, c.trialSpawnerCooldown(), c.shulkerSummary(), c.requestsPerSecond(),
                    c.burst(), c.requestsPerTick(), c.maxTickMicros(), c.logRejections());
            case TRIAL_SPAWNER_COOLDOWN -> new CompanionConfig(c.enabled(), b, c.shulkerSummary(),
                    c.requestsPerSecond(), c.burst(), c.requestsPerTick(), c.maxTickMicros(), c.logRejections());
            case SHULKER_SUMMARY -> new CompanionConfig(c.enabled(), c.trialSpawnerCooldown(), b,
                    c.requestsPerSecond(), c.burst(), c.requestsPerTick(), c.maxTickMicros(), c.logRejections());
            case REQUESTS_PER_SECOND -> new CompanionConfig(c.enabled(), c.trialSpawnerCooldown(), c.shulkerSummary(),
                    i, c.burst(), c.requestsPerTick(), c.maxTickMicros(), c.logRejections());
            case BURST -> new CompanionConfig(c.enabled(), c.trialSpawnerCooldown(), c.shulkerSummary(),
                    c.requestsPerSecond(), i, c.requestsPerTick(), c.maxTickMicros(), c.logRejections());
            case REQUESTS_PER_TICK -> new CompanionConfig(c.enabled(), c.trialSpawnerCooldown(), c.shulkerSummary(),
                    c.requestsPerSecond(), c.burst(), i, c.maxTickMicros(), c.logRejections());
            case MAX_TICK_MICROS -> new CompanionConfig(c.enabled(), c.trialSpawnerCooldown(), c.shulkerSummary(),
                    c.requestsPerSecond(), c.burst(), c.requestsPerTick(), i, c.logRejections());
            case LOG_REJECTIONS -> new CompanionConfig(c.enabled(), c.trialSpawnerCooldown(), c.shulkerSummary(),
                    c.requestsPerSecond(), c.burst(), c.requestsPerTick(), c.maxTickMicros(), b);
        };
    }

    /**
     * Strict parsing of a command argument: exactly {@code true} or {@code false} (any case) for a boolean, a plain
     * decimal integer within the bounds for a number. Nothing is clamped or guessed.
     *
     * @throws IllegalArgumentException with a one-line reason when the text is not a valid value
     */
    public Object parse(String text) {
        if (!integer) {
            String t = text.toLowerCase(Locale.ROOT);
            if (t.equals("true") || t.equals("false")) {
                return Boolean.valueOf(t);
            }
            throw new IllegalArgumentException(key + " must be true or false, not " + text);
        }
        if (!text.matches("-?[0-9]{1,10}")) {
            throw new IllegalArgumentException(key + " must be a whole number from " + min + " to " + max + ", not "
                    + text);
        }
        long value = Long.parseLong(text);
        if (value < min || value > max) {
            throw new IllegalArgumentException(key + " must be from " + min + " to " + max + ", not " + text);
        }
        return (int) value;
    }

    /** Completion candidates for a value: the two booleans, or the default and both bounds. */
    public List<String> suggestions() {
        if (!integer) {
            return List.of("true", "false");
        }
        String d = String.valueOf(get(CompanionConfig.defaults()));
        List<String> out = new ArrayList<>(List.of(d));
        for (String bound : List.of(String.valueOf(min), String.valueOf(max))) {
            if (!out.contains(bound)) {
                out.add(bound);
            }
        }
        return out;
    }

    /** {@code boolean} or {@code integer a–b}, for listings. */
    public String describe() {
        return integer ? "integer " + min + "–" + max : "boolean";
    }
}
