package unified.release;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The committed trusted-keys file is valid and never trusts one of the public test keys. */
class ProductionKeysTest {
    @Test
    void theTestKeysAreNeverTrusted() throws Exception {
        String text = Files.readString(Path.of(System.getProperty("unified.rootDir"), "libs/release/keys/trusted-keys.txt"));
        TrustedKeys.parse(text);
        for (KeyPair key : List.of(TestKeys.CURRENT, TestKeys.NEXT, TestKeys.FOREIGN)) {
            assertFalse(text.contains(TrustedKeys.line(key.getPublic()).split(" ")[2]));
        }
    }
}
