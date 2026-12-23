package unified.update;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Optional;
import unified.release.ReleaseJson;

/**
 * The check's own files in one directory: {@code state.json} (per manifest: the highest sequence accepted, the time of
 * the last check and whether it succeeded) and the last accepted manifest with its signature, which is verified again
 * whenever it is read. A cache, not a preference: losing it costs one check, and nothing here is ever exported.
 */
final class UpdateStore {
    private static final String SEQUENCE = "sequence";
    private static final String CHECKED = "checked";
    private static final String SUCCEEDED = "succeeded";

    record Entry(long sequence, Optional<Instant> checked, boolean succeeded) {
        static final Entry NONE = new Entry(0, Optional.empty(), false);
    }

    private final Path directory;

    UpdateStore(Path directory) {
        this.directory = directory;
    }

    Entry entry(String name) {
        return read(root().get(name));
    }

    /** The latest check of any manifest: the daily limit counts them together. */
    Optional<Instant> lastCheck() {
        return root().entrySet().stream().map(e -> read(e.getValue()).checked()).flatMap(Optional::stream)
                .max(Instant::compareTo);
    }

    void write(String name, Entry entry) throws IOException {
        JsonObject root = root();
        JsonObject json = new JsonObject();
        json.addProperty(SEQUENCE, Math.max(entry.sequence(), read(root.get(name)).sequence())); // never goes down
        entry.checked().ifPresent(time -> json.addProperty(CHECKED, time.toString()));
        json.addProperty(SUCCEEDED, entry.succeeded());
        root.add(name, json);
        replace("state.json", root.toString().getBytes(StandardCharsets.UTF_8));
    }

    void cache(String name, byte[] manifest, byte[] signature) throws IOException {
        replace(name, manifest);
        replace(name + ".sig", signature);
    }

    /** The cached manifest and its signature, unverified, or empty. */
    Optional<byte[][]> cached(String name) {
        try {
            return Optional.of(new byte[][] {small(name), small(name + ".sig")});
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private byte[] small(String name) throws IOException {
        try (var in = Files.newInputStream(directory.resolve(name))) {
            return in.readNBytes(ReleaseJson.MAX_BYTES + 1);
        }
    }

    private JsonObject root() {
        try {
            return JsonParser.parseString(new String(small("state.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            return new JsonObject();
        }
    }

    private static Entry read(JsonElement element) {
        try {
            JsonObject json = element.getAsJsonObject();
            return new Entry(json.get(SEQUENCE).getAsLong(), json.has(CHECKED)
                    ? Optional.of(Instant.parse(json.get(CHECKED).getAsString())) : Optional.empty(),
                    json.get(SUCCEEDED).getAsBoolean());
        } catch (RuntimeException e) {
            return Entry.NONE;
        }
    }

    private void replace(String name, byte[] bytes) throws IOException {
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, "update", ".tmp");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, directory.resolve(name), StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, directory.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
