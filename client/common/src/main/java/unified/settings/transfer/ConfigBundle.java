package unified.settings.transfer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import unified.settings.transfer.BundleException.Reason;

/**
 * A configuration bundle, format 1 (docs/specifications/unified-config-bundle-v1.md §1): the owners' files byte for
 * byte, and Unified's own key bindings. An entry name is only ever compared with the fixed names below and never
 * becomes a path, so nothing in an archive can choose where something is written.
 *
 * @param files entry name to exact content, without the manifest and the key bindings
 * @param keys key binding name to key name; empty when the bundle has none
 */
public record ConfigBundle(Origin origin, Map<String, byte[]> files, Map<String, String> keys) {
    static final String FORMAT = "unified-config-bundle";
    static final int FORMAT_VERSION = 1;
    static final String MANIFEST = "manifest.json";
    static final String KEYS = "keybindings.json";
    /** Every entry format 1 knows besides the manifest. */
    static final List<String> ENTRIES = List.of("qol_unified/config.json", "unified_optimizations/config.json",
            "unified_settings/config.json", KEYS);
    static final int MAX_ARCHIVE = 2 * 1024 * 1024;
    static final int MAX_ENTRY = 1024 * 1024;
    private static final int MAX_KEYS = 256;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Where a bundle was made; shown to the player, never used to decide anything. */
    public record Origin(String created, String client, String minecraft, String loader) {
    }

    public ConfigBundle {
        files = Collections.unmodifiableMap(new LinkedHashMap<>(files));
        keys = Collections.unmodifiableMap(new LinkedHashMap<>(keys));
    }

