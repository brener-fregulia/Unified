package unified.release;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.EncryptedPrivateKeyInfo;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.PBEParameterSpec;

/**
 * The maintainer's signing key: an Ed25519 key in a passphrase-encrypted PKCS#8 PEM file (PBKDF2 with HMAC-SHA256,
 * AES-256), the standard form OpenSSL also reads. An unencrypted key is never written or read.
 */
final class PrivateKeys {
    static final int MIN_PASSPHRASE = 12;
    private static final String ENCRYPTION = "PBEWithHmacSHA256AndAES_256";
    private static final int ITERATIONS = 600_000;
    private static final String BEGIN = "-----BEGIN ENCRYPTED PRIVATE KEY-----";
    private static final String END = "-----END ENCRYPTED PRIVATE KEY-----";

    /** The object identifier 1.2.840.113549.1.5.13 (PBES2). */
    private static final byte[] PBES2 = HexFormat.of().parseHex("06092a864886f70d01050d");

    private PrivateKeys() {
    }

    static KeyPair generate() throws GeneralSecurityException {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    /** Creates a new file (never replaces one), readable by its owner only, and never inside a Git checkout. */
    static void write(Path file, PrivateKey key, char[] passphrase)
            throws IOException, GeneralSecurityException, ReleaseException {
        Release.check(passphrase.length >= MIN_PASSPHRASE, "the passphrase needs at least " + MIN_PASSPHRASE
                + " characters");
        for (Path dir = file.toAbsolutePath().normalize().getParent(); dir != null; dir = dir.getParent()) {
            Release.check(!Files.exists(dir.resolve(".git")), "refusing to write a private key inside a Git checkout: "
                    + dir);
        }
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[16];
        byte[] iv = new byte[16];
        random.nextBytes(salt);
        random.nextBytes(iv);
        Cipher cipher = Cipher.getInstance(ENCRYPTION);
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeyFactory.getInstance(ENCRYPTION).generateSecret(
                new PBEKeySpec(passphrase)), new PBEParameterSpec(salt, ITERATIONS, new IvParameterSpec(iv)));
        byte[] encrypted = der(0x30, der(0x30, PBES2, cipher.getParameters().getEncoded()),
                der(0x04, cipher.doFinal(key.getEncoded())));
        String pem = BEGIN + "\n" + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(encrypted) + "\n" + END
                + "\n";
        if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } else {
            Files.createFile(file);
        }
        Files.writeString(file, pem, StandardCharsets.US_ASCII, StandardOpenOption.TRUNCATE_EXISTING);
    }

    static PrivateKey read(Path file, char[] passphrase) throws IOException, ReleaseException {
        String pem = Files.readString(file, StandardCharsets.US_ASCII).strip();
        Release.check(pem.startsWith(BEGIN) && pem.endsWith(END), "not an encrypted PKCS#8 private key");
        try {
            EncryptedPrivateKeyInfo info = new EncryptedPrivateKeyInfo(Base64.getMimeDecoder().decode(
                    pem.substring(BEGIN.length(), pem.length() - END.length())));
            // For PBES2 the parameters' string form is the cipher name; accept only the one written above.
            Release.check(ENCRYPTION.equals(info.getAlgParameters().toString()),
                    "unsupported key encryption " + info.getAlgParameters());
            Cipher cipher = Cipher.getInstance(ENCRYPTION);
            cipher.init(Cipher.DECRYPT_MODE, SecretKeyFactory.getInstance(ENCRYPTION).generateSecret(
                    new PBEKeySpec(passphrase)), info.getAlgParameters());
            return KeyFactory.getInstance("Ed25519").generatePrivate(info.getKeySpec(cipher));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new ReleaseException("wrong passphrase or damaged key file", e);
        }
    }

    static byte[] sign(PrivateKey key, byte[] document) throws GeneralSecurityException {
        Signature ed25519 = Signature.getInstance("Ed25519");
        ed25519.initSign(key);
        ed25519.update(document);
        return ed25519.sign();
    }

    /**
     * One DER element. {@link EncryptedPrivateKeyInfo} cannot write this file: it re-encodes the parameters without
     * the HMAC-SHA256 identifier (seen on JDK 25 and 27), which makes the key unreadable for every reader.
     */
    private static byte[] der(int tag, byte[]... parts) {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            content.writeBytes(part);
        }
        int length = content.size();
        if (length > 255) {
            throw new IllegalArgumentException("DER element too long");
        }
        ByteArrayOutputStream element = new ByteArrayOutputStream();
        element.write(tag);
        if (length > 127) {
            element.write(0x81);
        }
        element.write(length);
        element.writeBytes(content.toByteArray());
        return element.toByteArray();
    }
}
