package unified.release;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.NamedParameterSpec;

/**
 * Disposable keys whose seeds are the SHA-256 of a public sentence: anyone can rebuild them, so they can never be
 * production keys ({@link ProductionKeysTest} rejects them), and no key file is stored in the repository.
 */
final class TestKeys {
    static final KeyPair CURRENT = key("current");
    static final KeyPair NEXT = key("next");
    static final KeyPair FOREIGN = key("foreign");

    private TestKeys() {
    }

    private static KeyPair key(String name) {
        try {
            byte[] seed = MessageDigest.getInstance("SHA-256").digest(
                    ("Unified disposable test key, never for production: " + name).getBytes(StandardCharsets.UTF_8));
            KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
            generator.initialize(NamedParameterSpec.ED25519, new Seed(seed));
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new AssertionError(e);
        }
    }

    private static final class Seed extends SecureRandom {
        private static final long serialVersionUID = 1L;
        private final byte[] seed;

        Seed(byte[] seed) {
            this.seed = seed;
        }

        @Override
        public void nextBytes(byte[] bytes) {
            System.arraycopy(seed, 0, bytes, 0, bytes.length);
        }
    }
}
