package unified.settings.transfer;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Import and export of the client's configuration (docs/specifications/unified-config-bundle-v1.md). It moves whole
 * files between their owners' places and a bundle and never interprets a setting: each owner validates and migrates
 * its own file when it loads. A confirmed import waits as one file until {@link #applyPending} runs at the next start,
 * before any owner reads its configuration. Not thread-safe: client thread only.
 */
public final class ConfigTransfer {
    public static final String SUFFIX = ".unified.zip";
    /** Unified Settings' own preferences, the only owner whose values this class knows by name. */
    public static final String SETTINGS_ID = "unified_settings";
    /** Never imported: a file must not turn on network access (specification §3). */
    private static final Set<String> NOT_IMPORTED = Set.of("update_checks", "update_channel");
    private static final String EXPERIMENTAL = "experimental_features_enabled";
    private static final int MAX_LISTED = 50;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
            .withZone(ZoneOffset.UTC);
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_settings");

    /** The running client, written into bundles for display. */
    public record Environment(String client, String minecraft, String loader) {
    }

    /** @param unreadable the parts left out because their file is not valid JSON */
    public record Export(Path file, List<ConfigPart> unreadable) {
    }

    public enum PartState { NOT_INCLUDED, NEWER_SCHEMA, UNCHANGED, CHANGED }

    /**
     * What importing one part would do.
     *
     * @param features the ids of the features with a different value, known to this client or not
     */
    public record PartPreview(ConfigPart part, PartState state, int values, Set<String> features,
            boolean olderSchema, boolean enablesExperimental) {
        public boolean importable() {
            return state == PartState.CHANGED || state == PartState.UNCHANGED;
        }
    }

    public record Preview(ConfigBundle bundle, List<PartPreview> parts) {
    }

    /**
     * What the last start did.
     *
     * @param backup the name of the bundle that undoes the import
     * @param keys the key bindings still to be set once the client has started
     */
    public record Applied(boolean success, List<ConfigPart> parts, String backup, Map<String, String> keys) {
    }

    private final Path configDir;
    private final List<ConfigPart> parts;
    private final Environment environment;
    private final Clock clock;

    public ConfigTransfer(Path configDir, List<ConfigPart> parts, Environment environment, Clock clock) {
        for (ConfigPart part : parts) {
            if (!ConfigBundle.ENTRIES.contains(part.entry())) {
                throw new IllegalArgumentException("not a bundle entry: " + part.entry());
            }
        }
        this.configDir = configDir;
        this.parts = List.copyOf(parts);
        this.environment = environment;
        this.clock = clock;
    }

    /** Where exports are written and the screen looks for bundles. */
    public Path folder() {
        return configDir.resolve(SETTINGS_ID).resolve("bundles");
    }

    private Path pendingFile() {
        return configDir.resolve(SETTINGS_ID).resolve("pending-import" + SUFFIX);
    }

    /** Beside the pending import: the key bindings before it, and the backup's name once it is made. */
    private Path pendingNotes() {
        return configDir.resolve(SETTINGS_ID).resolve("pending-import.json");
    }

    /** The bundles in {@link #folder()}, newest first. */
    public List<Path> bundles() {
        try (Stream<Path> files = Files.list(folder())) {
            return files.filter(file -> file.getFileName().toString().endsWith(SUFFIX)
                            && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                    .sorted(Comparator.comparingLong(ConfigTransfer::modified).reversed()
                            .thenComparing(Comparator.reverseOrder()))
                    .limit(MAX_LISTED).toList();
        } catch (IOException e) {
            return List.of(); // no folder yet
        }
    }

    private static long modified(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    /** Writes the files on disk and {@code keys} to a new bundle in {@link #folder()}. */
    public Export export(Map<String, String> keys) throws IOException {
        return export("unified-config-" + environment.minecraft() + "-", keys);
    }

    private Export export(String prefix, Map<String, String> keys) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        List<ConfigPart> unreadable = new ArrayList<>();
        for (ConfigPart part : parts) {
            byte[] content = current(part);
            JsonObject document = content == null ? null : StrictJson.object(content);
            if (content == null) {
                // Nothing was ever changed: an empty document of this schema, so that importing restores the defaults.
                JsonObject defaults = new JsonObject();
                defaults.addProperty("schemaVersion", part.schemaVersion());
                files.put(part.entry(), ConfigBundle.json(defaults));
            } else if (document == null || StrictJson.schema(document) == null
                    || content.length > ConfigBundle.MAX_ENTRY) {
                unreadable.add(part);
            } else {
                files.put(part.entry(), content);
            }
        }
        byte[] bundle = new ConfigBundle(new ConfigBundle.Origin(
                clock.instant().truncatedTo(ChronoUnit.SECONDS).toString(), environment.client(),
                environment.minecraft(), environment.loader()), files, keys).write();
        Path file = free(prefix + TIME.format(clock.instant()), SUFFIX);
        replace(file, bundle);
        return new Export(file, List.copyOf(unreadable));
    }

    /** The owner's file, or null when it does not exist. */
    private byte @Nullable [] current(ConfigPart part) throws IOException {
        Path file = configDir.resolve(part.entry());
        return Files.exists(file) ? Files.readAllBytes(file) : null;
    }

    private Path free(String name, String suffix) throws IOException {
        for (int i = 1; i <= 100; i++) {
            Path file = folder().resolve(name + (i == 1 ? "" : "-" + i) + suffix);
            if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                return file;
            }
        }
        throw new IOException("no free name for " + name);
    }

    /** Reads {@code file} and says what importing it would do; changes nothing. */
    public Preview preview(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new BundleException(BundleException.Reason.NOT_A_BUNDLE, "not a regular file");
        }
        ConfigBundle bundle;
        try (InputStream in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            bundle = ConfigBundle.read(in.readNBytes(ConfigBundle.MAX_ARCHIVE + 1));
        }
        List<PartPreview> previews = new ArrayList<>();
        for (ConfigPart part : parts) {
            previews.add(preview(part, bundle.files().get(part.entry())));
        }
        return new Preview(bundle, List.copyOf(previews));
    }

    private PartPreview preview(ConfigPart part, byte @Nullable [] incoming) throws IOException {
        if (incoming == null) {
            return new PartPreview(part, PartState.NOT_INCLUDED, 0, Set.of(), false, false);
        }
        JsonObject next = StrictJson.object(incoming);
        int schema = StrictJson.schema(next);
        if (schema > part.schemaVersion()) {
            return new PartPreview(part, PartState.NEWER_SCHEMA, 0, Set.of(), false, false);
        }
        byte[] now = current(part);
        JsonObject before = now == null ? null : StrictJson.object(now);
        Map<String, JsonElement> old = values(part, before == null ? new JsonObject() : before);
        Map<String, JsonElement> wanted = values(part, next);
        Set<String> paths = new TreeSet<>(old.keySet());
        paths.addAll(wanted.keySet());
        paths.removeIf(path -> wanted.containsKey(path) && wanted.get(path).equals(old.get(path)));
        Set<String> features = new TreeSet<>();
        for (String path : paths) {
            String[] steps = path.split("\n", 3);
            if (steps[0].equals("features") && steps.length > 1) {
                features.add(steps[1]);
            }
        }
        boolean experimental = part.id().equals(SETTINGS_ID) && isTrue(next.get(EXPERIMENTAL))
                && (before == null || !isTrue(before.get(EXPERIMENTAL)));
        return new PartPreview(part, paths.isEmpty() ? PartState.UNCHANGED : PartState.CHANGED, paths.size(),
                java.util.Collections.unmodifiableSet(features), schema < part.schemaVersion(), experimental);
    }

    private static boolean isTrue(@Nullable JsonElement element) {
        return element instanceof JsonPrimitive p && p.isBoolean() && p.getAsBoolean();
    }

    /** Every value below the document's objects, by its path; without the schema and what is never imported. */
    private static Map<String, JsonElement> values(ConfigPart part, JsonObject document) {
        Map<String, JsonElement> values = new TreeMap<>();
        for (Map.Entry<String, JsonElement> entry : document.entrySet()) {
            if (!entry.getKey().equals("schemaVersion")
                    && !(part.id().equals(SETTINGS_ID) && NOT_IMPORTED.contains(entry.getKey()))) {
                collect(entry.getKey(), entry.getValue(), values);
            }
        }
        return values;
    }

    private static void collect(String path, JsonElement element, Map<String, JsonElement> values) {
        if (element instanceof JsonObject object) {
            object.entrySet().forEach(entry -> collect(path + "\n" + entry.getKey(), entry.getValue(), values));
        } else {
            values.put(path, element);
        }
    }

    /**
     * Stores the chosen parts for the next start, replacing an import that was already waiting.
     *
     * @param keys the key bindings to set, already limited to those this client can set
     * @param currentKeys the present key bindings, for the backup
     */
    public void stage(Preview preview, Set<String> chosen, Map<String, String> keys, Map<String, String> currentKeys)
            throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        for (PartPreview part : preview.parts()) {
            if (part.importable() && chosen.contains(part.part().id())) {
                files.put(part.part().entry(), preview.bundle().files().get(part.part().entry()));
            }
        }
        if (files.isEmpty() && keys.isEmpty()) {
            throw new IOException("nothing chosen");
        }
        cancelPending();
        JsonObject notes = new JsonObject();
        JsonObject bindings = new JsonObject();
        currentKeys.forEach(bindings::addProperty);
        notes.add("bindings", bindings);
        replace(pendingNotes(), ConfigBundle.json(notes));
        // Last, and in one move: the import waits only when this file is there, complete.
        replace(pendingFile(), new ConfigBundle(preview.bundle().origin(), files, keys).write());
    }

    public boolean isPending() {
        return Files.exists(pendingFile(), LinkOption.NOFOLLOW_LINKS);
    }

    /** Forgets a waiting import; nothing else changes. */
    public void cancelPending() throws IOException {
        Files.deleteIfExists(pendingFile());
        Files.deleteIfExists(pendingNotes());
    }

    /**
     * Applies a waiting import; called once at the start, before any owner reads its file. Null when none waits.
     * After a failure every file is as it was and the import no longer waits, so it cannot fail again at every start.
     */
    public @Nullable Applied applyPending() {
        if (!isPending()) {
            return null;
        }
        String backup = "";
        List<ConfigPart> applied = new ArrayList<>();
        try {
            Preview preview = preview(pendingFile());
            JsonObject notes = notes();
            backup = StrictJson.string(notes.get("backup"));
            if (backup == null) {
                backup = backup(notes);
                notes.addProperty("backup", backup);
                replace(pendingNotes(), ConfigBundle.json(notes));
            }
            Map<ConfigPart, byte[]> next = new LinkedHashMap<>();
            for (PartPreview part : preview.parts()) {
                if (part.state() == PartState.NEWER_SCHEMA) {
                    throw new IOException(part.part().id() + " has a newer schema than this client"); // a downgrade
                }
                if (part.importable()) {
                    next.put(part.part(), content(part.part(), preview.bundle().files().get(part.part().entry())));
                }
            }
            replaceAll(next);
            applied.addAll(next.keySet());
            cancelPending();
            LOGGER.info("Imported settings: {} (undo: {})", applied.stream().map(ConfigPart::id).toList(), backup);
            return new Applied(true, List.copyOf(applied), backup, preview.bundle().keys());
        } catch (IOException | RuntimeException e) {
            LOGGER.error("The settings import was not applied; every file is as it was", e);
            try {
                cancelPending();
            } catch (IOException again) {
                LOGGER.error("Could not remove the waiting import", again);
            }
            return new Applied(false, List.of(), backup == null ? "" : backup, Map.of());
        }
    }

    private JsonObject notes() {
        try {
            JsonObject notes = StrictJson.object(Files.readAllBytes(pendingNotes()));
            return notes == null ? new JsonObject() : notes;
        } catch (IOException e) {
            return new JsonObject();
        }
    }

    /** The present configuration as a bundle; a file no bundle can hold is copied beside it. */
    private String backup(JsonObject notes) throws IOException {
        Map<String, String> keys = new LinkedHashMap<>();
        if (notes.get("bindings") instanceof JsonObject bindings) {
            bindings.entrySet().forEach(entry -> {
                String key = StrictJson.string(entry.getValue());
                if (key != null) {
                    keys.put(entry.getKey(), key);
                }
            });
        }
        Export export = export("before-import-", keys);
        String name = export.file().getFileName().toString();
        for (ConfigPart part : export.unreadable()) {
            Files.copy(configDir.resolve(part.entry()),
                    free(name.substring(0, name.length() - SUFFIX.length()) + "-" + part.id(), ".json"));
        }
        return name;
    }

    /** The bytes to write: the bundle's own, except that Unified Settings keeps its update-check values. */
    private byte[] content(ConfigPart part, byte[] incoming) throws IOException {
        if (!part.id().equals(SETTINGS_ID)) {
            return incoming;
        }
        JsonObject next = StrictJson.object(incoming);
        byte[] now = current(part);
        JsonObject before = now == null ? null : StrictJson.object(now);
        Set<String> affected = new HashSet<>(NOT_IMPORTED);
        affected.removeIf(key -> !next.has(key) && (before == null || !before.has(key)));
        for (String key : affected) {
            next.remove(key);
            if (before != null && before.has(key)) {
                next.add(key, before.get(key));
            }
        }
        return affected.isEmpty() ? incoming : ConfigBundle.json(next);
    }

    /** All files or none: when one cannot be written, the ones already replaced get their content back. */
    private void replaceAll(Map<ConfigPart, byte[]> next) throws IOException {
        Map<ConfigPart, byte @Nullable []> before = new LinkedHashMap<>();
        for (ConfigPart part : next.keySet()) {
            before.put(part, current(part));
        }
        List<ConfigPart> done = new ArrayList<>();
        try {
            for (Map.Entry<ConfigPart, byte[]> entry : next.entrySet()) {
                replace(configDir.resolve(entry.getKey().entry()), entry.getValue());
                done.add(entry.getKey());
            }
        } catch (IOException e) {
            for (ConfigPart part : done) {
                try {
                    byte[] content = before.get(part);
                    if (content == null) {
                        Files.deleteIfExists(configDir.resolve(part.entry()));
                    } else {
                        replace(configDir.resolve(part.entry()), content);
                    }
                } catch (IOException again) {
                    LOGGER.error("Could not restore {}; its earlier content is in the backup", part.entry(), again);
                    e.addSuppressed(again);
                }
            }
            throw e;
        }
    }

    private static void replace(Path file, byte[] content) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), "transfer", ".tmp");
        try {
            Files.write(temp, content);
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
