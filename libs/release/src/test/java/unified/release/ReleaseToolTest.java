package unified.release;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The whole offline procedure through the command line, with a key generated for the test and thrown away. */
class ReleaseToolTest {
    private static final String PASSPHRASE = "disposable passphrase";

    @TempDir
    private Path dir;
    private String output;
    private String typed = PASSPHRASE;

    private int run(String... args) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        int code = new ReleaseTool(out, prompt -> typed.toCharArray()).run(args, out);
        output = bytes.toString(StandardCharsets.UTF_8);
        return code;
    }

    private void passes(String... args) {
        assertEquals(0, run(args), () -> output);
    }

    private void rejects(String reason, String... args) {
        assertEquals(1, run(args), () -> output);
        assertTrue(output.contains(reason), output);
    }

    private String at(String name) {
        return dir.resolve(name).toString();
    }

    private void jar(String name, Map<String, String> entries) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(dir.resolve(name)))) {
            for (Map.Entry<String, String> entry : new TreeMap<>(entries).entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    private String[] describe(String version, String jar, String platforms, String out) {
        return new String[] {"describe", "--product", "unified-server", "--version", version, "--commit",
            Fixtures.COMMIT, "--java", "25", "--protocol", "1-1", "--jar", at(jar) + "=" + platforms, "--out", at(out)};
    }

    @BeforeEach
    void universalServer() throws IOException {
        jar("unified-server-26.3.0.jar", Map.of("fabric.mod.json", "{\"version\":\"26.3.0\"}", "paper-plugin.yml",
                "name: UnifiedServer\nversion: '26.3.0'\n", "META-INF/unified/server-platforms.properties",
                "fabric.minecraft=26.3\npaper.minecraft=26.3\n"));
    }

    @Test
    void theWholeProcedureAndItsRejections() throws Exception {
        passes(describe("26.3.0", "unified-server-26.3.0.jar", "fabric:26.3;paper:26.3", "server.release.json"));
        passes("manifest", "--product", "unified-server", "--channel", "stable", "--issued", "2027-01-10T12:00:00Z",
                "--expires", "2027-07-09T12:00:00Z", "--first", "yes", "--release", at("server.release.json"), "--out",
                at("unified-server-stable.json"));

        passes("keygen", "--out", at("key.pem"));
        Files.writeString(dir.resolve("trusted.txt"), output.lines().filter(l -> l.startsWith("trusted ")).findFirst()
                .orElseThrow() + "\n");
        String pem = Files.readString(dir.resolve("key.pem"));
        assertTrue(pem.startsWith("-----BEGIN ENCRYPTED PRIVATE KEY-----"));
        if (dir.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(dir.resolve("key.pem"))));
        }
        assertEquals(2, run("keygen", "--out", at("key.pem")), "an existing key is never replaced");
        assertEquals(pem, Files.readString(dir.resolve("key.pem")));

        String[] sign = {"sign", "--file", at("unified-server-stable.json"), "--key", at("key.pem"), "--trusted",
            at("trusted.txt")};
        typed = "not the passphrase";
        rejects("wrong passphrase", sign);
        typed = PASSPHRASE;
        passes(sign);
        assertEquals(2, run(sign), "an existing signature is never replaced");

        String[] verify = {"verify", "--file", at("unified-server-stable.json"), "--trusted", at("trusted.txt"),
            "--product", "unified-server", "--channel", "stable", "--at", "2027-02-01T00:00:00Z", "--artifacts",
            dir.toString()};
        passes(verify);
        assertTrue(output.endsWith("VERIFIED\n"), output);

        // One changed byte in the published file, then a missing file.
        Path jar = dir.resolve("unified-server-26.3.0.jar");
        byte[] bytes = Files.readAllBytes(jar);
        bytes[bytes.length / 2] ^= 1;
        Files.write(jar, bytes);
        rejects("SHA-256 does not match", verify);
        assertFalse(output.contains("VERIFIED"), output);
        Files.write(jar, new byte[] {1});
        rejects("size 1", verify);
        Files.delete(jar);
        rejects("missing", verify);

        // The committed production list trusts nobody, so the same files fail closed there.
        verify[4] = Path.of(System.getProperty("unified.rootDir"), "libs/release/keys/trusted-keys.txt").toString();
        rejects("unknown key", verify);
    }

    @Test
    void aKeyThatIsNotTrustedCannotProduceASignatureFile() throws Exception {
        Files.write(dir.resolve("m.json"), ReleaseJson.write(Fixtures.serverManifest()));
        Files.writeString(dir.resolve("trusted.txt"), TrustedKeys.line(TestKeys.CURRENT.getPublic()) + "\n");
        passes("keygen", "--out", at("other.pem"));
        rejects("not one of the trusted keys", "sign", "--file", at("m.json"), "--key", at("other.pem"), "--trusted",
                at("trusted.txt"));
        assertFalse(Files.exists(dir.resolve("m.json.sig")));
    }

    @Test
    void privateKeysStayOutOfGitCheckoutsAndNeedARealPassphrase() throws Exception {
        Files.createDirectories(dir.resolve("repo/.git"));
        Files.createDirectories(dir.resolve("repo/keys"));
        rejects("Git checkout", "keygen", "--out", at("repo/keys/key.pem"));
        typed = "short";
        rejects("at least", "keygen", "--out", at("key.pem"));
    }

    /** What a JAR says about itself must match what the maintainer claims. */
    @Test
    void describeRejectsClaimsTheJarDoesNotSupport() throws Exception {
        String jar = "unified-server-26.3.0.jar";
        rejects("validated on paper [26.3], not null", describe("26.3.0", jar, "fabric:26.3", "a.json"));
        rejects("validated on", describe("26.3.0", jar, "fabric:26.3;paper:26.3,26.4", "a.json"));
        rejects("descriptor says version", describe("26.3.1", jar, "fabric:26.3;paper:26.3", "a.json"));
        rejects("unknown Minecraft release", describe("26.3.0", jar, "fabric:26.3;paper:26.9", "a.json"));
        rejects("supports", describe("26.3.0", jar, "fabric:26.3;paper:26.3;forge:26.3", "a.json"));
        // 26.4: the Paper descriptor is in the JAR, but Paper is not validated there.
        jar("unified-server-26.4.0.jar", Map.of("fabric.mod.json", "{\"version\":\"26.4.0\"}", "paper-plugin.yml",
                "version: '26.4.0'\n", "META-INF/unified/server-platforms.properties",
                "fabric.minecraft=26.4\npaper.minecraft=\n"));
        passes(describe("26.4.0", "unified-server-26.4.0.jar", "fabric:26.4", "b.json"));
        rejects("supports [FABRIC], not [FABRIC, PAPER]", describe("26.4.0", "unified-server-26.4.0.jar", "fabric:26.4;paper:26.4", "c.json"));
        assertFalse(Files.exists(dir.resolve("a.json")));
    }

    @Test
    void usageErrorsAreReported() {
        rejects("command is required");
        rejects("unknown command", "publish");
        rejects("needs a value", "sign", "--file");
        rejects("--product is required", "manifest", "--first", "yes");
    }
}
