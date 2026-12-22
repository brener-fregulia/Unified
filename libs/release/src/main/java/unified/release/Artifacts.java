package unified.release;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import unified.core.version.UnifiedVersion;

/** Describes the JARs of a release, and checks files against a release that was already described. */
public final class Artifacts {
    private static final String SERVER_PLATFORMS = "META-INF/unified/server-platforms.properties";

    private Artifacts() {
    }

    /**
     * Describes one JAR. What the JAR says about itself must agree: its descriptors' version, a descriptor for every
     * platform and no other, and the validated releases a universal server JAR carries.
     */
    static Artifact describe(Path jar, UnifiedVersion version, SortedMap<Platform, List<String>> platforms)
            throws IOException, ReleaseException {
        String file = jar.getFileName().toString();
        byte[] bytes = Files.readAllBytes(jar);
        SortedMap<Platform, String> found = new TreeMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            String fabric = text(zip, "fabric.mod.json");
            if (fabric != null) {
                JsonObject json = JsonParser.parseString(fabric).getAsJsonObject();
                found.put(Platform.FABRIC, json.get("version").getAsString());
            }
            String paper = text(zip, "paper-plugin.yml");
            if (paper != null) {
                found.put(Platform.PAPER, paper.lines().filter(line -> line.startsWith("version: "))
                        .map(line -> line.substring(9).strip().replace("'", "")).findFirst().orElse(""));
            }
            Release.check(zip.getEntry("META-INF/neoforge.mods.toml") == null && zip.getEntry("META-INF/mods.toml")
                    == null, file + ": NeoForge and Forge descriptors are not supported yet");
            String validated = text(zip, SERVER_PLATFORMS);
            if (validated != null) {
                Properties properties = new Properties();
                properties.load(new StringReader(validated));
                for (Platform platform : List.of(Platform.FABRIC, Platform.PAPER)) {
                    String releases = properties.getProperty(platform.id() + ".minecraft", "");
                    if (releases.isBlank()) {
                        found.remove(platform); // the descriptor is there, but the platform is not validated
                    } else {
                        List<String> list = List.of(releases.split(","));
                        Release.check(list.equals(platforms.get(platform)), file + " says it is validated on "
                                + platform.id() + " " + list + ", not " + platforms.get(platform));
                    }
                }
            }
        } catch (JsonParseException | IllegalStateException | NullPointerException e) {
            throw new ReleaseException(file + ": unreadable descriptor", e);
        }
        Release.check(found.keySet().equals(platforms.keySet()), file + " supports " + found.keySet() + ", not "
                + platforms.keySet());
        for (Map.Entry<Platform, String> entry : found.entrySet()) {
            Release.check(entry.getValue().equals(version.toString()), file + ": its " + entry.getKey().id()
                    + " descriptor says version " + entry.getValue());
        }
        return new Artifact(file, bytes.length, sha256(bytes), platforms);
    }

    /** Every problem with the release's files in {@code directory}; empty when each one is there and intact. */
    public static List<String> verify(Release release, Path directory) throws IOException {
        List<String> problems = new ArrayList<>();
        for (Artifact artifact : release.artifacts()) {
            Path file = directory.resolve(artifact.file()); // a validated name: no separator is possible
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                problems.add(artifact.file() + ": missing");
            } else if (Files.size(file) != artifact.size()) {
                problems.add(artifact.file() + ": size " + Files.size(file) + ", expected " + artifact.size());
            } else if (!sha256(Files.readAllBytes(file)).equals(artifact.sha256())) {
                problems.add(artifact.file() + ": SHA-256 does not match");
            }
        }
        return problems;
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String text(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        return entry == null ? null : new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
    }
}
