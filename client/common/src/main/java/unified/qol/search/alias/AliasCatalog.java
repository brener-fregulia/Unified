package unified.qol.search.alias;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import unified.client.text.SearchFold;

/**
 * The validated aliases of every language, immutable (unified-search-v1.md §8). Built from the parsed files of one
 * resource generation and replaced whole on the next reload; nothing in it can be changed afterwards. Lookups are by
 * item id (any namespace: an alias for a mod that is not installed is simply never asked for) and language code.
 */
public final class AliasCatalog {
    /** The pseudo-language of aliases that apply in every language ({@code neutral.json}). */
    public static final String NEUTRAL = "neutral";
    public static final AliasCatalog EMPTY = new AliasCatalog(Map.of());

    // language -> item id -> aliases in file order
    private final Map<String, Map<String, List<AliasEntry>>> byLanguage;

    private AliasCatalog(Map<String, Map<String, List<AliasEntry>>> byLanguage) {
        this.byLanguage = byLanguage;
    }

    /** A catalog from validated entries per language code ({@code pt_br}, {@link #NEUTRAL}); input is copied. */
    public static AliasCatalog of(Map<String, List<AliasEntry>> entriesByLanguage) {
        Map<String, Map<String, List<AliasEntry>>> languages = new LinkedHashMap<>();
        entriesByLanguage.forEach((language, entries) -> {
            Map<String, List<AliasEntry>> items = languages.computeIfAbsent(language(language),
                    key -> new LinkedHashMap<>());
            for (AliasEntry entry : entries) {
                items.computeIfAbsent(entry.itemId(), key -> new ArrayList<>()).add(entry);
            }
        });
        Map<String, Map<String, List<AliasEntry>>> frozen = new LinkedHashMap<>();
        languages.forEach((language, items) -> {
            Map<String, List<AliasEntry>> copy = new LinkedHashMap<>();
            items.forEach((item, list) -> copy.put(item, List.copyOf(list)));
            frozen.put(language, Map.copyOf(copy));
        });
        return new AliasCatalog(Map.copyOf(frozen));
    }

    /**
     * The alias texts for {@code itemId} in {@code language}, then the neutral ones, without repeats (compared
     * folded); empty when there are none. Order is file order, so it is deterministic.
     */
    public List<String> aliasesFor(String itemId, String language) {
        List<String> out = new ArrayList<>(2);
        List<String> seen = new ArrayList<>(2);
        collect(out, seen, byLanguage.get(language(language)), itemId);
        collect(out, seen, byLanguage.get(NEUTRAL), itemId);
        return List.copyOf(out);
    }

    /** Every entry of {@code language} (not including neutral ones), in item then file order of insertion. */
    public List<AliasEntry> entries(String language) {
        Map<String, List<AliasEntry>> items = byLanguage.get(language(language));
        if (items == null) {
            return List.of();
        }
        List<AliasEntry> out = new ArrayList<>();
        items.keySet().stream().sorted().forEach(item -> out.addAll(items.get(item)));
        return List.copyOf(out);
    }

    public boolean isEmpty() {
        return byLanguage.isEmpty();
    }

    private static void collect(List<String> out, List<String> seen, @Nullable Map<String, List<AliasEntry>> items,
            String itemId) {
        if (items == null) {
            return;
        }
        List<AliasEntry> entries = items.get(itemId);
        if (entries == null) {
            return;
        }
        for (AliasEntry entry : entries) {
            String folded = SearchFold.fold(entry.alias());
            if (!seen.contains(folded)) {
                seen.add(folded);
                out.add(entry.alias());
            }
        }
    }

    private static String language(String code) {
        return code.toLowerCase(Locale.ROOT);
    }
}
