package unified.qol.search.match;

/** Where a searchable field of an entry comes from (unified-search-v1.md §5.1). All kinds rank alike. */
public enum FieldKind {
    /** A name in the active game language: the item name, and the hover name when it differs (a renamed item). */
    LOCAL,
    /** The English name, when the active language is not English and the name has an English translation. */
    ENGLISH,
    /** A curated alias for the active language or a language-neutral one (unified-search-v1.md §8). */
    ALIAS
}
