package unified.release;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ReleaseJsonTest {
    static byte[] golden(String name) throws IOException {
        try (InputStream in = ReleaseJsonTest.class.getResourceAsStream(name)) {
            return in.readAllBytes();
        }
    }

    /** The committed bytes and signature: any change of the format or of the generator shows here. */
    @Test
    void generationIsDeterministicAndMatchesTheCommittedFixture() throws Exception {
        byte[] bytes = ReleaseJson.write(Fixtures.serverManifest());
        assertEquals(new String(golden("unified-server-beta.json"), StandardCharsets.UTF_8),
                new String(bytes, StandardCharsets.UTF_8));
        assertEquals(Fixtures.serverManifest(), ReleaseJson.readManifest(bytes));
        byte[] signature = Fixtures.trusted().signatureFile(bytes, PrivateKeys.sign(TestKeys.CURRENT.getPrivate(), bytes));
        assertArrayEquals(golden("unified-server-beta.json.sig"), signature);
    }

    @Test
    void releaseDescriptorRoundTrips() throws Exception {
        Release release = Fixtures.client("1.21.11.0", "1.21.11");
        assertEquals(release, ReleaseJson.readRelease(ReleaseJson.write(release)));
    }

    /** A product must keep reading manifests that name Minecraft releases published after it. */
    @Test
    void unknownFutureMinecraftReleasesAreReadable() throws Exception {
        Release release = Fixtures.client("27.1.0", "27.1", "27.1.1");
        assertEquals(release, ReleaseJson.readRelease(ReleaseJson.write(release)));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "\"format\": 1|\"format\": 2",
        "\"format\": 1|\"format\": 1.0",
        "\"sequence\": 12|\"sequence\": 0",
        "\"sequence\": 12|\"sequence\": \"12\"",
        "\"sequence\": 12|\"sequence\": 12, \"sequence\": 12",
        "\"sequence\": 12|\"sequence\": 12, \"extra\": true",
        "\"sequence\": 12,|",
        "\"channel\": \"beta\"|\"channel\": \"stable\"",
        "\"channel\": \"beta\"|\"channel\": \"nightly\"",
        "\"product\": \"unified-server\"|\"product\": \"unified-client\"",
        "\"product\": \"unified-server\"|\"product\": \"unified-server-paper\"",
        "2027-01-10T12:00:00Z|2027-01-10T12:00:00.5Z",
        "2027-01-10T12:00:00Z|2028-01-10T12:00:00Z",
        "2027-07-09T12:00:00Z|2029-07-09T12:00:00Z",
        "26.4.0-beta.2|26.4.0-alpha.2",
        "26.4.0-beta.2|26.4.0-SNAPSHOT",
        "26.4.0-beta.2|26.4.0-beta.02",
        "0123456789abcdef0123456789abcdef01234567|0123456",
        "\"java\": 25|\"java\": 8",
        "\"max\": 1|\"max\": 0",
        "\"size\": 834677|\"size\": -1",
        "\"size\": 834677|\"size\": 9223372036854775807",
        "\"paper\": [|\"spigot\": [",
        "\"26.4.1\"|\"26.4\"",
        "\"26.4.1\"|\"26.5-pre1\"",
        "https://github.com/brener-fregulia/Unified/releases/download|https://github.com/someone-else/Unified/releases/download",
        "https://github.com/brener-fregulia/Unified/releases/tag|http://github.com/brener-fregulia/Unified/releases/tag",
        "\"file\": \"unified-server-26.3.1.jar\"|\"file\": \"../unified-server-26.3.1.jar\"",
        "\"file\": \"unified-server-26.3.1.jar\"|\"file\": \"unified-server-26.3.1-forge.jar\"",
        "\"format\"|/* comment */ \"format\"",
    })
    void malformedOrInconsistentMetadataIsRejected(String from, String to) throws Exception {
        String valid = new String(ReleaseJson.write(Fixtures.serverManifest()), StandardCharsets.UTF_8);
        assertTrue(valid.contains(from), from);
        byte[] changed = valid.replaceFirst(java.util.regex.Pattern.quote(from),
                java.util.regex.Matcher.quoteReplacement(to == null ? "" : to)).getBytes(StandardCharsets.UTF_8);
        assertThrows(ReleaseException.class, () -> ReleaseJson.readManifest(changed));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "{", "{}", "\"text\"", "{\"format\":1}", "{\"format\":{}}", "\u0000",
        "{\"format\":1,\"product\":[]}", "[[[[[[[[[["})
    void garbageIsRejected(String text) {
        assertThrows(ReleaseException.class, () -> ReleaseJson.readManifest(text.getBytes(StandardCharsets.UTF_8)));
        assertThrows(ReleaseException.class, () -> ReleaseJson.readRelease(text.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void whitespaceTrailingContentAndOversizeAreRejected() throws Exception {
        byte[] valid = ReleaseJson.write(Fixtures.serverManifest());
        for (String suffix : List.of(" ", "{}", "\n", " ".repeat(ReleaseJson.MAX_BYTES))) {
            byte[] changed = (new String(valid, StandardCharsets.UTF_8) + suffix).getBytes(StandardCharsets.UTF_8);
            assertThrows(ReleaseException.class, () -> ReleaseJson.readManifest(changed));
        }
    }

    @Test
    void aManifestOverTheUpdateCheckLimitCannotBeGenerated() {
        List<Release> many = new ArrayList<>();
        for (int revision = 0; revision < 200; revision++) {
            many.add(Fixtures.client("26.4." + revision, "26.4"));
        }
        Manifest manifest = new Manifest(Product.CLIENT, Channel.STABLE, 1, Fixtures.ISSUED, Fixtures.EXPIRES, many);
        assertThrows(ReleaseException.class, () -> ReleaseJson.write(manifest));
    }

    @Test
    void theSuccessorKeepsPublishedReleasesImmutable() throws Exception {
        Manifest first = new Manifest(Product.CLIENT, Channel.STABLE, 1, Fixtures.ISSUED, Fixtures.EXPIRES,
                List.of(Fixtures.client("26.4.0", "26.4")));
        Manifest next = new Manifest(Product.CLIENT, Channel.STABLE, 2, Fixtures.ISSUED.plus(Duration.ofDays(1)),
                Fixtures.EXPIRES, List.of(Fixtures.client("26.4.0", "26.4"), Fixtures.client("26.4.1", "26.4")));
        next.validateAfter(first);
        // The same version with other metadata: a republished file.
        Manifest changed = new Manifest(Product.CLIENT, Channel.STABLE, 2, Fixtures.ISSUED, Fixtures.EXPIRES,
                List.of(Fixtures.client("26.4.0", "26.4", "26.4.1")));
        assertThrows(ReleaseException.class, () -> changed.validateAfter(first));
        assertThrows(ReleaseException.class, () -> first.validateAfter(first));
        assertThrows(ReleaseException.class, () -> Fixtures.serverManifest().validateAfter(first));
        // Withdrawing a release is allowed: it is simply no longer listed.
        new Manifest(Product.CLIENT, Channel.STABLE, 3, next.issued(), Fixtures.EXPIRES, List.of()).validateAfter(next);
    }

    @Test
    void aReleaseMustListItsOwnMinecraftTarget() {
        assertThrows(ReleaseException.class, () -> ReleaseJson.write(Fixtures.client("26.4.0", "26.4.1")));
        assertThrows(ReleaseException.class, () -> ReleaseJson.write(Fixtures.server("26.4.0", Map.of())));
    }
}
