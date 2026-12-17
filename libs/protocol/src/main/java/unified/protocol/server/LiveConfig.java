package unified.protocol.server;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The running configuration of a server companion and its live changes (SC9.1, Q-SC16): {@code /unified config set}
 * and {@code /unified reload}. One code path, in the order of docs/specifications/unified-server-administration-v1.md
 * §2.2: strict validation (nothing clamped), atomic persistence with a backup, application on the server thread
 * through the adapter's {@link Applier}, rollback of the file and the configuration if application fails, and one
 * audit line per applied change (Q-SC20). Start-up loading stays lenient ({@link CompanionConfig#loadReport}).
 *
 * <p>Server thread only: both platforms run commands there, between the frames the endpoint handles, so a change
 * never interleaves with a query. No locks.
 */
public final class LiveConfig {
    /** What the adapter does with a new configuration: swap the endpoint's snapshot, (un)register the channel… */
    @FunctionalInterface
    public interface Applier {
        /**
         * Applies {@code next}; {@code previous} is what ran before. Throwing makes the change roll back, after which
         * this is called again with the arguments swapped to restore the previous state.
         */
        void apply(CompanionConfig previous, CompanionConfig next);
    }

    /** Where log lines go (the platform logger). */
    public interface Log {
        void info(String line);

        void warn(String line);
    }

    /** Who asked: a player (name and id) or the console, and through what. */
    public record Actor(String name, UUID id, String via) {
        public Actor {
            Objects.requireNonNull(name);
            Objects.requireNonNull(via);
        }

        public static Actor console() {
            return new Actor("console", null, "console");
        }

        public static Actor player(String name, UUID id) {
            return new Actor(name, id, "command");
        }

        String describe() {
            return id == null ? name + " via " + via : name + " (" + id + ") via " + via;
        }
    }

    public enum Status {
        /** Applied; the revision increased. */
        OK,
        /** Nothing to change; no write, no new revision. */
        UNCHANGED,
        /** The key is not in the {@link ConfigKey} registry. */
        UNKNOWN_KEY,
        /** A value, or the file (reload), failed strict validation; nothing changed. */
        INVALID,
        /** Writing or applying failed; the previous file and configuration are in place. */
        FAILED
    }

    /** The result and the lines to show the caller. */
    public record Outcome(Status status, long revision, List<String> lines) {
        public Outcome {
            lines = List.copyOf(lines);
        }

        public boolean success() {
            return status == Status.OK || status == Status.UNCHANGED;
        }
    }

    /** One applied value change. */
    public record Change(ConfigKey key, Object from, Object to) {
        String line() {
            return key.key() + ": " + from + " -> " + to;
        }
    }

    private final ConfigFile file;
    private final Applier applier;
    private final Log log;
    private CompanionConfig.Loaded loaded;
    private long revision = 1;

    public LiveConfig(CompanionConfig.Loaded loaded, ConfigFile file, Applier applier, Log log) {
        this.loaded = loaded;
        this.file = file;
        this.applier = applier;
        this.log = log;
    }

    /** The configuration in use and how it was obtained (diagnostics); a live change reports itself as the file. */
    public CompanionConfig.Loaded loaded() {
        return loaded;
    }

    public CompanionConfig config() {
        return loaded.config();
    }

    /** Starts at 1 when the server companion loads; increases by one with every applied change. */
    public long revision() {
        return revision;
    }

    /** {@code /unified config set <key> <value>}. */
    public Outcome set(Actor actor, String keyName, String valueText) {
        ConfigKey key = ConfigKey.byKey(keyName);
        if (key == null) {
            return refused(Status.UNKNOWN_KEY, "Unknown key " + keyName + "; known keys: "
                    + String.join(", ", ConfigKey.keys()));
        }
        Object value;
        try {
            value = key.parse(valueText);
        } catch (IllegalArgumentException e) {
            return refused(Status.INVALID, e.getMessage());
        }
        CompanionConfig previous = loaded.config();
        if (key.get(previous).equals(value)) {
            return new Outcome(Status.UNCHANGED, revision, List.of("Configuration unchanged (revision " + revision + ")",
                    key.key() + " = " + value));
        }
        String before;
        Map<String, Object> tree;
        try {
            before = file.readText();
            if (before == null) {
                tree = file.tree(previous.toJson());
            } else {
                tree = file.tree(before);
            }
            ConfigFile.set(tree, key, value);
        } catch (IOException | RuntimeException e) {
            return refused(Status.FAILED, "Cannot edit " + file.path().getFileName() + " (" + e.getMessage()
                    + "); fix the file by hand, then use reload. Nothing changed");
        }
        return commit(actor, before, ConfigFile.toJson(tree), key.with(previous, value),
                List.of(new Change(key, key.get(previous), value)));
    }

    /** {@code /unified reload}: the file, validated strictly; an invalid file changes nothing. */
    public Outcome reload(Actor actor) {
        String text;
        try {
            text = file.readText();
        } catch (IOException e) {
            return refused(Status.FAILED, "Cannot read " + file.path().getFileName() + " (" + e + "); nothing changed");
        }
        if (text == null) {
            return refused(Status.INVALID, file.path().getFileName() + " does not exist; nothing changed (the running "
                    + "configuration is kept; use config set to write one)");
        }
        CompanionConfig.Strict strict;
        try {
            strict = CompanionConfig.parseStrict(file.tree(text));
        } catch (RuntimeException e) {
            return refused(Status.INVALID, file.path().getFileName() + " is not valid JSON (" + e.getMessage()
                    + "); nothing changed");
        }
        if (!strict.problems().isEmpty()) {
            List<String> lines = new ArrayList<>();
            lines.add(file.path().getFileName() + " has " + strict.problems().size() + " invalid value(s); nothing "
                    + "changed:");
            strict.problems().forEach(p -> lines.add("  " + p));
            log.warn("Unified Server configuration reload refused for " + actor.describe() + ": "
                    + String.join("; ", strict.problems()));
            return new Outcome(Status.INVALID, revision, lines);
        }
        CompanionConfig previous = loaded.config();
        List<Change> changes = changes(previous, strict.config());
        List<String> notes = new ArrayList<>();
        strict.unknownKeys().forEach(k -> notes.add("Kept " + k + " (not used by this version)"));
        if (changes.isEmpty()) {
            loaded = new CompanionConfig.Loaded(file.path(), previous, CompanionConfig.Origin.FILE, List.of());
            List<String> lines = new ArrayList<>(List.of("Reloaded config (revision " + revision + ")", "No changes"));
            lines.addAll(notes);
            return new Outcome(Status.UNCHANGED, revision, lines);
        }
        Outcome outcome = commit(actor, null, null, strict.config(), changes);
        List<String> lines = new ArrayList<>(outcome.lines());
        lines.addAll(notes);
        return new Outcome(outcome.status(), outcome.revision(), lines);
    }

    static List<Change> changes(CompanionConfig from, CompanionConfig to) {
        List<Change> changes = new ArrayList<>();
        for (ConfigKey key : ConfigKey.values()) {
            if (!key.get(from).equals(key.get(to))) {
                changes.add(new Change(key, key.get(from), key.get(to)));
            }
        }
        return changes;
    }

    /**
     * Persists (when {@code newText} is given) and applies {@code next}; rolls both back if application fails.
     *
     * @param before the file's text before the write, {@code null} when it did not exist or nothing is written
     */
    private Outcome commit(Actor actor, String before, String newText, CompanionConfig next, List<Change> changes) {
        CompanionConfig previous = loaded.config();
        boolean existed = before != null;
        if (newText != null) {
            try {
                file.write(newText);
            } catch (IOException | RuntimeException e) {
                log.warn("Unified Server configuration change by " + actor.describe() + " not saved: " + e);
                return refused(Status.FAILED, "Could not save " + file.path().getFileName() + " (" + e
                        + "); nothing changed");
            }
        }
        try {
            applier.apply(previous, next);
        } catch (RuntimeException e) {
            String restored = rollback(previous, next, newText != null, existed, before);
            log.warn("Unified Server configuration change by " + actor.describe() + " could not be applied (" + e
                    + "); rolled back" + restored);
            return refused(Status.FAILED, "Could not apply the change (" + e + "); the previous configuration is "
                    + "back in place" + restored);
        }
        revision++;
        loaded = new CompanionConfig.Loaded(file.path(), next, CompanionConfig.Origin.FILE, List.of());
        String action = newText == null ? "Reloaded config" : "Config updated";
        List<String> lines = new ArrayList<>(List.of(action + " (revision " + revision + ")"));
        for (Change change : changes) {
            log.info("Unified Server configuration revision " + revision + ": " + change.key().key() + " "
                    + change.from() + " -> " + change.to() + " by " + actor.describe());
            lines.add(change.line());
        }
        lines.addAll(effects(previous, next));
        return new Outcome(Status.OK, revision, lines);
    }

    private String rollback(CompanionConfig previous, CompanionConfig next, boolean written, boolean existed,
            String before) {
        try {
            applier.apply(next, previous);
        } catch (RuntimeException e) {
            log.warn("Unified Server could not restore the previous configuration in memory: " + e);
        }
        if (!written) {
            return "";
        }
        try {
            if (existed) {
                file.write(before);
            } else {
                file.write(previous.toJson());
            }
            return "";
        } catch (IOException | RuntimeException e) {
            return "; restoring " + file.path().getFileName() + " failed (" + e + "), its previous content is in "
                    + file.backup().getFileName();
        }
    }

    /** What the change means for connected players, stated without claiming more than V1 does. */
    static List<String> effects(CompanionConfig previous, CompanionConfig next) {
        List<String> lines = new ArrayList<>();
        if (previous.enabled() != next.enabled()) {
            lines.add(next.enabled()
                    ? "Companion enabled. Connected players must reconnect."
                    : "Companion disabled. All sessions ended (BYE).");
            if (!next.enabled()) {
                lines.add("Reconnect after re-enabling the companion.");
            }
            return lines;
        }
        if (!next.enabled()) {
            return lines;
        }
        if (previous.shulkerAccess() != next.shulkerAccess()) {
            lines.add(next.shulkerAccess() ? "Shulker Access enabled for authorized Fabric players on qualified storage."
                    : "Shulker Access disabled. Outstanding access is revoked.");
        }
        if (enabledProvider(previous.trialSpawnerCooldown(), next.trialSpawnerCooldown())
                || enabledProvider(previous.shulkerSummary(), next.shulkerSummary())
                || enabledProvider(previous.entityOwner(), next.entityOwner())
                || enabledProvider(previous.blockProgress(), next.blockProgress())
                || enabledProvider(previous.entityTimers(), next.entityTimers())) {
            lines.add("Reconnect to use newly enabled providers.");
        }
        if (enabledProvider(previous.shulkerSummary(), next.shulkerSummary())) {
            lines.add("Shulker Summary uses vanilla reach and access rules.");
            lines.add("Third-party protection mods and plugins are not checked.");
        }
        if (previous.trialSpawnerCooldown() && !next.trialSpawnerCooldown()
                || previous.shulkerSummary() && !next.shulkerSummary()
                || previous.entityOwner() && !next.entityOwner()
                || previous.blockProgress() && !next.blockProgress()
                || previous.entityTimers() && !next.entityTimers()) {
            lines.add("Disabled providers answer UNSUPPORTED on the next query.");
        }
        if (previous.entityOwnerNames() != next.entityOwnerNames()) {
            lines.add(next.entityOwnerNames()
                    ? "Owner names are disclosed from the next query."
                    : "Owner names are withheld from the next query; owners stay anonymous.");
        }
        if (previous.requestsPerSecond() != next.requestsPerSecond() || previous.burst() != next.burst()) {
            lines.add("Player limits apply to all sessions now.");
            lines.add("Connected clients keep their negotiated pacing.");
            lines.add("Requests above the new limits receive BUSY.");
        }
        return lines;
    }

    private static boolean enabledProvider(boolean before, boolean after) {
        return !before && after;
    }

    private Outcome refused(Status status, String line) {
        return new Outcome(status, revision, List.of(line));
    }
}
