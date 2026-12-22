package unified.release;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.Collections;

/**
 * One published file. {@code platforms} maps each platform to the exact Minecraft releases validated on it: the
 * universal server JAR does not support the same releases everywhere (26.4 runs on Fabric and not on Paper), so one
 * list for the whole file would be wrong.
 */
public record Artifact(String file, long size, String sha256, SortedMap<Platform, List<String>> platforms) {
    public Artifact {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(sha256, "sha256");
        TreeMap<Platform, List<String>> copy = new TreeMap<>();
        for (Map.Entry<Platform, List<String>> entry : platforms.entrySet()) {
            copy.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        platforms = Collections.unmodifiableSortedMap(copy);
    }
}
