package unified.settings.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.settings.SettingsSystem;
import unified.settings.transfer.ConfigPart;
import unified.settings.transfer.ConfigTransfer;

/**
 * The shared workspace's own preferences, in {@code config/unified_settings/config.json} (§22.3): the opening behavior,
 * the last selected feature and the sidebar's expansion state (§29.3), by stable module, category and feature ids.
 * Module settings never go here.
 *
 * <p>Loading never fails: a missing file, a broken file or an invalid field gives the default for that field. Writes
 * are atomic and keep unknown keys. A file from a newer schema is read where it can be but never overwritten. An
 * invalid file is renamed to {@code config.json.invalid} before the first write replaces it.
 *
 * <p>Not thread-safe: the game uses it on the client thread only.
 */
public final class WorkspacePreferences {
    public static final int SCHEMA_VERSION = 1;
    public static final ConfigPart PART = new ConfigPart(ConfigTransfer.SETTINGS_ID, SCHEMA_VERSION,
            "unified_settings.home.heading");
    private static final String SCHEMA = "schemaVersion";
    private static final String OPENING = "opening_behavior";
    private static final String LAST_MODULE = "last_module";
    private static final String LAST_FEATURE = "last_feature";
    private static final String EXPERIMENTAL = "experimental_features_enabled";
    private static final String SIDEBAR = "sidebar_expansion";
    private static final String SIDEBAR_MODULES = "modules";
    private static final String SIDEBAR_CATEGORIES = "categories";
    /** SC9.3: the last page of each module, so switching modules returns where the player left (additive field). */
    private static final String LAST_BY_MODULE = "last_feature_by_module";
    /** UPD2: additive fields; an absent or invalid value means off, and the installed version's own channel. */
    private static final String UPDATE_CHECKS = "update_checks";
    private static final String UPDATE_CHANNEL = "update_channel";
    private static final Pattern ID = Pattern.compile("^[a-z0-9][a-z0-9_.-]{0,63}$");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_settings");

    private static volatile @Nullable WorkspacePreferences shared;

    public enum LoadStatus { MISSING, LOADED, INVALID, NEWER }

    /** A remembered feature: both ids, never one alone. */
    public record Selection(String moduleId, String featureId) {
    }

    private final Path file;
    private LoadStatus status = LoadStatus.MISSING;
    private OpeningBehavior openingBehavior = OpeningBehavior.HOME;
    private @Nullable String lastModule;
    private @Nullable String lastFeature;
    private boolean experimentalFeaturesEnabled;
    private boolean updateChecks;
    private @Nullable String updateChannel;
    private final Map<String, Boolean> moduleExpansion = new LinkedHashMap<>();
    private final Map<String, Boolean> categoryExpansion = new LinkedHashMap<>();
    private final Map<String, String> lastByModule = new LinkedHashMap<>();
    private JsonObject root = new JsonObject();

    public WorkspacePreferences(Path file) {
        this.file = file;
        load();
    }

    /**
     * The game's preferences, loaded on first use: when the workspace first opens, or at startup when a module with
     * an experimental feature reads {@link unified.settings.api.ExperimentalFeatures#enabled()}.
     */
    public static WorkspacePreferences shared() {
        WorkspacePreferences current = shared;
        if (current != null) {
            return current;
        }
        synchronized (WorkspacePreferences.class) {
            current = shared;
            if (current == null) {
                current = new WorkspacePreferences(
                        SettingsSystem.configDir().resolve("unified_settings").resolve("config.json"));
                shared = current;
            }
            return current;
        }
    }

    /** Reads the file again on next use; for development game tests that replace the file. */
    public static void reload() {
        shared = null;
    }

    public LoadStatus getStatus() {
        return status;
    }

    public OpeningBehavior getOpeningBehavior() {
        return openingBehavior;
    }

    public @Nullable String getLastModule() {
        return lastModule;
    }

    public @Nullable String getLastFeature() {
        return lastFeature;
    }

    /** The global experimental gate (§23); false unless the file holds the boolean {@code true}. */
    public boolean isExperimentalFeaturesEnabled() {
        return experimentalFeaturesEnabled;
    }

    /** Whether the player turned on automatic update checks; false unless the file holds the boolean {@code true}. */
    public boolean isUpdateChecks() {
        return updateChecks;
    }

    /** The id of the release channel the player chose, or null for the default. */
    public @Nullable String getUpdateChannel() {
        return updateChannel;
    }

    /**
     * Expanded (true) or collapsed (false) module groups the player chose, by module id (§29.3). A module not listed
     * has no saved choice. Read-only.
     */
    public Map<String, Boolean> moduleExpansion() {
        return Collections.unmodifiableMap(moduleExpansion);
    }

    /** As {@link #moduleExpansion()}, for categories, keyed {@code <module id>/<category id>}. Read-only. */
    public Map<String, Boolean> categoryExpansion() {
        return Collections.unmodifiableMap(categoryExpansion);
    }