    byte[] write() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        for (String name : ENTRIES) {
            byte[] content = name.equals(KEYS) ? keyFile() : files.get(name);
            if (content != null) {
                entries.put(name, content);
            }
        }
        JsonObject manifest = new JsonObject();
        manifest.addProperty("format", FORMAT);
        manifest.addProperty("formatVersion", FORMAT_VERSION);
        manifest.addProperty("created", origin.created());
        manifest.addProperty("client", origin.client());
        manifest.addProperty("minecraft", origin.minecraft());
        manifest.addProperty("loader", origin.loader());
        JsonObject listed = new JsonObject();
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            JsonObject document = StrictJson.object(entry.getValue());
            Integer schema = document == null ? null : StrictJson.schema(document);
            if (schema == null || entry.getValue().length > MAX_ENTRY) {
                throw new IOException(entry.getKey() + " cannot be stored in a bundle");
            }
            JsonObject file = new JsonObject();
            file.addProperty("schemaVersion", schema);
            file.addProperty("size", entry.getValue().length);
            file.addProperty("sha256", sha256(entry.getValue()));
            listed.add(entry.getKey(), file);
        }
        manifest.add("files", listed);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            put(zip, MANIFEST, json(manifest));
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                put(zip, entry.getKey(), entry.getValue());
            }
        }
        if (bytes.size() > MAX_ARCHIVE) {
            throw new IOException("the bundle is larger than " + MAX_ARCHIVE + " bytes");
        }
        return bytes.toByteArray();
    }

    private static void put(ZipOutputStream zip, String name, byte[] content) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(315_619_200_000L); // 1980-01-02 UTC: the manifest has the time; the local clock format does not
        zip.putNextEntry(entry);
        zip.write(content);
        zip.closeEntry();
    }

    private byte[] keyFile() {
        if (keys.isEmpty()) {
            return null;
        }
        JsonObject bindings = new JsonObject();
        keys.forEach(bindings::addProperty);
        JsonObject file = new JsonObject();
        file.addProperty("schemaVersion", 1);
        file.add("bindings", bindings);
        return json(file);
    }

    static byte[] json(JsonObject object) {
        return (GSON.toJson(object) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    /** Reads and checks a whole bundle, or refuses it. */
    static ConfigBundle read(byte[] archive) throws BundleException {
        if (archive.length > MAX_ARCHIVE) {
            throw new BundleException(Reason.TOO_LARGE, "larger than " + MAX_ARCHIVE + " bytes");
        }
        Map<String, byte[]> entries = entries(archive);
        byte[] manifestBytes = entries.remove(MANIFEST);
        JsonObject manifest = manifestBytes == null ? null : StrictJson.object(manifestBytes);
        if (manifest == null || !FORMAT.equals(StrictJson.string(manifest.get("format")))) {
            throw new BundleException(Reason.NOT_A_BUNDLE, "no " + FORMAT + " manifest");
        }
        Integer version = StrictJson.positive(manifest.get("formatVersion"));
        if (version != null && version > FORMAT_VERSION) {
            throw new BundleException(Reason.NEWER_FORMAT, "format version " + version);
        }
        check(version != null, "invalid formatVersion");
        check(manifest.get("files") instanceof JsonObject, "no files object");
        JsonObject listed = manifest.getAsJsonObject("files");
        check(listed.keySet().equals(entries.keySet()), "the manifest does not list exactly the entries");
        Map<String, byte[]> files = new LinkedHashMap<>();
        Map<String, String> keys = Map.of();
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            String name = entry.getKey();
            byte[] content = entry.getValue();
            check(listed.get(name) instanceof JsonObject, name + ": no description");
            JsonObject file = listed.getAsJsonObject(name);
            check(file.get("size") instanceof JsonPrimitive size && size.isNumber()
                    && size.getAsString().equals(Integer.toString(content.length)), name + ": wrong size");
            check(sha256(content).equals(StrictJson.string(file.get("sha256"))), name + ": wrong SHA-256");
            JsonObject document = StrictJson.object(content);
            check(document != null, name + ": not a JSON object");
            Integer schema = StrictJson.schema(document);
            check(schema != null && schema.equals(StrictJson.positive(file.get("schemaVersion"))),
                    name + ": wrong schemaVersion");
            if (name.equals(KEYS)) {
                keys = keys(document, schema);
            } else {
                files.put(name, content);
            }
        }
        return new ConfigBundle(new Origin(shown(manifest, "created"), shown(manifest, "client"),
                shown(manifest, "minecraft"), shown(manifest, "loader")), files, keys);
    }

    private static Map<String, byte[]> entries(byte[] archive) throws BundleException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive), StandardCharsets.UTF_8)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName();
                if (entries.isEmpty() && !name.equals(MANIFEST)) {
                    throw new BundleException(Reason.NOT_A_BUNDLE, "the first entry is not " + MANIFEST);
                }
                check(entries.isEmpty() || ENTRIES.contains(name), "unexpected entry");
                check(!entries.containsKey(name), "duplicate entry " + name);
                byte[] content = zip.readNBytes(MAX_ENTRY + 1); // counted here: a header can claim any size
                if (content.length > MAX_ENTRY) {
                    throw new BundleException(Reason.TOO_LARGE, name + " is larger than " + MAX_ENTRY + " bytes");
                }
                entries.put(name, content);
            }
        } catch (BundleException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new BundleException(Reason.DAMAGED, "not a readable ZIP file: " + e);
        }
        return entries;
    }

    private static Map<String, String> keys(JsonObject document, int schema) throws BundleException {
        check(schema == 1, "unsupported key bindings schema");
        check(document.get("bindings") instanceof JsonObject, "no bindings object");
        JsonObject bindings = document.getAsJsonObject("bindings");
        check(bindings.size() <= MAX_KEYS, "too many key bindings");
        Map<String, String> keys = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : bindings.entrySet()) {
            String key = StrictJson.string(entry.getValue());
            check(key != null && key.length() <= 128, "invalid key binding");
            keys.put(entry.getKey(), key);
        }
        return keys;
    }

    /** A short, plain text for display; anything else is shown as a question mark. */
    private static String shown(JsonObject manifest, String field) {
        String text = StrictJson.string(manifest.get(field));
        return text != null && text.matches("[A-Za-z0-9.:_+-]{1,64}") ? text : "?";
    }

    private static void check(boolean ok, String message) throws BundleException {
        if (!ok) {
            throw new BundleException(Reason.DAMAGED, message);
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
