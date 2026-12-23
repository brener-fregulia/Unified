package unified.qol.search.match;

/**
 * Which data a {@link SearchSnapshot} was built from (unified-search-v1.md §9). {@code resources} changes with every
 * resource reload (language, English names, aliases); {@code host} changes whenever the host's entry list may have
 * changed. The adapter owns both counters and bumps them from authoritative lifecycle events; a list's object identity
 * or size alone never proves the content is unchanged. A snapshot whose generation differs from the current one is
 * stale and is never searched.
 */
public record SearchGeneration(long resources, long host) {
    public static final SearchGeneration INITIAL = new SearchGeneration(0, 0);

    /** After a resource reload: every snapshot built before it is stale. */
    public SearchGeneration nextResources() {
        return new SearchGeneration(resources + 1, host);
    }

    /** After the host's entries changed or may have changed (explicit invalidation). */
    public SearchGeneration nextHost() {
        return new SearchGeneration(resources, host + 1);
    }
}
