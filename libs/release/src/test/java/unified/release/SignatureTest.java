package unified.release;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SignatureTest {
    private byte[] document;
    private byte[] signature;
    private TrustedKeys keys;

    @BeforeEach
    void sign() throws Exception {
        document = ReleaseJson.write(Fixtures.serverManifest());
        keys = Fixtures.trusted();
        signature = signed(TestKeys.CURRENT, document);
    }

    /** A signature file by any key, trusted or not. */
    private static byte[] signed(KeyPair key, byte[] document) throws Exception {
        return TrustedKeys.parse(TrustedKeys.line(key.getPublic())).signatureFile(document,
                PrivateKeys.sign(key.getPrivate(), document));
    }

    private Manifest open(byte[] doc, byte[] sig, Instant now, long minimum) throws ReleaseException {
        return SignedManifest.open(doc, sig, keys, Product.SERVER, Channel.BETA, now, minimum);
    }

    private void rejected(String reason, byte[] doc, byte[] sig, Instant now, long minimum) {
        ReleaseException e = assertThrows(ReleaseException.class, () -> open(doc, sig, now, minimum));
        assertTrue(e.getMessage().contains(reason), e.getMessage());
    }

    @Test
    void currentAndNextKeysAreAccepted() throws Exception {
        assertEquals(Fixtures.serverManifest(), open(document, signature, Fixtures.NOW, 12));
        assertEquals(Fixtures.serverManifest(), open(document, signed(TestKeys.NEXT, document), Fixtures.NOW, 0));
    }

    @Test
    void everySingleBitOfDocumentAndSignatureCounts() {
        for (int i = 0; i < document.length; i++) {
            byte[] changed = document.clone();
            changed[i] ^= 1;
            rejected("signature does not match", changed, signature, Fixtures.NOW, 0);
        }
        for (int i = 0; i < signature.length; i++) {
            byte[] changed = signature.clone();
            changed[i] ^= 1;
            assertThrows(ReleaseException.class, () -> open(document, changed, Fixtures.NOW, 0));
        }
    }

    @Test
    void malformedSignatureFilesAreRejected() {
        String line = new String(signature, StandardCharsets.US_ASCII);
        for (String text : new String[] {"", line.strip(), line + line, line + "\n", " " + line,
            line.replace("ed25519", "none"), line.replace("\n", "\r\n"), "x".repeat(10_000)}) {
            rejected("malformed signature", document, text.getBytes(StandardCharsets.US_ASCII), Fixtures.NOW, 0);
        }
    }

    @Test
    void foreignRevokedAndMissingKeysAreRejected() throws Exception {
        rejected("unknown key", document, signed(TestKeys.FOREIGN, document), Fixtures.NOW, 0);
        // A foreign signature under a trusted key's id does not help.
        String foreign = new String(signed(TestKeys.FOREIGN, document), StandardCharsets.US_ASCII);
        String id = new String(signature, StandardCharsets.US_ASCII).split(" ")[1];
        rejected("does not match", document, foreign.replace(foreign.split(" ")[1], id)
                .getBytes(StandardCharsets.US_ASCII), Fixtures.NOW, 0);
        String revoked = TrustedKeys.line(TestKeys.CURRENT.getPublic()).replace("trusted", "revoked");
        keys = TrustedKeys.parse(revoked + "\n" + TrustedKeys.line(TestKeys.NEXT.getPublic()));
        rejected("revoked key", document, signature, Fixtures.NOW, 0);
        open(document, signed(TestKeys.NEXT, document), Fixtures.NOW, 0);
        keys = TrustedKeys.parse("# none\n");
        rejected("unknown key", document, signature, Fixtures.NOW, 0);
    }

    @Test
    void anotherProductOrChannelAnOldSequenceAndWrongTimesAreRejected() {
        assertThrows(ReleaseException.class, () -> SignedManifest.open(document, signature, keys, Product.CLIENT,
                Channel.BETA, Fixtures.NOW, 0));
        assertThrows(ReleaseException.class, () -> SignedManifest.open(document, signature, keys, Product.SERVER,
                Channel.STABLE, Fixtures.NOW, 0));
        rejected("older than 13", document, signature, Fixtures.NOW, 13);
        rejected("expired", document, signature, Fixtures.EXPIRES, 0);
        rejected("future", document, signature, Fixtures.ISSUED.minusSeconds(86_401), 0);
    }

    /** A validly signed document that breaks the format is still rejected. */
    @Test
    void signedButMalformedMetadataIsRejected() throws Exception {
        byte[] bad = "{\"format\": 1}\n".getBytes(StandardCharsets.UTF_8);
        rejected("malformed release metadata", bad, signed(TestKeys.CURRENT, bad), Fixtures.NOW, 0);
        byte[] descriptor = ReleaseJson.write(Fixtures.client("26.4.0", "26.4"));
        rejected("malformed release metadata", descriptor, signed(TestKeys.CURRENT, descriptor), Fixtures.NOW, 0);
    }

    @Test
    void trustedKeyFilesAreStrict() {
        String current = TrustedKeys.line(TestKeys.CURRENT.getPublic());
        String next = TrustedKeys.line(TestKeys.NEXT.getPublic());
        String foreign = TrustedKeys.line(TestKeys.FOREIGN.getPublic());
        for (String text : new String[] {current + "\n" + current, current + "\n" + current.replace("trusted", "revoked"),
            current + "\n" + next + "\n" + foreign, "trusted 0000000000000000 " + current.split(" ")[2], "trust me"}) {
            assertThrows(ReleaseException.class, () -> TrustedKeys.parse(text), text);
        }
        assertEquals(Set.of(), assertParses("\n# comment\n").trustedIds());
    }

    private static TrustedKeys assertParses(String text) {
        try {
            return TrustedKeys.parse(text);
        } catch (ReleaseException e) {
            throw new AssertionError(e);
        }
    }
}
