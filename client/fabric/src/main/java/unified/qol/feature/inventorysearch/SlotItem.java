package unified.qol.feature.inventorysearch;

import java.util.List;
import java.util.Objects;
import unified.qol.search.SearchableText;

/**
 * One occupied slot prepared for Inventory Search (inventory-search-v1.md §4, §6): the stack it was prepared from
 * (a one-item copy; Unified Search's entry is built from it only when a plain-text query needs it), the folded fields
 * of V1's substring rule, the registry id and the ids of the item's tags as the client knows them (server-synchronised).
 * Immutable.
 *
 * @param <S> the stack type (an item stack in game, a plain value in unit tests)
 */
public record SlotItem<S>(S stack, SearchableText words, String namespace, String path, List<TagId> tags) {
    /** A tag identifier split into its two parts, lower case as the registry stores them. */
    public record TagId(String namespace, String path) {
    }

    public SlotItem {
        Objects.requireNonNull(stack, "stack");
        Objects.requireNonNull(words, "words");
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        tags = List.copyOf(tags);
    }
}
