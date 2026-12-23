package unified.qol.feature.inventorysearch;

import java.util.List;
import java.util.Objects;
import unified.qol.search.SearchableText;

/**
 * One item prepared for Inventory Search (inventory-search-v1.md §4, §6): the stack it was prepared from (a one-item
 * copy; Unified Search's entry is built from it only when a plain-text query needs it), the folded fields of V1's
 * substring rule, the registry id and the ids of the item's tags as the client knows them (server-synchronised).
 * Since US2.2 a visible slot's item also lists the items inside it ({@code contents}, flattened with their depth; each
 * of them has no contents of its own). Immutable.
 *
 * @param <S> the stack type (an item stack in game, a plain value in unit tests)
 */
public record SlotItem<S>(S stack, SearchableText words, String namespace, String path, List<TagId> tags,
        List<Nested<S>> contents, boolean partial) {
    /** A tag identifier split into its two parts, lower case as the registry stores them. */
    public record TagId(String namespace, String path) {
    }

    /** An item inside the slot's container item, at {@code depth} 1 or more. */
    public record Nested<S>(int depth, SlotItem<S> item, int units, int branch) {
        public Nested(int depth, SlotItem<S> item) {
            this(depth, item, 1, 0);
        }

        public Nested {
            if (depth < 1 || units < 1 || branch < 0) {
                throw new IllegalArgumentException("depth " + depth);
            }
            Objects.requireNonNull(item, "item");
        }
    }

    public SlotItem {
        Objects.requireNonNull(stack, "stack");
        Objects.requireNonNull(words, "words");
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(path, "path");
        tags = List.copyOf(tags);
        contents = List.copyOf(contents);
    }

    /** An item without contents (or with contents not searched). */
    public SlotItem(S stack, SearchableText words, String namespace, String path, List<TagId> tags) {
        this(stack, words, namespace, path, tags, List.of(), false);
    }

    /** The same item with {@code contents}. */
    public SlotItem<S> withContents(List<Nested<S>> contents) {
        return withContents(contents, false);
    }

    public SlotItem<S> withContents(List<Nested<S>> contents, boolean partial) {
        return new SlotItem<>(stack, words, namespace, path, tags, contents, partial);
    }
}
