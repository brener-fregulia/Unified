package unified.qol.search.match;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * One searchable host entry with its prepared fields (unified-search-v1.md §5.1): a creative search-tab stack, or a
 * recipe collection's result in a later adapter.
 *
 * <p>{@code host} is the adapter's own object for the entry and its identity (the core never looks inside it, so no
 * Minecraft type reaches the core); different entries may share an item id (enchanted books, potions, other
 * variants) and are never merged. {@code itemId} is kept for alias lookup and diagnostics; it is not a searchable
 * field (identifiers stay with the host's native {@code :} syntax, Q-USR5). Fields keep the order local names,
 * English name, aliases; a field equal to an earlier one (same folded and lower-case text, such as an English name
 * equal to the local one) is dropped, and empty ones are skipped. Immutable; the host object is the adapter's.
 */
public final class SearchEntry<K> {
    private final K host;
    private final String itemId;
    private final List<SearchField> fields;

    private SearchEntry(K host, String itemId, List<SearchField> fields) {
        this.host = host;
        this.itemId = itemId;
        this.fields = fields;
    }

    /**
     * Prepares an entry.
     *
     * @param localNames names in the active language: the item name, and the hover name when it differs
     * @param englishName the English name; null with English active or without an English translation
     * @param aliases curated aliases for the item and the active language, then neutral ones
     */
    public static <K> SearchEntry<K> of(K host, String itemId, List<? extends @Nullable String> localNames,
            @Nullable String englishName, List<String> aliases) {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(itemId, "itemId");
        List<SearchField> fields = new ArrayList<>(localNames.size() + 1 + aliases.size());
        for (String name : localNames) {
            add(fields, SearchField.of(FieldKind.LOCAL, name));
        }
        add(fields, SearchField.of(FieldKind.ENGLISH, englishName));
        for (String alias : aliases) {
            add(fields, SearchField.of(FieldKind.ALIAS, alias));
        }
        return new SearchEntry<>(host, itemId, List.copyOf(fields));
    }

    private static void add(List<SearchField> fields, @Nullable SearchField field) {
        if (field == null) {
            return;
        }
        for (SearchField existing : fields) {
            if (existing.sameText(field)) {
                return;
            }
        }
        fields.add(field);
    }

    public K host() {
        return host;
    }

    public String itemId() {
        return itemId;
    }

    /** The prepared fields, unmodifiable. */
    public List<SearchField> fields() {
        return fields;
    }

    @Override
    public String toString() {
        return "SearchEntry[" + itemId + " " + fields + "]";
    }
}
