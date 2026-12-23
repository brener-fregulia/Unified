package unified.qol.search.alias;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * Why an alias exists (unified-search-v1.md §8). The schema recognizes all four; recognizing one does not approve
 * publishing entries in it: V1 ships verified historical aliases, and community aliases only with the PO's approval
 * per entry (Q-USR3 [Approved 2026-12-10]).
 */
public enum AliasCategory {
    /** A former official name; a {@code source} is required. */
    HISTORICAL,
    /** A name used in another region of the same language. */
    REGIONAL,
    /** A name players use; each entry needs PO approval. */
    COMMUNITY,
    /** A short form. */
    ABBREVIATION;

    /** The JSON name ({@code "historical"}, ...). */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    static @Nullable AliasCategory fromId(String id) {
        for (AliasCategory category : values()) {
            if (category.id().equals(id)) {
                return category;
            }
        }
        return null;
    }
}
