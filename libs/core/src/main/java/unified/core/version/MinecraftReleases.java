package unified.core.version;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The reviewed catalog of Minecraft Java releases Unified may target, in release chronology
 * ({@code minecraft-releases.txt}, from the MV0 census). Chronology is the only order across targets: it orders lists
 * for display and never implies compatibility.
 */
public final class MinecraftReleases {
    private final List<String> releases;
    private final Map<String, Integer> index = new HashMap<>();

    public MinecraftReleases(List<String> chronological) {
        this.releases = List.copyOf(chronological);
        for (int i = 0; i < releases.size(); i++) {
            if (index.put(releases.get(i), i) != null) {
                throw new IllegalArgumentException("duplicate release " + releases.get(i));
            }
        }
    }

    /** The bundled catalog. */
    public static MinecraftReleases bundled() {
        try (InputStream in = MinecraftReleases.class.getResourceAsStream("minecraft-releases.txt")) {
            Objects.requireNonNull(in, "minecraft-releases.txt missing");
            List<String> ids = new ArrayList<>();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                for (String line; (line = reader.readLine()) != null; ) {
                    line = line.strip();
                    if (!line.isEmpty() && !line.startsWith("#")) {
                        ids.add(line);
                    }
                }
            }
            return new MinecraftReleases(ids);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public boolean contains(String release) {
        return index.containsKey(release);
    }

    public List<String> releases() {
        return releases;
    }

    /** Orders releases by chronology; unknown releases are rejected. */
    public Comparator<String> chronology() {
        return Comparator.comparingInt(this::position);
    }

    /**
     * A display order for versions of any targets: Minecraft chronology, then {@link
     * UnifiedVersion#compareWithinTarget} inside one target. For listing only, never for update or compatibility
     * decisions.
     */
    public Comparator<UnifiedVersion> displayOrder() {
        return Comparator.<UnifiedVersion>comparingInt(v -> position(v.minecraft()))
                .thenComparing(UnifiedVersion::compareWithinTarget);
    }

    /**
     * The metadata list of a shared artifact (Q-VER2): its build target first, then every other validated release in
     * chronology. The build target is the release named in its version; nothing is inferred beyond the list.
     */
    public List<String> validatedReleases(UnifiedVersion artifact, Collection<String> alsoValidated) {
        position(artifact.minecraft());
        alsoValidated.forEach(this::position); // every entry must be a catalog release
        List<String> result = new ArrayList<>();
        result.add(artifact.minecraft());
        alsoValidated.stream().filter(r -> !r.equals(artifact.minecraft())).distinct().sorted(chronology())
                .forEach(result::add);
        return List.copyOf(result);
    }

    private int position(String release) {
        Integer i = index.get(release);
        if (i == null) {
            throw new IllegalArgumentException("unknown Minecraft release " + release);
        }
        return i;
    }
}