    /**
     * The last selected feature of each module, by module id (SC9.3 module navigation). Ids of modules that are not
     * installed now are kept and ignored. Read-only.
     */
    public Map<String, String> lastFeatureByModule() {
        return Collections.unmodifiableMap(lastByModule);
    }

    /** The key {@link #categoryExpansion()} uses for {@code categoryId} of {@code moduleId}. */
    public static String categoryKey(String moduleId, String categoryId) {
        return moduleId + "/" + categoryId;
    }

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Unified Settings: {} is not valid JSON; using defaults", file, e);
            status = LoadStatus.INVALID;
            return;
        }
        if (!parsed.isJsonObject()) {
            status = LoadStatus.INVALID;
            return;
        }
        root = parsed.getAsJsonObject();
        Integer schema = integer(root.get(SCHEMA));
        status = schema != null && schema > SCHEMA_VERSION ? LoadStatus.NEWER : LoadStatus.LOADED;
        OpeningBehavior behavior = OpeningBehavior.fromId(string(root.get(OPENING)));
        openingBehavior = behavior != null ? behavior : OpeningBehavior.HOME;
        experimentalFeaturesEnabled = isTrue(root.get(EXPERIMENTAL));
        updateChecks = isTrue(root.get(UPDATE_CHECKS));
        updateChannel = validOrNull(string(root.get(UPDATE_CHANNEL)));
        String module = validOrNull(string(root.get(LAST_MODULE)));
        String feature = validOrNull(string(root.get(LAST_FEATURE)));
        // Only a complete pair is a selection: a feature id alone could name a feature of another module.
        if (module != null && feature != null) {
            lastModule = module;
            lastFeature = feature;
        }
        if (root.get(LAST_BY_MODULE) instanceof JsonObject byModule) {
            for (Map.Entry<String, JsonElement> entry : byModule.entrySet()) {
                String id = validOrNull(string(entry.getValue()));
                if (validId(entry.getKey()) && id != null) {
                    lastByModule.put(entry.getKey(), id);
                }
            }
        }
        if (lastModule != null && lastFeature != null) {
            lastByModule.putIfAbsent(lastModule, lastFeature);
        }
        if (root.get(SIDEBAR) instanceof JsonObject sidebar) {
            readExpansion(sidebar.get(SIDEBAR_MODULES), moduleExpansion, false);
            readExpansion(sidebar.get(SIDEBAR_CATEGORIES), categoryExpansion, true);
        }
    }

    /** Valid entries only: a stable id (or module/category pair) with a boolean; anything else is ignored, not lost. */
    private static void readExpansion(@Nullable JsonElement element, Map<String, Boolean> into, boolean category) {
        if (!(element instanceof JsonObject object)) {
            return;
        }
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            JsonElement value = entry.getValue();
            if (validExpansionKey(entry.getKey(), category) && value.isJsonPrimitive()
                    && value.getAsJsonPrimitive().isBoolean()) {
                into.put(entry.getKey(), value.getAsBoolean());
            }
        }
    }

    private static boolean validExpansionKey(String key, boolean category) {
        if (!category) {
            return validId(key);
        }
        int slash = key.indexOf('/');
        return slash > 0 && validId(key.substring(0, slash)) && validId(key.substring(slash + 1));
    }

    /** The feature to open for {@link #getOpeningBehavior()}, or null for Home. */
    public @Nullable Selection openingSelection() {
        if (openingBehavior != OpeningBehavior.LAST_FEATURE || lastModule == null || lastFeature == null) {
            return null;
        }
        return new Selection(lastModule, lastFeature);
    }

    /**
     * Stores {@code behavior} and writes the file; nothing changes when the write fails.
     *
     * @throws IOException when the file cannot be written (including a file from a newer schema)
     */
    public void setOpeningBehavior(OpeningBehavior behavior) throws IOException {
        if (behavior == openingBehavior && status != LoadStatus.MISSING) {
            return;
        }
        write(json -> json.addProperty(OPENING, behavior.id()));
        openingBehavior = behavior;
    }

    /**
     * Stores the experimental gate and writes the file; nothing changes when the write fails.
     *
     * @throws IOException when the file cannot be written (including a file from a newer schema)
     */
    public void setExperimentalFeaturesEnabled(boolean enabled) throws IOException {
        if (enabled == experimentalFeaturesEnabled && status != LoadStatus.MISSING) {
            return;
        }
        write(json -> json.addProperty(EXPERIMENTAL, enabled));
        experimentalFeaturesEnabled = enabled;
    }

    /**
     * Stores whether update checks run automatically; nothing changes when the write fails.
     *
     * @throws IOException when the file cannot be written (including a file from a newer schema)
     */
    public void setUpdateChecks(boolean enabled) throws IOException {
        if (enabled == updateChecks) {
            return;
        }
        write(json -> json.addProperty(UPDATE_CHECKS, enabled));
        updateChecks = enabled;
    }

    /**
     * Stores the release channel; nothing changes when the write fails.
     *
     * @throws IOException when the file cannot be written (including a file from a newer schema)
     */
    public void setUpdateChannel(String channel) throws IOException {
        if (!validId(channel) || channel.equals(updateChannel)) {
            return;
        }
        write(json -> json.addProperty(UPDATE_CHANNEL, channel));
        updateChannel = channel;
    }

    /**
     * Remembers the selected feature; writes only when it changed.
     *
     * @throws IOException when the file cannot be written; the remembered value is then unchanged
     */
    public void rememberFeature(String moduleId, String featureId) throws IOException {
        if (!validId(moduleId) || !validId(featureId)) {
            return;
        }
        if (moduleId.equals(lastModule) && featureId.equals(lastFeature)
                && featureId.equals(lastByModule.get(moduleId))) {
            return;
        }
        write(json -> {
            json.addProperty(LAST_MODULE, moduleId);
            json.addProperty(LAST_FEATURE, featureId);
            JsonObject byModule = json.get(LAST_BY_MODULE) instanceof JsonObject existing ? existing : new JsonObject();
            json.add(LAST_BY_MODULE, byModule);
            lastByModule.forEach((m, f) -> {
                if (!byModule.has(m)) {
                    byModule.addProperty(m, f); // a page seeded from the former single selection
                }
            });
            byModule.addProperty(moduleId, featureId);
        });
        lastModule = moduleId;
        lastFeature = featureId;
        lastByModule.put(moduleId, featureId);
    }

    /**
     * Remembers the sidebar expansion choices the player made (§29.3), merged into what is stored: entries not
     * passed, including those of modules or categories that are not installed now, are kept. Writes only when a value
     * changed; invalid ids are ignored.
     *
     * @throws IOException when the file cannot be written; the stored values are then unchanged
     */
    public void rememberExpansion(Map<String, Boolean> modules, Map<String, Boolean> categories) throws IOException {
        Map<String, Boolean> nextModules = changes(modules, moduleExpansion, false);
        Map<String, Boolean> nextCategories = changes(categories, categoryExpansion, true);
        if (nextModules.isEmpty() && nextCategories.isEmpty()) {
            return;
        }
        write(json -> {
            JsonObject sidebar = json.get(SIDEBAR) instanceof JsonObject existing ? existing : new JsonObject();
            json.add(SIDEBAR, sidebar);
            merge(sidebar, SIDEBAR_MODULES, nextModules);
            merge(sidebar, SIDEBAR_CATEGORIES, nextCategories);
        });
        moduleExpansion.putAll(nextModules);
        categoryExpansion.putAll(nextCategories);
    }

    private static Map<String, Boolean> changes(Map<String, Boolean> wanted, Map<String, Boolean> stored,
            boolean category) {
        Map<String, Boolean> changed = new LinkedHashMap<>();
        wanted.forEach((key, value) -> {
            if (value != null && validExpansionKey(key, category) && !value.equals(stored.get(key))) {
                changed.put(key, value);
            }
        });
        return changed;
    }

    private static void merge(JsonObject sidebar, String name, Map<String, Boolean> values) {
        if (values.isEmpty()) {
            return;
        }
        JsonObject object = sidebar.get(name) instanceof JsonObject existing ? existing : new JsonObject();
        sidebar.add(name, object);
        values.forEach(object::addProperty);
    }

    private void write(Consumer<JsonObject> change) throws IOException {
        if (status == LoadStatus.NEWER) {
            throw new IOException("config.json was written by a newer version; not overwritten");
        }
        if (status == LoadStatus.INVALID && Files.exists(file)) {
            Files.move(file, freeInvalidName(file));
            root = new JsonObject();
        }
        JsonObject next = root.deepCopy();
        next.addProperty(SCHEMA, SCHEMA_VERSION);
        if (!next.has(OPENING)) {
            next.addProperty(OPENING, openingBehavior.id());
        }
        change.accept(next);
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), "config", ".json.tmp");
        try {
            Files.writeString(temp, GSON.toJson(next) + "\n", StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        root = next;
        status = LoadStatus.LOADED;
    }

    private static boolean isTrue(@Nullable JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() && e.getAsBoolean();
    }

    private static boolean validId(String id) {
        return ID.matcher(id).matches();
    }

    private static @Nullable String validOrNull(@Nullable String id) {
        return id != null && validId(id) ? id : null;
    }

    private static @Nullable String string(@Nullable JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }

    private static @Nullable Integer integer(@Nullable JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsNumber().intValue() : null;
    }

    /**
     * Where an unreadable file is moved aside (configuration compatibility contract, MV1): {@code config.json.invalid},
     * or {@code config.json.invalid.2}, {@code .3}, ... when earlier ones exist, so no earlier copy is ever replaced.
     */
    static Path freeInvalidName(Path file) throws IOException {
        Path first = file.resolveSibling(file.getFileName() + ".invalid");
        for (int i = 1; i <= 1000; i++) {
            Path candidate = i == 1 ? first : first.resolveSibling(first.getFileName() + "." + i);
            if (!Files.exists(candidate, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                return candidate;
            }
        }
        throw new IOException("too many unreadable copies of " + file.getFileName() + "; not moved");
    }
}
