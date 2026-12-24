package unified.qol.feature.enhancedstats;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import unified.qol.search.match.SearchEntry;
import unified.qol.search.match.SearchGeneration;
import unified.qol.search.match.SearchSnapshot;

/**
 * The prepared Unified Search entries of one statistics tab (enhanced-statistics-v1.md §4.2, ES2): one
 * {@link SearchEntry} per row (active-language name, English name, aliases where the row is an item) and, for the Items
 * tab, the registry tags of the row's item or block. Built once per data or search-resource generation by
 * {@link StatsSearchTerms}, never per keystroke or per frame; rows are identified by identity, so two rows with the
 * same id never share an entry. Pure: no Minecraft types.
 */
public final class StatsSearchIndex {
    /** A registry tag id (namespace and path), as the Items tab's {@code #} queries match it. */
    public record Tag(String namespace, String path) {
    }

    /** One row's prepared search data. */
    public record Prepared(Object row, SearchEntry<Object> entry, List<Tag> tags) {
    }

    private final boolean tagsApplicable;
    private final Map<Object, Integer> position = new IdentityHashMap<>();
    private final List<List<Tag>> tags = new ArrayList<>();
    private final SearchSnapshot<Object> snapshot;

    private StatsSearchIndex(boolean tagsApplicable, List<Prepared> prepared) {
        this.tagsApplicable = tagsApplicable;
        List<SearchEntry<Object>> entries = new ArrayList<>(prepared.size());
        for (Prepared p : prepared) {
            position.put(p.row(), entries.size());
            entries.add(p.entry());
            tags.add(p.tags());
        }
        this.snapshot = SearchSnapshot.of(entries, SearchGeneration.INITIAL);
    }

    /** @param tagsApplicable whether {@code #} queries are tag queries on this tab (Items only) */
    public static StatsSearchIndex of(boolean tagsApplicable, List<Prepared> prepared) {
        return new StatsSearchIndex(tagsApplicable, prepared);
    }

    public boolean tagsApplicable() {
        return tagsApplicable;
    }

    public SearchSnapshot<Object> snapshot() {
        return snapshot;
    }

    /** The snapshot position of {@code row}, or -1 when the row is not in this index. */
    int positionOf(Object row) {
        Integer at = position.get(row);
        return at == null ? -1 : at;
    }

    List<Tag> tagsAt(int position) {
        return tags.get(position);
    }
}
