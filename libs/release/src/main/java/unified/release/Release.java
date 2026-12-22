package unified.release;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import unified.core.version.UnifiedVersion;

/**
 * One immutable release of one product. Everything that follows from the product, the version and a file name (tag,
 * channel, URLs) is derived rather than stated by hand.
 *
 * <p>Versions are checked by their grammar, not against the bundled Minecraft catalog: an installed product must keep
 * reading manifests that name Minecraft releases newer than itself.
 */
public record Release(Product product, UnifiedVersion version, String commit, int java, int protocolMin,
        int protocolMax, List<Artifact> artifacts) {
    static final int MAX_ARTIFACTS = 8;
    static final long MAX_ARTIFACT_BYTES = 64L * 1024 * 1024;
    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{40}");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern MINECRAFT = Pattern.compile("(?:0|[1-9][0-9]{0,5})(?:\\.(?:0|[1-9][0-9]{0,5})){1,3}");

    /**
     * Listing order that needs no catalog, so every reader agrees on the one valid byte sequence. It says nothing
     * about compatibility: versions of different Minecraft targets have no upgrade relation.
     */
    static final Comparator<UnifiedVersion> LISTING = (a, b) -> a.sameTarget(b) ? a.compareWithinTarget(b)
            : minecraftOrder().compare(a.minecraft(), b.minecraft());

    public Release {
        Objects.requireNonNull(product, "product");
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(commit, "commit");
        artifacts = List.copyOf(artifacts);
    }

    static Comparator<String> minecraftOrder() {
        return (a, b) -> Arrays.compare(Arrays.stream(a.split("\\.")).mapToInt(Integer::parseInt).toArray(),
                Arrays.stream(b.split("\\.")).mapToInt(Integer::parseInt).toArray());
    }

    void validate() throws ReleaseException {
        String name = product.id() + " " + version;
        check(MINECRAFT.matcher(version.minecraft()).matches(), name + ": Minecraft release is not valid");
        check(version.publishable(), name + ": a -SNAPSHOT build is never published");
        check(COMMIT.matcher(commit).matches(), name + ": commit must be a full lower-case Git hash");
        check(java >= 21 && java <= 99, name + ": Java version out of range");
        check(protocolMin >= 1 && protocolMin <= protocolMax && protocolMax <= 255, name + ": invalid protocol range");
        check(!artifacts.isEmpty() && artifacts.size() <= MAX_ARTIFACTS, name + ": needs 1 to " + MAX_ARTIFACTS
                + " artifacts");
        Set<String> files = new HashSet<>();
        String previous = "";
        for (Artifact artifact : artifacts) {
            check(files.add(artifact.file()) && previous.compareTo(artifact.file()) < 0,
                    name + ": artifacts must be unique and sorted by file name");
            previous = artifact.file();
            validate(artifact);
        }
    }

    private void validate(Artifact artifact) throws ReleaseException {
        String file = artifact.file();
        check(!artifact.platforms().isEmpty(), file + ": no platform");
        String base = product.id() + "-" + version;
        boolean suffixed = artifact.platforms().size() == 1
                && file.equals(base + "-" + artifact.platforms().firstKey().id() + ".jar");
        check(suffixed || file.equals(base + ".jar"), file + ": not a file name of " + base);
        check(artifact.size() > 0 && artifact.size() <= MAX_ARTIFACT_BYTES, file + ": size out of range");
        check(SHA256.matcher(artifact.sha256()).matches(), file + ": SHA-256 must be 64 lower-case hex digits");
        boolean target = false;
        for (Map.Entry<Platform, List<String>> entry : artifact.platforms().entrySet()) {
            String where = file + " on " + entry.getKey().id();
            List<String> minecraft = entry.getValue();
            check(!minecraft.isEmpty() && minecraft.size() <= 16, where + ": needs 1 to 16 Minecraft releases");
            String last = null;
            for (String release : minecraft) {
                check(MINECRAFT.matcher(release).matches(), where + ": " + release + " is not a Minecraft release");
                check(last == null || minecraftOrder().compare(last, release) < 0,
                        where + ": Minecraft releases must be unique and ascending");
                last = release;
                target |= release.equals(version.minecraft());
            }
        }
        check(target, file + ": no platform lists the version's own Minecraft release " + version.minecraft());
    }

    static void check(boolean ok, String message) throws ReleaseException {
        if (!ok) {
            throw new ReleaseException(message);
        }
    }
}
