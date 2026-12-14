package unified.server.paper.boot;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * R4-S1 (Q-U6): the nested libraries of the universal Unified Server JAR, made usable on Paper, which does not read
 * nested JARs. JDK only, no Paper type, so it is unit-tested without a server.
 *
 * <p>Trust boundary: the outer JAR. Its {@value #MANIFEST} names every nested library under {@value #NESTED_DIR}
 * (fixed basename, byte length, SHA-256, platforms); the build writes it and {@code verifyDist} recomputes it. A
 * digest stored inside cannot authenticate a modified outer JAR; it detects a corrupted or tampered nested entry or
 * cache file.
 *
 * <p>Rules (the [Proposed] Q-U6 loader behaviour of docs/architecture/multi-version-client.md, approved for R4-S1):
 * <ol>
 * <li>The manifest and the nested entries match exactly (no omission, no extra library) and every nested entry matches
 * its length and digest (bounded reads) <em>before</em> the cache is touched.</li>
 * <li>One fixed cache directory ({@code <data>/libraries}) and digest-qualified file names; traversal, absolute names,
 * separators, symbolic links and non-regular files are rejected.</li>
 * <li>Under an exclusive lock (in-process and a file lock across processes), an existing file is rehashed: on a match
 * it is reused untouched; otherwise the entry is streamed to a unique temporary sibling, verified, forced to disk and
 * published by an atomic move, then the published file is verified again.</li>
 * <li>Any failure throws: nothing is returned, so no library reaches a class path. Only this call's own temporary file
 * is deleted; abandoned temporary files of an interrupted start are ignored.</li>
 * </ol>
 */
public final class NestedLibraries {
    /** The integrity manifest inside the outer JAR. */
    public static final String MANIFEST = "META-INF/unified/server-libraries.txt";
    /** Where the nested libraries live (the Fabric jar-in-jar directory, shared by every platform). */
    public static final String NESTED_DIR = "META-INF/jars/";
    /** The cache directory, relative to the plugin's data directory. */
    public static final String CACHE_DIR = "libraries";
    static final String LOCK_FILE = ".lock";
    static final long MAX_LIBRARY_BYTES = 64L * 1024 * 1024;
    static final int MAX_MANIFEST_BYTES = 64 * 1024;
    static final long LOCK_TIMEOUT_MILLIS = 60_000;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+-]{0,127}\\.jar");
    private static final Pattern DIGEST = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern PLATFORM = Pattern.compile("[a-z]+");
    private static final ReentrantLock IN_PROCESS = new ReentrantLock();

    private NestedLibraries() {
    }

    /** One manifest line. */
    public record Library(String name, long length, String sha256, Set<String> platforms) {
        /** The cache file name: the basename qualified by the digest, so different bytes never share a name. */
        public String cacheName() {
            return name.substring(0, name.length() - ".jar".length()) + "-" + sha256.substring(0, 16) + ".jar";
        }
    }

    /** A library ready for a class path; {@code reused} is false when this start wrote it. */
    public record Prepared(Library library, Path path, boolean reused) {
    }

    /** Every reason a start refuses to expose libraries. */
    public static final class LibraryException extends Exception {
        private static final long serialVersionUID = 1L;

        public LibraryException(String message) {
            super(message);
        }

        public LibraryException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Parses and validates the manifest text: {@code <sha256> <length> <name> <platform,...>} per line. */
    public static List<Library> parseManifest(String text) throws LibraryException {
        Map<String, Library> libraries = new LinkedHashMap<>();
        for (String raw : text.split("\n", -1)) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\\s+");
            if (parts.length != 4) {
                throw new LibraryException("malformed manifest line: " + line);
            }
            String sha = parts[0];
            String name = parts[2];
            if (!DIGEST.matcher(sha).matches()) {
                throw new LibraryException("malformed SHA-256 for " + name);
            }
            checkName(name);
            long length;
            try {
                length = Long.parseLong(parts[1]);
            } catch (NumberFormatException e) {
                throw new LibraryException("malformed length for " + name);
            }
            if (length <= 0 || length > MAX_LIBRARY_BYTES) {
                throw new LibraryException("length out of range for " + name + ": " + length);
            }
            Set<String> platforms = new LinkedHashSet<>();
            for (String p : parts[3].split(",")) {
                if (!PLATFORM.matcher(p).matches() || !platforms.add(p)) {
                    throw new LibraryException("malformed platform list for " + name + ": " + parts[3]);
                }
            }
            if (libraries.put(name, new Library(name, length, sha, Set.copyOf(platforms))) != null) {
                throw new LibraryException("library listed twice: " + name);
            }
        }
        if (libraries.isEmpty()) {
            throw new LibraryException("the manifest lists no library");
        }
        return List.copyOf(libraries.values());
    }

    static void checkName(String name) throws LibraryException {
        if (!NAME.matcher(name).matches() || name.contains("..")) {
            throw new LibraryException("unsafe library name: " + name);
        }
    }

    /**
     * Verifies the outer JAR's nested libraries and returns the cached copies of the {@code platform} ones, ready for
     * a class path; throws without exposing anything on any problem.
     */
    public static List<Prepared> prepare(Path outerJar, Path dataDirectory, String platform, Consumer<String> log)
            throws LibraryException {
        return prepare(outerJar, dataDirectory, platform, log, UnaryOperator.identity());
    }

    /** {@link #prepare(Path, Path, String, Consumer)} with a filter on the extraction stream (tests: interrupted write). */
    static List<Prepared> prepare(Path outerJar, Path dataDirectory, String platform, Consumer<String> log,
            UnaryOperator<InputStream> extraction) throws LibraryException {
        try (ZipFile zip = new ZipFile(outerJar.toFile())) {
            List<Library> libraries = readManifest(zip);
            checkNestedSet(zip, libraries);
            List<Library> selected = libraries.stream().filter(l -> l.platforms().contains(platform)).toList();
            if (selected.isEmpty()) {
                throw new LibraryException("no nested library is listed for " + platform);
            }
            // 1. The nested entries themselves, before any cache change.
            for (Library library : selected) {
                String actual = digest(zip, entry(zip, library), library.length());
                if (!actual.equals(library.sha256())) {
                    throw new LibraryException("nested " + library.name() + " does not match the manifest (SHA-256 "
                            + actual + ", expected " + library.sha256() + ")");
                }
            }
            Path cache = cacheDirectory(dataDirectory);
            return withLock(cache, () -> {
                List<Prepared> prepared = new ArrayList<>();
                for (Library library : selected) {
                    prepared.add(publish(zip, cache, library, log, extraction));
                }
                return List.copyOf(prepared);
            });
        } catch (IOException e) {
            throw new LibraryException("cannot read " + outerJar.getFileName() + ": " + e.getMessage(), e);
        }
    }

    private static List<Library> readManifest(ZipFile zip) throws LibraryException, IOException {
        ZipEntry entry = zip.getEntry(MANIFEST);
        if (entry == null || entry.isDirectory()) {
            throw new LibraryException("missing " + MANIFEST);
        }
        try (InputStream in = zip.getInputStream(entry)) {
            byte[] bytes = in.readNBytes(MAX_MANIFEST_BYTES + 1);
            if (bytes.length > MAX_MANIFEST_BYTES) {
                throw new LibraryException(MANIFEST + " is too large");
            }
            return parseManifest(new String(bytes, StandardCharsets.UTF_8));
        }
    }

    /** The nested JARs and the manifest name exactly the same libraries. */
    private static void checkNestedSet(ZipFile zip, List<Library> libraries) throws LibraryException {
        Set<String> listed = new LinkedHashSet<>();
        libraries.forEach(l -> listed.add(l.name()));
        Set<String> nested = new LinkedHashSet<>();
        var entries = zip.entries();
        while (entries.hasMoreElements()) {
            String name = entries.nextElement().getName();
            if (name.startsWith(NESTED_DIR) && !name.equals(NESTED_DIR)) {
                String file = name.substring(NESTED_DIR.length());
                if (!nested.add(file)) {
                    throw new LibraryException("nested entry listed twice: " + name);
                }
            }
        }
        for (String file : nested) {
            if (!listed.contains(file)) {
                throw new LibraryException("nested " + file + " is not in the manifest");
            }
        }
        for (String file : listed) {
            if (!nested.contains(file)) {
                throw new LibraryException("manifest library " + file + " is not nested");
            }
        }
    }

    private static ZipEntry entry(ZipFile zip, Library library) throws LibraryException {
        ZipEntry entry = zip.getEntry(NESTED_DIR + library.name());
        if (entry == null || entry.isDirectory()) {
            throw new LibraryException("missing nested " + library.name());
        }
        return entry;
    }

    private static Path cacheDirectory(Path dataDirectory) throws LibraryException {
        Path cache = dataDirectory.resolve(CACHE_DIR).normalize();
        try {
            if (Files.isSymbolicLink(cache)) {
                throw new LibraryException("the library cache " + cache + " is a symbolic link");
            }
            Files.createDirectories(cache);
            if (!Files.isDirectory(cache, LinkOption.NOFOLLOW_LINKS)) {
                throw new LibraryException("the library cache " + cache + " is not a directory");
            }
            return cache;
        } catch (IOException e) {
            throw new LibraryException("cannot create the library cache " + cache + ": " + e.getMessage(), e);
        }
    }

    interface Locked<T> {
        T run() throws LibraryException, IOException;
    }

    private static <T> T withLock(Path cache, Locked<T> body) throws LibraryException, IOException {
        long deadline = System.currentTimeMillis() + LOCK_TIMEOUT_MILLIS;
        try {
            if (!IN_PROCESS.tryLock(LOCK_TIMEOUT_MILLIS, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                throw new LibraryException("timed out waiting for the library cache lock");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LibraryException("interrupted waiting for the library cache lock", e);
        }
        try {
            Path lockFile = cache.resolve(LOCK_FILE);
            if (Files.isSymbolicLink(lockFile)) {
                throw new LibraryException("the cache lock " + lockFile + " is a symbolic link");
            }
            try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                    LinkOption.NOFOLLOW_LINKS)) {
                FileLock lock = null;
                while (lock == null) {
                    try {
                        lock = channel.tryLock();
                    } catch (OverlappingFileLockException e) {
                        lock = null;
                    }
                    if (lock == null) {
                        if (System.currentTimeMillis() > deadline) {
                            throw new LibraryException("timed out waiting for the library cache lock " + lockFile);
                        }
                        try {
                            Thread.sleep(50);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new LibraryException("interrupted waiting for the library cache lock", e);
                        }
                    }
                }
                try {
                    return body.run();
                } finally {
                    lock.release();
                }
            }
        } finally {
            IN_PROCESS.unlock();
        }
    }

    private static Prepared publish(ZipFile zip, Path cache, Library library, Consumer<String> log,
            UnaryOperator<InputStream> extraction) throws LibraryException, IOException {
        Path target = cache.resolve(library.cacheName());
        if (!cache.equals(target.getParent())) {
            throw new LibraryException("unsafe cache path for " + library.name());
        }
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            BasicFileAttributes attributes = Files.readAttributes(target, BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);
            if (attributes.isSymbolicLink() || !attributes.isRegularFile()) {
                throw new LibraryException("cached " + target.getFileName() + " is not a regular file");
            }
            if (attributes.size() == library.length() && matches(target, library)) {
                log.accept("library " + library.name() + " reused from the verified cache (" + target.getFileName() + ")");
                return new Prepared(library, target, true);
            }
            log.accept("library " + library.name() + ": cached copy is corrupt (" + attributes.size()
                    + " bytes); replacing it");
        }
        Path temporary = cache.resolve("." + library.cacheName() + "." + UUID.randomUUID() + ".tmp");
        try {
            MessageDigest sha = sha256();
            long written = 0;
            try (InputStream in = extraction.apply(zip.getInputStream(entry(zip, library)));
                 FileChannel channel = FileChannel.open(temporary, StandardOpenOption.CREATE_NEW,
                         StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
                 OutputStream out = java.nio.channels.Channels.newOutputStream(channel)) {
                byte[] buffer = new byte[64 * 1024];
                int n;
                while ((n = in.read(buffer)) > 0) {
                    written += n;
                    if (written > library.length()) {
                        throw new LibraryException("nested " + library.name() + " is longer than the manifest says");
                    }
                    sha.update(buffer, 0, n);
                    out.write(buffer, 0, n);
                }
                out.flush();
                channel.force(true);
            }
            String actual = HexFormat.of().formatHex(sha.digest());
            if (written != library.length() || !actual.equals(library.sha256())) {
                throw new LibraryException("extracted " + library.name() + " does not match the manifest ("
                        + written + " bytes, SHA-256 " + actual + ")");
            }
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                throw new LibraryException("the cache file system cannot replace " + target.getFileName()
                        + " atomically", e);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) || Files.size(target) != library.length()
                || !matches(target, library)) {
            throw new LibraryException("published " + target.getFileName() + " failed verification");
        }
        log.accept("library " + library.name() + " extracted and verified (" + target.getFileName() + ")");
        return new Prepared(library, target, false);
    }

    private static boolean matches(Path file, Library library) throws IOException, LibraryException {
        try (InputStream in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            return library.sha256().equals(digest(in, library.length()));
        }
    }

    private static String digest(ZipFile zip, ZipEntry entry, long expectedLength) throws IOException,
            LibraryException {
        try (InputStream in = zip.getInputStream(entry)) {
            return digest(in, expectedLength);
        }
    }

    /** SHA-256 of at most {@code expectedLength + 1} bytes; a different length never matches a digest. */
    private static String digest(InputStream in, long expectedLength) throws IOException, LibraryException {
        MessageDigest sha = sha256();
        byte[] buffer = new byte[64 * 1024];
        long total = 0;
        int n;
        while ((n = in.read(buffer)) > 0) {
            total += n;
            if (total > expectedLength) {
                return "length-exceeded";
            }
            sha.update(buffer, 0, n);
        }
        return total == expectedLength ? HexFormat.of().formatHex(sha.digest()) : "length-" + total;
    }

    private static MessageDigest sha256() throws LibraryException {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new LibraryException("SHA-256 unavailable", e);
        }
    }
}
