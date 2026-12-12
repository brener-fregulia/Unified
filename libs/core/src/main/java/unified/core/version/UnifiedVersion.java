package unified.core.version;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A Unified product version, {@code <minecraft_version>.<unified_revision>[-prerelease]}: the versioning policy's
 * approved scheme and parsing rules (docs/development/versioning.md, approved 2026-12-12). Not SemVer.
 *
 * <ul>
 *   <li>The <b>last</b> numeric component is always the Unified revision; everything before it is the exact
 *       Minecraft release, as Mojang writes it ({@code 26.1.1.0} is Minecraft 26.1.1 revision 0, {@code 26.1.1} is
 *       Minecraft 26.1 revision 1).</li>
 *   <li>Versions are ordered only within one Minecraft target ({@link #compareWithinTarget}); versions of different
 *       targets have no upgrade or compatibility relation, and no compatibility is ever inferred from a version.</li>
 *   <li>{@code -SNAPSHOT} marks a local development build; it is parsed so builds can be checked, never published.</li>
 * </ul>
 *
 * Deliberately not {@link Comparable}: there is no total order across targets.
 */
public record UnifiedVersion(String minecraft, int revision, Stage stage, int stageNumber, boolean snapshot) {
    /** Prerelease stage; {@link #RELEASE} has no suffix. Declaration order is the ordering. */
    public enum Stage {
        ALPHA, BETA, RC, RELEASE
    }

    private static final String NUMERIC = "(?:0|[1-9][0-9]*)";
    private static final Pattern VERSION = Pattern.compile("(" + NUMERIC + "(?:\\." + NUMERIC + ")+)\\.(" + NUMERIC
            + ")(?:-(alpha|beta|rc)\\.([1-9][0-9]*))?(-SNAPSHOT)?");

    public UnifiedVersion {
        Objects.requireNonNull(minecraft, "minecraft");
        Objects.requireNonNull(stage, "stage");
        if (revision < 0 || (stage == Stage.RELEASE) != (stageNumber == 0) || stageNumber < 0) {
            throw new IllegalArgumentException("invalid version parts");
        }
    }

    /**
     * Parses {@code text} by the grammar alone (no catalog check). Throws {@link IllegalArgumentException} for
     * anything else: fewer than three numeric components, leading zeros, build metadata ({@code +...}), other stage
     * names, a Minecraft snapshot or pre-release identifier.
     */
    public static UnifiedVersion parse(String text) {
        Matcher m = VERSION.matcher(Objects.requireNonNull(text, "text"));
        if (!m.matches()) {
            throw new IllegalArgumentException("not a Unified version: " + text);
        }
        int revision = number(m.group(2), text);
        Stage stage = m.group(3) == null ? Stage.RELEASE : Stage.valueOf(m.group(3).toUpperCase(java.util.Locale.ROOT));
        int stageNumber = m.group(4) == null ? 0 : number(m.group(4), text);
        return new UnifiedVersion(m.group(1), revision, stage, stageNumber, m.group(5) != null);
    }

    /** {@link #parse(String)}, and the Minecraft part must be a release of the reviewed catalog (exact string). */
    public static UnifiedVersion parse(String text, MinecraftReleases catalog) {
        UnifiedVersion version = parse(text);
        if (!catalog.contains(version.minecraft())) {
            throw new IllegalArgumentException("unknown Minecraft release " + version.minecraft() + " in " + text);
        }
        return version;
    }

    private static int number(String digits, String text) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("number too large in " + text, e);
        }
    }

    /** Whether both versions name the same Minecraft target (the only case in which they are ordered). */
    public boolean sameTarget(UnifiedVersion other) {
        return minecraft.equals(other.minecraft);
    }

    /**
     * Orders two versions of the same Minecraft target: revision, then alpha &lt; beta &lt; rc &lt; release, then the
     * stage number; {@code X-SNAPSHOT} sorts just before {@code X}.
     *
     * @throws IllegalArgumentException for different targets, which have no order
     */
    public int compareWithinTarget(UnifiedVersion other) {
        if (!sameTarget(other)) {
            throw new IllegalArgumentException("versions of different Minecraft targets are not ordered: " + this
                    + ", " + other);
        }
        int c = Integer.compare(revision, other.revision);
        if (c == 0) {
            c = stage.compareTo(other.stage);
        }
        if (c == 0) {
            c = Integer.compare(stageNumber, other.stageNumber);
        }
        if (c == 0) {
            c = Boolean.compare(other.snapshot, snapshot); // the snapshot comes first
        }
        return c;
    }

    /** True for a version that may be published: not a {@code -SNAPSHOT} development build. */
    public boolean publishable() {
        return !snapshot;
    }

    /**
     * The display the policy requires (Q-VER1): the Unified version and the Minecraft release named separately, never
     * one string a reader has to split.
     */
    public String display() {
        return "Unified " + this + " for Minecraft " + minecraft;
    }

    @Override
    public String toString() {
        return minecraft + "." + revision + (stage == Stage.RELEASE ? "" : "-" + stage.name().toLowerCase(
                java.util.Locale.ROOT) + "." + stageNumber) + (snapshot ? "-SNAPSHOT" : "");
    }
}
