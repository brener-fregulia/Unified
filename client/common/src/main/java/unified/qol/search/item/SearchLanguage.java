package unified.qol.search.item;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import unified.qol.search.alias.AliasCatalog;

/**
 * The language data of one resource generation (unified-search-v1.md §6.2): the active language code, the English
 * names (absent with English active or when they could not be loaded) and the bundled alias catalog.
 */
public record SearchLanguage(String code, @Nullable EnglishNames english, AliasCatalog aliases) {
    public SearchLanguage {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(aliases, "aliases");
    }
}
