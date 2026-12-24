package unified.qol.search.match;

/**
 * How a query matched an entry (unified-search-v1.md §5), best first. An entry's tier is its weakest term's tier.
 */
public enum MatchTier {
    /** A term equals a whole field ("elytra" = English "Elytra"; "isqueiro" = an alias). */
    EXACT,
    /** A term starts a word of a field ("elitro" in "Élitros", "flint" in "Flint and Steel"). */
    WORD_PREFIX,
    /** A term occurs anywhere in a field ("itros"). */
    SUBSTRING,
    /** Fallback only: a term within the length-dependent edit bound of a whole word ("elyrta"). */
    FUZZY
}
