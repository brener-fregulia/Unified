package unified.optimizations.core;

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

/**
 * {@code config/unified_optimizations/config.json}: one {@code enabled} switch per feature, chosen explicitly by the
 * player or absent (then the feature default applies).
 *
 * <pre>{@code {"schemaVersion": 1, "features": {"fast_ip_ping": {"enabled": true}}}}</pre>
 *
 * <ul>
 *   <li>Nothing is written until the player changes a switch.</li>
 *   <li>Unknown keys and features are kept as they are, so a newer or hand-edited file is not damaged.</li>
 *   <li>Values are validated before they are used or written; an invalid entry counts as "not chosen".</li>
 *   <li>A file that cannot be parsed is never overwritten silently: it is moved to {@code config.json.invalid} before
 *       the next save, and the defaults apply meanwhile.</li>
 *   <li>Writes go to a temporary file in the same directory, then replace the file atomically.</li>
 * </ul>
 *
 * <p>Not thread-safe: used from the render thread only (start, then the settings panel).
 */
public final class OptimizationsConfig {
    public static final int SCHEMA_VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** The status of the last {@link #load}. */
    public enum LoadStatus { MISSING, LOADED, INVALID, NEWER }

    private final Path file;
    private JsonObject root = new JsonObject();
    private LoadStatus status = LoadStatus.MISSING;

    public OptimizationsConfig(Path file) {
        this.file = file;
    }

    /** The status of the last {@link #load}, or {@code LOADED} after a successful save. */
    public LoadStatus status() {
        return status;
    }

    /** Reads the file; never throws. */
    public LoadStatus load() {
        root = new JsonObject();
        try {
            if (!Files.isRegularFile(file)) {
                status = LoadStatus.MISSING;
            } else {
                JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
                if (!parsed.isJsonObject()) {
                    status = LoadStatus.INVALID;
                } else {
                    root = parsed.getAsJsonObject();
                    JsonElement version = root.get("schemaVersion");
                    int schema = version != null && version.isJsonPrimitive() && version.getAsJsonPrimitive().isNumber()
                            ? version.getAsInt() : SCHEMA_VERSION;
                    status = schema > SCHEMA_VERSION ? LoadStatus.NEWER : LoadStatus.LOADED;
                }
            }
        } catch (Exception e) {
            status = LoadStatus.INVALID;
        }
        return status;
    }

    /** The player's explicit choice for {@code featureId}, or null when none (or an invalid one) is stored. */
    public Boolean choice(String featureId) {
        JsonObject features = object(root, "features");
        JsonObject entry = features == null ? null : object(features, featureId);
        JsonElement enabled = entry == null ? null : entry.get("enabled");
        if (enabled == null || !enabled.isJsonPrimitive() || !enabled.getAsJsonPrimitive().isBoolean()) {
            return null;
        }
        return enabled.getAsBoolean();
    }

    /**
     * Stores {@code enabled} for {@code featureId} and writes the file. A file from a newer schema is never rewritten.
     *
     * @throws IOException when the file cannot be written; the previous file is then left untouched
     */
    public void save(String featureId, boolean enabled) throws IOException {
        if (status == LoadStatus.NEWER) {
            throw new IOException("config.json was written by a newer version; not overwritten");
        }
        if (status == LoadStatus.INVALID && Files.exists(file)) {
            Files.move(file, freeInvalidName(file));
            root = new JsonObject();
        }
        JsonObject next = root.deepCopy();
        next.addProperty("schemaVersion", SCHEMA_VERSION);
        JsonObject features = object(next, "features");
        if (features == null) {
            features = new JsonObject();
            next.add("features", features);
        }
        JsonObject entry = object(features, featureId);
        if (entry == null) {
            entry = new JsonObject();
            features.add(featureId, entry);
        }
        entry.addProperty("enabled", enabled);
        write(next);
        root = next;
        status = LoadStatus.LOADED;
    }

    /** {@code parent[key]} when it is an object, else null (absent or another JSON type). */
    private static JsonObject object(JsonObject parent, String key) {
        JsonElement value = parent.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
    }

    private void write(JsonObject json) throws IOException {
        Path directory = file.getParent();
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, "config", ".json.tmp");
        try {
            Files.writeString(temp, GSON.toJson(json) + "\n", StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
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
