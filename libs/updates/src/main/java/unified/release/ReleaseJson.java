package unified.release;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import unified.core.version.UnifiedVersion;

/**
 * The two JSON documents. Each value has exactly one valid byte sequence, the one {@link #write} produces; a reader
 * accepts a document only if writing what it read gives the same bytes. That one rule makes generation deterministic
 * and rejects unknown, missing, duplicate or reordered keys, comments, other number forms and trailing content.
 */
public final class ReleaseJson {
    public static final int FORMAT = 1;
    /** The limit of the update check (administration specification, section 8.2). */
    public static final int MAX_BYTES = 64 * 1024;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private ReleaseJson() {
    }

    public static byte[] write(Manifest manifest) throws ReleaseException {
        manifest.validate();
        JsonObject json = new JsonObject();
        json.addProperty("format", FORMAT);
        json.addProperty("product", manifest.product().id());
        json.addProperty("channel", manifest.channel().id());
        json.addProperty("sequence", manifest.sequence());
        json.addProperty("issued", manifest.issued().toString());
        json.addProperty("expires", manifest.expires().toString());
        JsonArray releases = new JsonArray();
        for (Release release : manifest.releases()) {
            releases.add(release(release));
        }
        json.add("releases", releases);
        return bytes(json);
    }

    /** The release descriptor: one release on its own, attached to it and never changed. */
    public static byte[] write(Release release) throws ReleaseException {
        release.validate();
        JsonObject json = new JsonObject();
        json.addProperty("format", FORMAT);
        json.addProperty("product", release.product().id());
        json.add("release", release(release));
        return bytes(json);
    }

    public static Manifest readManifest(byte[] bytes) throws ReleaseException {
        return read(bytes, json -> {
            Product product = Product.of(json.get("product").getAsString());
            List<Release> releases = new ArrayList<>();
            for (JsonElement release : json.getAsJsonArray("releases")) {
                releases.add(release(product, release.getAsJsonObject()));
            }
            return new Manifest(product, Channel.of(json.get("channel").getAsString()),
                    json.get("sequence").getAsLong(), Instant.parse(json.get("issued").getAsString()),
                    Instant.parse(json.get("expires").getAsString()), releases);
        }, ReleaseJson::write);
    }

    public static Release readRelease(byte[] bytes) throws ReleaseException {
        return read(bytes, json -> release(Product.of(json.get("product").getAsString()),
                json.getAsJsonObject("release")), ReleaseJson::write);
    }

    private interface Reader<T> {
        T read(JsonObject json) throws ReleaseException;
    }

    private interface Writer<T> {
        byte[] write(T value) throws ReleaseException;
    }

    private static <T> T read(byte[] bytes, Reader<T> reader, Writer<T> writer) throws ReleaseException {
        Release.check(bytes.length <= MAX_BYTES, "larger than " + MAX_BYTES + " bytes");
        T value;
        try {
            JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonElement format = json.get("format");
            Release.check(format != null && format.getAsInt() == FORMAT, "unsupported format " + format);
            value = reader.read(json);
        } catch (JsonParseException | IllegalStateException | IllegalArgumentException | NullPointerException
                | UnsupportedOperationException | ClassCastException | DateTimeException e) {
            throw new ReleaseException("malformed release metadata", e);
        }
        Release.check(Arrays.equals(bytes, writer.write(value)), "not in the canonical form");
        return value;
    }

    private static JsonObject release(Release release) {
        String version = release.version().toString();
        JsonObject json = new JsonObject();
        json.addProperty("version", version);
        json.addProperty("commit", release.commit());
        json.addProperty("java", release.java());
        JsonObject protocol = new JsonObject();
        protocol.addProperty("min", release.protocolMin());
        protocol.addProperty("max", release.protocolMax());
        json.add("protocol", protocol);
        json.addProperty("notes", release.product().notesUrl(version));
        JsonArray artifacts = new JsonArray();
        for (Artifact artifact : release.artifacts()) {
            JsonObject item = new JsonObject();
            item.addProperty("file", artifact.file());
            item.addProperty("url", release.product().downloadUrl(version, artifact.file()));
            item.addProperty("size", artifact.size());
            item.addProperty("sha256", artifact.sha256());
            JsonObject platforms = new JsonObject();
            for (Map.Entry<Platform, List<String>> entry : artifact.platforms().entrySet()) {
                JsonArray minecraft = new JsonArray();
                entry.getValue().forEach(minecraft::add);
                platforms.add(entry.getKey().id(), minecraft);
            }
            item.add("platforms", platforms);
            artifacts.add(item);
        }
        json.add("artifacts", artifacts);
        return json;
    }

    /** The URLs are not read: the canonical-form check compares them with the derived ones. */
    private static Release release(Product product, JsonObject json) throws ReleaseException {
        List<Artifact> artifacts = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("artifacts")) {
            JsonObject item = element.getAsJsonObject();
            SortedMap<Platform, List<String>> platforms = new TreeMap<>();
            for (Map.Entry<String, JsonElement> entry : item.getAsJsonObject("platforms").entrySet()) {
                List<String> minecraft = new ArrayList<>();
                entry.getValue().getAsJsonArray().forEach(release -> minecraft.add(release.getAsString()));
                platforms.put(Platform.of(entry.getKey()), minecraft);
            }
            artifacts.add(new Artifact(item.get("file").getAsString(), item.get("size").getAsLong(),
                    item.get("sha256").getAsString(), platforms));
        }
        JsonObject protocol = json.getAsJsonObject("protocol");
        return new Release(product, UnifiedVersion.parse(json.get("version").getAsString()),
                json.get("commit").getAsString(), json.get("java").getAsInt(), protocol.get("min").getAsInt(),
                protocol.get("max").getAsInt(), artifacts);
    }

    private static byte[] bytes(JsonObject json) throws ReleaseException {
        byte[] bytes = (GSON.toJson(json) + "\n").getBytes(StandardCharsets.UTF_8);
        Release.check(bytes.length <= MAX_BYTES, "larger than " + MAX_BYTES + " bytes; list fewer releases");
        return bytes;
    }
}
