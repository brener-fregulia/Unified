package unified.release;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The public keys whose signatures count, and the check of a detached signature. A signature file is one line,
 * {@code unified-ed25519-v1 <key id> <base64 signature>}; the signature covers the exact bytes of the document. The
 * key id only selects a trusted key, it proves nothing.
 */
public final class TrustedKeys {
    static final String SCHEME = "unified-ed25519-v1";
    /** The current key and the next one, so a rotation never leaves installed products without a key. */
    static final int MAX_TRUSTED = 2;
    private static final Pattern LINE = Pattern.compile("(trusted|revoked) ([0-9a-f]{16}) ([A-Za-z0-9+/]{43}=)");
    private static final Pattern SIGNATURE = Pattern.compile(SCHEME + " ([0-9a-f]{16}) ([A-Za-z0-9+/]{86}==)\n");
    /** SubjectPublicKeyInfo header of an Ed25519 key (RFC 8410); the 32 key bytes follow. */
    private static final byte[] X509_PREFIX = HexFormat.of().parseHex("302a300506032b6570032100");

    private final Map<String, PublicKey> trusted = new LinkedHashMap<>();
    private final Set<String> revoked = new HashSet<>();

    private TrustedKeys() {
    }

    /** Trusts nothing: every verification fails. */
    public static TrustedKeys none() {
        return new TrustedKeys();
    }

    public static TrustedKeys parse(String text) throws ReleaseException {
        TrustedKeys keys = new TrustedKeys();
        for (String line : text.lines().toList()) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            Matcher m = LINE.matcher(line);
            Release.check(m.matches(), "invalid trusted-keys line: " + line);
            byte[] raw = Base64.getDecoder().decode(m.group(3));
            String id = keyId(raw);
            Release.check(id.equals(m.group(2)), "key id " + m.group(2) + " does not match its key (" + id + ")");
            Release.check(!keys.trusted.containsKey(id) && !keys.revoked.contains(id), "key " + id + " is listed twice");
            if (m.group(1).equals("revoked")) {
                keys.revoked.add(id);
            } else {
                keys.trusted.put(id, publicKey(raw));
            }
        }
        Release.check(keys.trusted.size() <= MAX_TRUSTED, "more than " + MAX_TRUSTED + " trusted keys");
        return keys;
    }

    public Set<String> trustedIds() {
        return Set.copyOf(trusted.keySet());
    }

    /** Returns the id of the trusted key that signed exactly {@code document}, or rejects it. */
    public String verify(byte[] document, byte[] signatureFile) throws ReleaseException {
        Matcher m = signatureFile.length > 256 ? null
                : SIGNATURE.matcher(new String(signatureFile, java.nio.charset.StandardCharsets.ISO_8859_1));
        Release.check(m != null && m.matches(), "malformed signature file");
        String id = m.group(1);
        Release.check(!revoked.contains(id), "signed by revoked key " + id);
        PublicKey key = trusted.get(id);
        Release.check(key != null, "signed by unknown key " + id);
        Release.check(verifies(key, document, Base64.getDecoder().decode(m.group(2))),
                "signature does not match the document");
        return id;
    }

    /** Wraps a raw signature as a signature file; rejects one that no trusted key made. */
    byte[] signatureFile(byte[] document, byte[] signature) throws ReleaseException {
        for (Map.Entry<String, PublicKey> key : trusted.entrySet()) {
            if (verifies(key.getValue(), document, signature)) {
                return (SCHEME + " " + key.getKey() + " " + Base64.getEncoder().encodeToString(signature) + "\n")
                        .getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            }
        }
        throw new ReleaseException("the private key is not one of the trusted keys " + trusted.keySet());
    }

    static String line(PublicKey key) {
        byte[] encoded = key.getEncoded();
        byte[] raw = Arrays.copyOfRange(encoded, X509_PREFIX.length, encoded.length);
        return "trusted " + keyId(raw) + " " + Base64.getEncoder().encodeToString(raw);
    }

    static String keyId(byte[] raw) {
        return sha256(raw).substring(0, 16);
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static PublicKey publicKey(byte[] raw) throws ReleaseException {
        byte[] encoded = Arrays.copyOf(X509_PREFIX, X509_PREFIX.length + raw.length);
        System.arraycopy(raw, 0, encoded, X509_PREFIX.length, raw.length);
        try {
            return KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(encoded));
        } catch (GeneralSecurityException e) {
            throw new ReleaseException("invalid Ed25519 public key", e);
        }
    }

    private static boolean verifies(PublicKey key, byte[] document, byte[] signature) {
        try {
            Signature ed25519 = Signature.getInstance("Ed25519");
            ed25519.initVerify(key);
            ed25519.update(document);
            return ed25519.verify(signature);
        } catch (GeneralSecurityException e) {
            return false; // a malformed signature or key point is simply not valid
        }
    }
}
