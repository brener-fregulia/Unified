package unified.qol.search.alias;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** One validated alias of one item for one language (or {@link AliasCatalog#NEUTRAL}). */
public record AliasEntry(String itemId, String alias, AliasCategory category, @Nullable String source) {
    public AliasEntry {
        Objects.requireNonNull(itemId, "itemId");
        Objects.requireNonNull(alias, "alias");
        Objects.requireNonNull(category, "category");
    }
}
