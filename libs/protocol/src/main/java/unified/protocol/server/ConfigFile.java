package unified.protocol.server;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Reading, editing and atomically rewriting the companion's policy file for live changes (SC9.1). Edits work on the
 * parsed JSON tree, so keys this version does not know, other sections and the order of keys survive; only the layout
 * is normalized (two-space indentation). Numbers are written back exactly as read when the platform parser keeps
 * their text (Gson's {@code LAZILY_PARSED_NUMBER} policy, which both adapters use).
 *
 * <p>A write goes to {@code <file>.tmp}, is forced to disk, the current file is copied to {@code <file>.bak}, and the
 * temporary file is moved over the file atomically (or by replacement where the file system cannot move atomically,
 * as {@link CompanionConfig} does). A failure deletes the temporary file and leaves the file untouched.
 */
public final class ConfigFile {
    /** File operations, replaceable in tests to inject failures. */
    public interface Io {
        String read(Path file) throws IOException;

        /** Writes {@code text} to {@code file} and forces it to the storage device. */
        void writeSynced(Path file, String text) throws IOException;

        void copy(Path from, Path to) throws IOException;

        /** Moves {@code from} over {@code to}, atomically where the file system allows it. */
        void move(Path from, Path to) throws IOException;

        void deleteIfExists(Path file) throws IOException;

        boolean exists(Path file);
    }

    /** The real file system. */
    public static final Io FILES = new Io() {
        @Override
        public String read(Path file) throws IOException {
            return Files.readString(file, StandardCharsets.UTF_8);
        }

        @Override
        public void writeSynced(Path file, String text) throws IOException {
            try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer bytes = ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
                while (bytes.hasRemaining()) {
                    channel.write(bytes);
                }
                channel.force(true);
            }
        }

        @Override
        public void copy(Path from, Path to) throws IOException {
            Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
        }

        @Override
        public void move(Path from, Path to) throws IOException {
            try {
                Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
            }
        }

        @Override
        public void deleteIfExists(Path file) throws IOException {
            Files.deleteIfExists(file);
        }

        @Override
        public boolean exists(Path file) {
            return Files.exists(file);
        }
    };

    private final Path file;
    private final Function<String, Object> parser;
    private final Io io;

    /**
     * @param parser the platform's JSON parser (see {@link CompanionConfig}); objects must become ordered maps
     */
    public ConfigFile(Path file, Function<String, Object> parser, Io io) {
        this.file = file;
        this.parser = parser;
        this.io = io;
    }

    public Path path() {
        return file;
    }

    Path backup() {
        return file.resolveSibling(file.getFileName() + ".bak");
    }

    private Path temporary() {
        return file.resolveSibling(file.getFileName() + ".tmp");
    }

    /** The file's current text, or {@code null} when it does not exist. */
    public String readText() throws IOException {
        return io.exists(file) ? io.read(file) : null;
    }

    /**
     * The parsed tree of {@code text}, as an ordered mutable copy.
     *
     * @throws IllegalStateException when the text is not a JSON object
     */
    public Map<String, Object> tree(String text) {
        Object root = parser.apply(text);
        if (!(root instanceof Map<?, ?> map)) {
            throw new IllegalStateException("not a JSON object");
        }
        return copy(map);
    }

    private static Map<String, Object> copy(Map<?, ?> map) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : map.entrySet()) {
            Object value = e.getValue() instanceof Map<?, ?> inner ? copy(inner) : e.getValue();
            out.put(String.valueOf(e.getKey()), value);
        }
        return out;
    }

    /**
     * Sets {@code key} to {@code value} in {@code tree}, creating its section when absent.
     *
     * @throws IllegalStateException when the key's section exists but is not an object (the file needs a hand fix)
     */
    @SuppressWarnings("unchecked")
    public static void set(Map<String, Object> tree, ConfigKey key, Object value) {
        String section = key.section();
        if (section == null) {
            tree.put(key.key(), value);
            return;
        }
        Object node = tree.get(section);
        if (node == null) {
            node = new LinkedHashMap<String, Object>();
            tree.put(section, node);
        }
        if (!(node instanceof Map<?, ?>)) {
            throw new IllegalStateException(section + " is not an object in the file");
        }
        ((Map<String, Object>) node).put(key.leaf(), value);
    }

    /**
     * Writes {@code text} as the new file: temporary file, forced to disk, backup of the current file, atomic move.
     * Nothing is changed when this throws.
     */
    public void write(String text) throws IOException {
        replace(text, true);
    }

    /**
     * Puts {@code text}, the content before a {@link #write} that must be undone, back. The rejected file is not backed
     * up: the backup already holds {@code text} and must keep it if this fails too.
     */
    void restore(String text) throws IOException {
        replace(text, false);
    }

    private void replace(String text, boolean keepBackup) throws IOException {
        Path temporary = temporary();
        try {
            io.writeSynced(temporary, text);
            if (keepBackup && io.exists(file)) {
                io.copy(file, backup());
            }
            io.move(temporary, file);
        } catch (IOException | RuntimeException e) {
            try {
                io.deleteIfExists(temporary);
            } catch (IOException suppressed) {
                e.addSuppressed(suppressed);
            }
            throw e;
        }
    }

    /** JSON text of a parsed tree: two-space indentation, keys in their order, numbers as read. */
    public static String toJson(Object tree) {
        StringBuilder b = new StringBuilder();
        write(b, tree, "");
        return b.append('\n').toString();
    }

    private static void write(StringBuilder b, Object value, String indent) {
        switch (value) {
            case null -> b.append("null");
            case Map<?, ?> map -> {
                if (map.isEmpty()) {
                    b.append("{}");
                    return;
                }
                b.append("{\n");
                int i = 0;
                for (Map.Entry<?, ?> e : map.entrySet()) {
                    b.append(indent).append("  ");
                    string(b, String.valueOf(e.getKey()));
                    b.append(": ");
                    write(b, e.getValue(), indent + "  ");
                    b.append(++i < map.size() ? ",\n" : "\n");
                }
                b.append(indent).append('}');
            }
            case List<?> list -> {
                if (list.isEmpty()) {
                    b.append("[]");
                    return;
                }
                b.append("[\n");
                for (int i = 0; i < list.size(); i++) {
                    b.append(indent).append("  ");
                    write(b, list.get(i), indent + "  ");
                    b.append(i + 1 < list.size() ? ",\n" : "\n");
                }
                b.append(indent).append(']');
            }
            case String s -> string(b, s);
            case Boolean flag -> b.append(flag);
            case Double d -> b.append(number(d));
            case Float f -> b.append(number(f));
            case Number n -> b.append(n);
            default -> string(b, String.valueOf(value));
        }
    }

    /** Doubles from a parser that converts every number: whole values without a fraction, as they were typed. */
    private static String number(double d) {
        if (!Double.isFinite(d)) {
            return "null";
        }
        if (d == Math.rint(d) && Math.abs(d) < 1e15) {
            return Long.toString((long) d);
        }
        return Double.toString(d);
    }

    private static void string(StringBuilder b, String s) {
        b.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                case '\b' -> b.append("\\b");
                case '\f' -> b.append("\\f");
                default -> {
                    if (c < 0x20 || c == 0x2028 || c == 0x2029) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
                }
            }
        }
        b.append('"');
    }
}
