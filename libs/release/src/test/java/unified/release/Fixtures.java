package unified.release;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import unified.core.version.UnifiedVersion;

final class Fixtures {
    static final String COMMIT = "0123456789abcdef0123456789abcdef01234567";
    static final Instant ISSUED = Instant.parse("2027-01-10T12:00:00Z");
    static final Instant EXPIRES = Instant.parse("2027-07-09T12:00:00Z");
    static final Instant NOW = Instant.parse("2027-02-01T00:00:00Z");

    private Fixtures() {
    }

    static Artifact artifact(String file, Map<Platform, List<String>> platforms) {
        return new Artifact(file, 834677, TrustedKeys.sha256(file.getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                new TreeMap<>(platforms));
    }

    static Release client(String version, String... minecraft) {
        return new Release(Product.CLIENT, UnifiedVersion.parse(version), COMMIT, 25, 1, 1, List.of(
                artifact("unified-client-" + version + ".jar", Map.of(Platform.FABRIC, List.of(minecraft)))));
    }

    /** The real shape of the universal server JAR: on 26.3 both platforms, on 26.4 Fabric only. */
    static Release server(String version, Map<Platform, List<String>> platforms) {
        return new Release(Product.SERVER, UnifiedVersion.parse(version), COMMIT, 25, 1, 1, List.of(
                artifact("unified-server-" + version + ".jar", platforms)));
    }

    static Manifest serverManifest() {
        return new Manifest(Product.SERVER, Channel.BETA, 12, ISSUED, EXPIRES, List.of(
                server("26.3.1", Map.of(Platform.FABRIC, List.of("26.3"), Platform.PAPER, List.of("26.3"))),
                server("26.4.0-beta.2", Map.of(Platform.FABRIC, List.of("26.4", "26.4.1")))));
    }

    static TrustedKeys trusted() throws ReleaseException {
        return TrustedKeys.parse(TrustedKeys.line(TestKeys.CURRENT.getPublic()) + "\n"
                + TrustedKeys.line(TestKeys.NEXT.getPublic()) + "\n");
    }
}
