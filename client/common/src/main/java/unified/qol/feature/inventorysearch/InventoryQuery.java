package unified.qol.feature.inventorysearch;

import org.jspecify.annotations.Nullable;
import unified.qol.search.SearchQuery;
import unified.qol.search.item.ItemQuerySyntax;
import unified.qol.search.match.ItemQuery;

/**
 * The search-box text of Inventory Search in the forms its matcher needs (inventory-search-v1.md §4, US2.1): its
 * kind ({@link ItemQuerySyntax}: plain text, registry identifier or tag), the Search Core query of the substring rule
 * kept from V1, and the Unified Search query. Made once per text change. Equal when the stripped text is equal.
 */
public final class InventoryQuery {
    public static final InventoryQuery EMPTY = of("");

    private final ItemQuerySyntax syntax;
    private final SearchQuery words;
    private final ItemQuery item;

    private InventoryQuery(ItemQuerySyntax syntax, SearchQuery words, ItemQuery item) {
        this.syntax = syntax;
        this.words = words;
        this.item = item;
    }

    public static InventoryQuery of(@Nullable String raw) {
        ItemQuerySyntax syntax = ItemQuerySyntax.of(raw);
        boolean plain = syntax.kind() == ItemQuerySyntax.Kind.PLAIN;
        return new InventoryQuery(syntax, plain ? SearchQuery.of(raw) : SearchQuery.EMPTY,
                plain ? ItemQuery.of(raw) : ItemQuery.EMPTY);
    }

    public ItemQuerySyntax syntax() {
        return syntax;
    }

    /** V1's rule: every word inside some field (names, id, enchantments). Plain text only. */
    public SearchQuery words() {
        return words;
    }

    /** Unified Search's query (names, English, aliases, fuzzy fallback). Plain text only. */
    public ItemQuery item() {
        return item;
    }

    public boolean isEmpty() {
        return syntax.kind() == ItemQuerySyntax.Kind.EMPTY;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof InventoryQuery q && q.syntax.text().equals(syntax.text());
    }

    @Override
    public int hashCode() {
        return syntax.text().hashCode();
    }

    @Override
    public String toString() {
        return "InventoryQuery[" + syntax.text() + "]";
    }
}
