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
    ENTITY_OWNER("providers.entity_owner", false, 0, 0),
    ENTITY_OWNER_NAMES("providers.entity_owner_names", false, 0, 0),
    BLOCK_PROGRESS("providers.block_progress", false, 0, 0),
    ENTITY_TIMERS("providers.entity_timers", false, 0, 0),
    SHULKER_ACCESS("providers.shulker_access", false, 0, 0),
    REQUESTS_PER_SECOND("limits.requests_per_second", true, CompanionConfig.MIN_RPS, CompanionConfig.MAX_RPS),
    BURST("limits.burst", true, CompanionConfig.MIN_BURST, CompanionConfig.MAX_BURST),
    REQUESTS_PER_TICK("limits.requests_per_tick", true, CompanionConfig.MIN_PER_TICK, CompanionConfig.MAX_PER_TICK),
    MAX_TICK_MICROS("limits.max_tick_micros", true, CompanionConfig.MIN_MICROS, CompanionConfig.MAX_MICROS),
    /** SA4.1 [Approved 2026-12-20, PO]: Shulker Access's own per-tick time budget, default 1500 µs. */
    SHULKER_ACCESS_TICK_MICROS("limits.shulker_access_tick_micros", true, CompanionConfig.MIN_MICROS,
            CompanionConfig.MAX_MICROS),
    LOG_REJECTIONS("diagnostics.log_rejections", false, 0, 0),
    /** UPD2: the server's own opt-in update check; its result goes to the log and {@code /unified status} only. */
    UPDATES_CHECK("updates.check", false, 0, 0);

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

    /** The schema category (administration specification §1): the section, or {@code unified:general}. */
    public unified.protocol.NamespacedId category() {
        return unified.protocol.NamespacedId.of("unified", section() == null ? "general" : section());
    }

    /** Whether the client shows its own security warning for this key (§5.4 flag {@code SENSITIVE}). */
    public boolean sensitive() {
        return this == SHULKER_SUMMARY;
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
            case SHULKER_ACCESS -> config.shulkerAccess();
            case SHULKER_SUMMARY -> config.shulkerSummary();
            case ENTITY_OWNER -> config.entityOwner();
            case ENTITY_OWNER_NAMES -> config.entityOwnerNames();
            case BLOCK_PROGRESS -> config.blockProgress();
            case ENTITY_TIMERS -> config.entityTimers();
            case REQUESTS_PER_SECOND -> config.requestsPerSecond();
            case BURST -> config.burst();
            case REQUESTS_PER_TICK -> config.requestsPerTick();
            case MAX_TICK_MICROS -> config.maxTickMicros();
            case SHULKER_ACCESS_TICK_MICROS -> config.shulkerAccessTickMicros();
            case LOG_REJECTIONS -> config.logRejections();
            case UPDATES_CHECK -> config.updatesCheck();
        };
    }

    /** {@code config} with this key set to {@code value}, which must already be {@link #parse valid}. */
    public CompanionConfig with(CompanionConfig c, Object value) {
        boolean b = value instanceof Boolean flag && flag;
        int i = value instanceof Integer n ? n : 0;
        boolean enabled = this == ENABLED ? b : c.enabled();
        boolean cooldown = this == TRIAL_SPAWNER_COOLDOWN ? b : c.trialSpawnerCooldown();
        boolean shulker = this == SHULKER_SUMMARY ? b : c.shulkerSummary();
        boolean owner = this == ENTITY_OWNER ? b : c.entityOwner();
        boolean names = this == ENTITY_OWNER_NAMES ? b : c.entityOwnerNames();
        boolean progress = this == BLOCK_PROGRESS ? b : c.blockProgress();
        boolean timers = this == ENTITY_TIMERS ? b : c.entityTimers();
        int rps = this == REQUESTS_PER_SECOND ? i : c.requestsPerSecond();
        int burst = this == BURST ? i : c.burst();
        int perTick = this == REQUESTS_PER_TICK ? i : c.requestsPerTick();
        int micros = this == MAX_TICK_MICROS ? i : c.maxTickMicros();
        int shulkerMicros = this == SHULKER_ACCESS_TICK_MICROS ? i : c.shulkerAccessTickMicros();
        boolean log = this == LOG_REJECTIONS ? b : c.logRejections();
        return new CompanionConfig(enabled, cooldown, shulker, rps, burst, perTick, micros, log, owner, names, progress, timers,
                this == SHULKER_ACCESS ? b : c.shulkerAccess(), shulkerMicros, this == UPDATES_CHECK ? b : c.updatesCheck());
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

    /** The type name shown in command output. */
    String type() {
        return integer ? "integer" : "boolean";
    }
}
