package unified.uspike.shared;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** An ordered key=value report file, rewritten atomically on every change (one per spike mod). */
public final class SpikeReport {
    private final Path file;
    private final Map<String, String> values = new LinkedHashMap<>();
    private final List<String> events = new ArrayList<>();

    public SpikeReport(Path file) {
        this.file = file;
    }

    public synchronized void put(String key, String value) {
        values.put(key, value);
        write();
    }

    /** Appends "name@thread+ms" to the ordered event list. */
    public synchronized void event(String name) {
        events.add(name + "@" + Thread.currentThread().getName() + "+" + millisSinceJvmStart() + "ms");
        put("events", String.join(" | ", events));
    }

    public static long millisSinceJvmStart() {
        return System.currentTimeMillis() - ManagementFactory.getRuntimeMXBean().getStartTime();
    }

    /** Module, layer, class loader and code source of a class: where a loader put it. */
    public synchronized void describe(String name, Class<?> type) {
        Module module = type.getModule();
        values.put(name + ".module", module.isNamed() ? module.getName() : "<unnamed>");
        values.put(name + ".module.layer", module.getLayer() == null ? "<none>"
                : module.getLayer() == ModuleLayer.boot() ? "boot" : "child");
        ClassLoader loader = type.getClassLoader();
        values.put(name + ".classloader", loader == null ? "<bootstrap>"
                : loader.getName() != null ? loader.getName() : loader.getClass().getName());
        var source = type.getProtectionDomain().getCodeSource();
        String location = source == null || source.getLocation() == null ? "<none>" : source.getLocation().toString();
        values.put(name + ".code_source", location.substring(location.lastIndexOf('/', location.length() - 2) + 1));
        write();
    }

    private void write() {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            StringBuilder text = new StringBuilder();
            values.forEach((k, v) -> text.append(k).append('=').append(v).append('\n'));
            Files.writeString(tmp, text);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
