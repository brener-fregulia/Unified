package unified.qol.dev;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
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
import unified.update.Installation;
import unified.update.UpdateChecker;

/** UPD2: a signed manifest that offers one newer version, served from memory. The keys exist for one test run only. */
final class UpdateFixture {
    private final KeyPair trusted = key();
    private final KeyPair foreign = key();
    private final AtomicInteger requests = new AtomicInteger();
    private final UnifiedVersion installed;
    private final String minecraft;
    private final String newer;
    private final Path directory;
    private volatile boolean forged;

    UpdateFixture(UnifiedVersion installed, String minecraft, String newer) {
        this.installed = installed;
        this.minecraft = minecraft;
        this.newer = newer;
        try {
            this.directory = Files.createTempDirectory("unified-updates-test");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    Path directory() {
        return directory;
    }

    int requests() {
        return requests.get();
    }

    /** Whether answers are signed by a key that is not trusted. */
    void forge(boolean on) {
        forged = on;
    }

    UpdateChecker checker() {
        try {
            return new UpdateChecker(Optional.of(new Installation(Product.CLIENT, Platform.FABRIC, installed, minecraft,
                    25, 0, 0)), TrustedKeys.parse("trusted " + id(trusted) + " "
                            + Base64.getEncoder().encodeToString(raw(trusted))), names -> answer(names[0]), directory,
                    Clock.systemUTC(), (message, error) -> { });
        } catch (ReleaseException e) {
            throw new IllegalStateException(e);
        }
    }

    private byte[][] answer(String name) throws IOException {
        requests.incrementAndGet();
        try {
            Channel channel = Arrays.stream(Channel.values()).filter(c -> name.endsWith("-" + c.id() + ".json"))
                    .findFirst().orElseThrow();
            String file = "unified-client-" + newer + ".jar";
            Instant issued = Instant.now().truncatedTo(ChronoUnit.SECONDS);
            byte[] document = ReleaseJson.write(new Manifest(Product.CLIENT, channel, 1, issued,
                    issued.plus(Duration.ofDays(180)), List.of(new Release(Product.CLIENT, UnifiedVersion.parse(newer),
                            "0".repeat(40), 25, 1, 1, List.of(new Artifact(file, 1, "0".repeat(64),
                                    new TreeMap<>(Map.of(Platform.FABRIC, List.of(minecraft)))))))));
            KeyPair key = forged ? foreign : trusted;
            Signature signature = Signature.getInstance("Ed25519");
            signature.initSign(key.getPrivate());
            signature.update(document);
            return new byte[][] {document, ("unified-ed25519-v1 " + id(trusted) + " "
                    + Base64.getEncoder().encodeToString(signature.sign()) + "\n").getBytes(StandardCharsets.US_ASCII)};
        } catch (GeneralSecurityException | ReleaseException e) {
            throw new IOException(e);
        }
    }

    private static KeyPair key() {
        try {
            return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] raw(KeyPair key) {
        byte[] encoded = key.getPublic().getEncoded();
        return Arrays.copyOfRange(encoded, encoded.length - 32, encoded.length);
    }

    private static String id(KeyPair key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw(key))).substring(0, 16);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
