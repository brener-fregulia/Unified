package unified.qol.feature.enhancedstats;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import unified.qol.search.SearchQuery;
import unified.qol.search.SearchableText;
import unified.qol.search.item.ItemQuerySyntax;
import unified.qol.search.match.ItemMatcher;
import unified.qol.search.match.ItemQuery;
import unified.qol.search.match.SearchMatch;
import unified.qol.search.match.SearchResult;

/**
 * One search over the eligible rows of a statistics tab (enhanced-statistics-v1.md §4.2, ES2). Eligible rows are the
 * ones the group, hide-zeros and unit filters already allow; the search only narrows them, never reorders them
 * (sorting stays the player's, in {@link StatsView}).
 * <ul>
 * <li><b>Basic</b> (Unified Search off, no index): the shared core's AND of words over each row's name and id, as
 * before ES2.
 * <li><b>Unified</b> (Unified Search on): plain text is the union of the basic rule and Unified Search's strong matches
 * (active-language and English names, item aliases, accents, any word order), then, only when both found nothing among
 * the eligible rows, its conservative fuzzy fallback ({@link ItemMatcher}, the creative inventory's rule). A
 * {@code namespace:path} query also matches the registry identity ({@link ItemQuerySyntax}); on the Items tab a
 * {@code #tag} query is strict over the item's (or, for a block-only row, the block's) tags. Where tags do not apply
 * (General, Mobs) a {@code #} query keeps only the basic rule.
 * </ul>
 * Pure and deterministic; allocation proportional to the eligible rows.
 */
public final class StatsSearch {
    public static final StatsSearch EMPTY = new StatsSearch("", null, null, null);

    private final String raw;
    private final SearchQuery basic;
    private final @Nullable ItemQuery item;
    private final @Nullable ItemQuerySyntax syntax;
    private final @Nullable StatsSearchIndexes indexes;

    private StatsSearch(String raw, @Nullable SearchQuery basic, @Nullable ItemQuery item,
            @Nullable StatsSearchIndexes indexes) {
        this.raw = raw;
        this.basic = basic == null ? SearchQuery.EMPTY : basic;
        this.item = item;
        this.syntax = item == null ? null : ItemQuerySyntax.of(raw);
        this.indexes = indexes;
    }

    /** The pre-ES2 search: names and ids only. */
    public static StatsSearch basic(SearchQuery query) {
        return new StatsSearch(query.text(), query, null, null);
    }

    /** {@code raw} as typed; unified matching when {@code indexes} is not null, else the basic rule. */
    public static StatsSearch of(@Nullable String raw, @Nullable StatsSearchIndexes indexes) {
        String text = raw == null ? "" : raw;
        SearchQuery basic = SearchQuery.of(text);
        return basic.isEmpty() ? EMPTY : new StatsSearch(text, basic, indexes == null ? null : ItemQuery.of(text),
                indexes);
    }

    public boolean isEmpty() {
        return basic.isEmpty();
    }

    public boolean isUnified() {
        return indexes != null;
    }

    public List<GeneralStat> general(List<GeneralStat> eligible) {
        return select(eligible, GeneralStat::text, GeneralStat::id, indexes == null ? null : indexes.general());
    }

    public List<ItemStat> items(List<ItemStat> eligible) {
        return select(eligible, ItemStat::text, ItemStat::id, indexes == null ? null : indexes.items());
    }

    public List<MobStat> mobs(List<MobStat> eligible) {
        return select(eligible, MobStat::text, MobStat::id, indexes == null ? null : indexes.mobs());
    }

    private <T> List<T> select(List<T> eligible, Function<T, SearchableText> text, Function<T, String> id,
            @Nullable StatsSearchIndex index) {
        if (basic.isEmpty()) {
            return eligible;
        }
        ItemQuery itemQuery = item;
        ItemQuerySyntax kind = syntax;
        if (index == null || itemQuery == null || kind == null) {
            return basicHits(eligible, text);
        }
        switch (kind.kind()) {
            case TAG -> {
                if (!index.tagsApplicable()) {
                    return basicHits(eligible, text);
                }
                List<T> out = new ArrayList<>();
                for (T row : eligible) {
                    int at = index.positionOf(row);
                    if (at >= 0 && hasTag(index.tagsAt(at), kind)) {
                        out.add(row);
                    }
                }
                return out;
            }
            case IDENTIFIER -> {
                List<T> out = new ArrayList<>();
                for (T row : eligible) {
                    if (basic.matchesAll(text.apply(row)) || idMatches(id.apply(row), kind)) {
                        out.add(row);
                    }
                }
                return out;
            }
            default -> {
                return plain(eligible, text, index, itemQuery);
            }
        }
    }

    private <T> List<T> basicHits(List<T> eligible, Function<T, SearchableText> text) {
        List<T> out = new ArrayList<>();
        for (T row : eligible) {
            if (basic.matchesAll(text.apply(row))) {
                out.add(row);
            }
        }
        return out;
    }

    private <T> List<T> plain(List<T> eligible, Function<T, SearchableText> text, StatsSearchIndex index,
            ItemQuery itemQuery) {
        List<T> basicHits = basicHits(eligible, text);
        boolean[] ok = new boolean[index.snapshot().size()];
        for (T row : eligible) {
            int at = index.positionOf(row);
            if (at >= 0) {
                ok[at] = true;
            }
        }
        SearchResult<Object> unified = ItemMatcher.search(index.snapshot(), itemQuery, !basicHits.isEmpty(),
                i -> ok[i]);
        if (unified.matches().isEmpty()) {
            return basicHits;
        }
        Set<Object> chosen = Collections.newSetFromMap(new IdentityHashMap<>());
        chosen.addAll(basicHits);
        for (SearchMatch<Object> match : unified.matches()) {
            chosen.add(match.entry().host());
        }
        List<T> out = new ArrayList<>(chosen.size());
        for (T row : eligible) {
            if (chosen.contains(row)) {
                out.add(row);
            }
        }
        return out;
    }

    private static boolean hasTag(List<StatsSearchIndex.Tag> tags, ItemQuerySyntax syntax) {
        for (StatsSearchIndex.Tag tag : tags) {
            if (syntax.matchesId(tag.namespace(), tag.path())) {
                return true;
            }
        }
        return false;
    }

    /** A statistic or registry id split at its first colon; an id without one has no namespace to match. */
    private static boolean idMatches(String id, ItemQuerySyntax syntax) {
        int colon = id.indexOf(':');
        return colon > 0 && syntax.matchesId(id.substring(0, colon).toLowerCase(java.util.Locale.ROOT),
                id.substring(colon + 1).toLowerCase(java.util.Locale.ROOT));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof StatsSearch s && s.raw.equals(raw) && s.indexes == indexes;
    }

    @Override
    public int hashCode() {
        return raw.hashCode();
    }
}
