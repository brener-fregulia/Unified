package unified.update;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import unified.core.version.UnifiedVersion;
import unified.release.Artifact;
import unified.release.Channel;
import unified.release.Manifest;
import unified.release.Platform;
import unified.release.Product;
import unified.release.Release;
import unified.release.ReleaseException;
import unified.release.ReleaseJson;
import unified.release.TrustedKeys;

/** Signed fixtures made with throwaway keys generated for each test run; no key is ever stored. */
final class TestManifests {
    static final KeyPair KEY = key();
    static final KeyPair FOREIGN = key();
    static final Instant NOW = Instant.parse("2027-02-01T00:00:00Z");

    private TestManifests() {
    }

    private static KeyPair key() {
        try {
            return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new AssertionError(e);
        }
    }

    static TrustedKeys trusted() {
        try {
            return TrustedKeys.parse("trusted " + id(KEY) + " " + Base64.getEncoder().encodeToString(raw(KEY)));
        } catch (ReleaseException e) {
            throw new AssertionError(e);
        }
    }

    private static byte[] raw(KeyPair key) {
        byte[] encoded = key.getPublic().getEncoded();
        return Arrays.copyOfRange(encoded, encoded.length - 32, encoded.length);
    }

    private static String id(KeyPair key) {
        return sha256(raw(key)).substring(0, 16);
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (GeneralSecurityException e) {
            throw new AssertionError(e);
        }
    }

    static byte[] sign(KeyPair key, byte[] document) {
        try {
            Signature signature = Signature.getInstance("Ed25519");
            signature.initSign(key.getPrivate());
            signature.update(document);
            return ("unified-ed25519-v1 " + id(key) + " " + Base64.getEncoder().encodeToString(signature.sign()) + "\n")
                    .getBytes(StandardCharsets.US_ASCII);
        } catch (GeneralSecurityException e) {
            throw new AssertionError(e);
        }
    }

    static byte[][] signed(Manifest manifest) {
        try {
            byte[] document = ReleaseJson.write(manifest);
            return new byte[][] {document, sign(KEY, document)};
        } catch (ReleaseException e) {
            throw new AssertionError(e);
        }
    }

    static Manifest client(Channel channel, long sequence, Release... releases) {
        return new Manifest(Product.CLIENT, channel, sequence, NOW.minus(Duration.ofDays(10)),
                NOW.plus(Duration.ofDays(170)), List.of(releases));
    }

    static Release release(Product product, String version, int java, int protocol,
            Map<Platform, List<String>> platforms) {
        String file = product.id() + "-" + version + ".jar";
        return new Release(product, UnifiedVersion.parse(version), "0123456789abcdef0123456789abcdef01234567", java,
                protocol, protocol, List.of(new Artifact(file, 1000,
                        sha256(file.getBytes(StandardCharsets.UTF_8)), new TreeMap<>(platforms))));
    }

    static Release client(String version, String... minecraft) {
        return release(Product.CLIENT, version, 25, 1, Map.of(Platform.FABRIC, List.of(minecraft)));
    }
}
