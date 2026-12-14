package unified.server.paper.boot;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** R4-S1 Q-U6: cold and warm starts, corruption repair, integrity rejection, unsafe paths and concurrency. */
class NestedLibrariesTest {
    @TempDir
    Path temp;

    static final byte[] PROTOCOL = "protocol library bytes".repeat(500).getBytes(StandardCharsets.UTF_8);
    static final byte[] COMMON = "server common bytes".repeat(300).getBytes(StandardCharsets.UTF_8);
    static final String PROTOCOL_NAME = "unified-protocol-1.0.0.jar";
    static final String COMMON_NAME = "unified-server-common-1.0.0.jar";
    final List<String> log = new ArrayList<>();

    static String sha(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    static String manifest(Map<String, byte[]> libs, Map<String, String> platforms) throws Exception {
        StringBuilder text = new StringBuilder("# test manifest\n");
        for (var e : libs.entrySet()) {
            text.append(sha(e.getValue())).append(' ').append(e.getValue().length).append(' ').append(e.getKey())
                    .append(' ').append(platforms.get(e.getKey())).append('\n');
        }
        return text.toString();
    }

    /** An outer JAR; {@code nested} are the real entries, {@code manifest} the manifest text (null: none). */
    Path jar(String file, Map<String, byte[]> nested, String manifest) throws IOException {
        Path path = temp.resolve(file);
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(path))) {
            if (manifest != null) {
                out.putNextEntry(new ZipEntry(NestedLibraries.MANIFEST));
                out.write(manifest.getBytes(StandardCharsets.UTF_8));
            }
            for (var e : nested.entrySet()) {
                out.putNextEntry(new ZipEntry(NestedLibraries.NESTED_DIR + e.getKey()));
                out.write(e.getValue());
            }
        }
        return path;
    }

    Map<String, byte[]> libs() {
        Map<String, byte[]> libs = new LinkedHashMap<>();
        libs.put(PROTOCOL_NAME, PROTOCOL);
        libs.put(COMMON_NAME, COMMON);
        return libs;
    }

    Path goodJar() throws Exception {
        return jar("good.jar", libs(), manifest(libs(), Map.of(PROTOCOL_NAME, "paper,fabric", COMMON_NAME, "fabric")));
    }

    Path data() {
        return temp.resolve("data");
    }

    List<NestedLibraries.Prepared> prepare(Path jar) throws NestedLibraries.LibraryException {
        return NestedLibraries.prepare(jar, data(), "paper", log::add);
    }

    Path cache() {
        return data().resolve(NestedLibraries.CACHE_DIR);
    }

    List<String> cacheFiles() throws IOException {
        try (Stream<Path> files = Files.list(cache())) {
            return files.map(p -> p.getFileName().toString()).filter(n -> !n.equals(NestedLibraries.LOCK_FILE))
                    .sorted().toList();
        }
    }

    @Test
    void coldStartExtractsOnlyThePaperLibraryVerified() throws Exception {
        List<NestedLibraries.Prepared> prepared = prepare(goodJar());
        assertEquals(1, prepared.size());
        assertFalse(prepared.get(0).reused());
        assertEquals(PROTOCOL_NAME, prepared.get(0).library().name());
        assertArrayEquals(PROTOCOL, Files.readAllBytes(prepared.get(0).path()));
        assertEquals(List.of(prepared.get(0).library().cacheName()), cacheFiles());
        assertTrue(prepared.get(0).library().cacheName().startsWith("unified-protocol-1.0.0-" + sha(PROTOCOL).substring(0, 16)));
    }

    @Test
    void warmStartReusesTheVerifiedFileWithoutWriting() throws Exception {
        Path jar = goodJar();
        Path file = prepare(jar).get(0).path();
        FileTime old = FileTime.fromMillis(1_000_000_000L);
        Files.setLastModifiedTime(file, old);
        Object key = Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes.class).fileKey();
        NestedLibraries.Prepared warm = prepare(jar).get(0);
        assertTrue(warm.reused());
        assertEquals(old, Files.getLastModifiedTime(file));
        assertEquals(key, Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes.class).fileKey());
        assertTrue(log.get(log.size() - 1).contains("reused"));
    }

    @Test
    void truncatedCacheIsRepairedAtomically() throws Exception {
        Path jar = goodJar();
        Path file = prepare(jar).get(0).path();
        Files.write(file, new byte[] {1, 2, 3});
        NestedLibraries.Prepared repaired = prepare(jar).get(0);
        assertFalse(repaired.reused());
        assertArrayEquals(PROTOCOL, Files.readAllBytes(file));
        assertEquals(1, cacheFiles().size());
    }

    @Test
    void sameSizeCorruptionIsRepaired() throws Exception {
        Path jar = goodJar();
        Path file = prepare(jar).get(0).path();
        byte[] corrupt = PROTOCOL.clone();
        corrupt[corrupt.length / 2] ^= 0x55;
        Files.write(file, corrupt);
        assertFalse(prepare(jar).get(0).reused());
        assertArrayEquals(PROTOCOL, Files.readAllBytes(file));
    }

    @Test
    void tamperedNestedEntryIsRejectedBeforeTheCacheChanges() throws Exception {
        Path good = goodJar();
        Path file = prepare(good).get(0).path();
        byte[] before = Files.readAllBytes(file);
        Map<String, byte[]> tampered = libs();
        byte[] bad = PROTOCOL.clone();
        bad[0] ^= 1;
        tampered.put(PROTOCOL_NAME, bad);
        Path jar = jar("tampered.jar", tampered, manifest(libs(), Map.of(PROTOCOL_NAME, "paper", COMMON_NAME, "fabric")));
        var e = assertThrows(NestedLibraries.LibraryException.class, () -> prepare(jar));
        assertTrue(e.getMessage().contains("does not match the manifest"), e.getMessage());
        assertArrayEquals(before, Files.readAllBytes(file));
        assertEquals(1, cacheFiles().size());
    }

    @Test
    void tamperedFirstStartCreatesNoCache() throws Exception {
        Map<String, byte[]> tampered = libs();
        tampered.put(PROTOCOL_NAME, "short".getBytes(StandardCharsets.UTF_8));
        Path jar = jar("tampered.jar", tampered, manifest(libs(), Map.of(PROTOCOL_NAME, "paper", COMMON_NAME, "fabric")));
        assertThrows(NestedLibraries.LibraryException.class, () -> prepare(jar));
        assertFalse(Files.exists(cache()));
    }

    @Test
    void missingManifestExtraAndMissingLibrariesAreRejected() throws Exception {
        assertThrows(NestedLibraries.LibraryException.class, () -> prepare(jar("none.jar", libs(), null)));
        Map<String, byte[]> extra = libs();
        extra.put("intruder-1.0.jar", new byte[] {1});
        var e = assertThrows(NestedLibraries.LibraryException.class, () -> prepare(jar("extra.jar", extra,
                manifest(libs(), Map.of(PROTOCOL_NAME, "paper", COMMON_NAME, "fabric")))));
        assertTrue(e.getMessage().contains("not in the manifest"), e.getMessage());
        Map<String, byte[]> missing = libs();
        missing.remove(COMMON_NAME);
        e = assertThrows(NestedLibraries.LibraryException.class, () -> prepare(jar("missing.jar", missing,
                manifest(libs(), Map.of(PROTOCOL_NAME, "paper", COMMON_NAME, "fabric")))));
        assertTrue(e.getMessage().contains("is not nested"), e.getMessage());
        assertFalse(Files.exists(cache()));
    }

    @Test
    void unsafeManifestNamesAreRejected() throws Exception {
        String sha = sha(PROTOCOL);
        for (String name : List.of("../evil.jar", "/abs.jar", "dir/x.jar", "a\\b.jar", "..jar", ".hidden.jar", "x.zip")) {
            assertThrows(NestedLibraries.LibraryException.class,
                    () -> NestedLibraries.parseManifest(sha + " 10 " + name + " paper"), name);
        }
        assertThrows(NestedLibraries.LibraryException.class,
                () -> NestedLibraries.parseManifest(sha + " 10 a.jar paper\n" + sha + " 10 a.jar paper"));
        assertThrows(NestedLibraries.LibraryException.class, () -> NestedLibraries.parseManifest("XYZ 10 a.jar paper"));
        assertThrows(NestedLibraries.LibraryException.class, () -> NestedLibraries.parseManifest(sha + " -1 a.jar paper"));
        assertThrows(NestedLibraries.LibraryException.class, () -> NestedLibraries.parseManifest("# nothing"));
    }

    @Test
    void symbolicLinksAreRejected() throws Exception {
        Path jar = goodJar();
        Path elsewhere = Files.createDirectories(temp.resolve("elsewhere"));
        Files.createDirectories(data());
        Files.createSymbolicLink(cache(), elsewhere);
        assertThrows(NestedLibraries.LibraryException.class, () -> prepare(jar));
        Files.delete(cache());
        Path file = prepare(jar).get(0).path();
        Files.delete(file);
        Path victim = Files.writeString(temp.resolve("victim.txt"), "keep");
        Files.createSymbolicLink(file, victim);
        var e = assertThrows(NestedLibraries.LibraryException.class, () -> prepare(jar));
        assertTrue(e.getMessage().contains("not a regular file"), e.getMessage());
        assertEquals("keep", Files.readString(victim));
    }

    @Test
    void interruptedWriteLeavesTheDestinationAndIgnoresAbandonedFiles() throws Exception {
        Path jar = goodJar();
        Path file = prepare(jar).get(0).path();
        Files.write(file, new byte[] {9});
        Path abandoned = Files.writeString(cache().resolve("." + file.getFileName() + ".dead.tmp"), "partial");
        var e = assertThrows(NestedLibraries.LibraryException.class, () -> NestedLibraries.prepare(jar, data(),
                "paper", log::add, in -> new FilterInputStream(in) {
                    int reads;

                    @Override
                    public int read(byte[] b, int off, int len) throws IOException {
                        if (++reads > 1) {
                            throw new IOException("simulated interruption");
                        }
                        return super.read(b, off, Math.min(len, 100));
                    }
                }));
        assertTrue(e.getMessage().contains("simulated interruption"), e.getMessage());
        assertArrayEquals(new byte[] {9}, Files.readAllBytes(file));
        assertTrue(Files.exists(abandoned));
        assertEquals(2, cacheFiles().size());
        // The next normal start repairs the file and still leaves the abandoned one alone.
        assertFalse(prepare(jar).get(0).reused());
        assertArrayEquals(PROTOCOL, Files.readAllBytes(file));
        assertTrue(Files.exists(abandoned));
    }

    @Test
    void deniedReplacementFailsClosed() throws Exception {
        Path jar = goodJar();
        Path file = prepare(jar).get(0).path();
        Files.write(file, new byte[] {7});
        Files.setPosixFilePermissions(cache(), PosixFilePermissions.fromString("r-xr-xr-x"));
        try {
            var e = assertThrows(NestedLibraries.LibraryException.class, () -> prepare(jar));
            assertTrue(e.getMessage().contains("cannot read") || e.getMessage().contains("denied")
                    || e.getMessage().contains(".tmp"), e.getMessage());
            assertArrayEquals(new byte[] {7}, Files.readAllBytes(file));
        } finally {
            Files.setPosixFilePermissions(cache(), PosixFilePermissions.fromString("rwxr-xr-x"));
        }
    }

    @Test
    void competingStartsInOneProcessPublishOneVerifiedCopy() throws Exception {
        Path jar = goodJar();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<List<NestedLibraries.Prepared>>> results = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                Callable<List<NestedLibraries.Prepared>> start = () -> NestedLibraries.prepare(jar, data(), "paper", s -> { });
                results.add(pool.submit(start));
            }
            int written = 0;
            for (var r : results) {
                if (!r.get().get(0).reused()) written++;
            }
            assertEquals(1, written);
        } finally {
            pool.shutdownNow();
        }
        assertEquals(1, cacheFiles().size());
        assertArrayEquals(PROTOCOL, Files.readAllBytes(cache().resolve(cacheFiles().get(0))));
    }

    @Test
    void competingProcessesPublishOneVerifiedCopy() throws Exception {
        Path jar = goodJar();
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        List<Process> processes = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            processes.add(new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                    CompetingStart.class.getName(), jar.toString(), data().toString())
                    .redirectErrorStream(true).start());
        }
        int written = 0;
        for (Process p : processes) {
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertEquals(0, p.waitFor(), out);
            if (out.contains("written")) written++;
        }
        assertEquals(1, written);
        assertEquals(1, cacheFiles().size());
        assertArrayEquals(PROTOCOL, Files.readAllBytes(cache().resolve(cacheFiles().get(0))));
    }

    /** A separate JVM's start, for the cross-process lock test. */
    public static final class CompetingStart {
        public static void main(String[] args) throws Exception {
            var prepared = NestedLibraries.prepare(Path.of(args[0]), Path.of(args[1]), "paper", s -> { });
            try (OutputStream out = System.out) {
                out.write((prepared.get(0).reused() ? "reused" : "written").getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    @Test
    void unknownPlatformExposesNothing() throws Exception {
        assertThrows(NestedLibraries.LibraryException.class,
                () -> NestedLibraries.prepare(goodJar(), data(), "neoforge", log::add));
    }
}
