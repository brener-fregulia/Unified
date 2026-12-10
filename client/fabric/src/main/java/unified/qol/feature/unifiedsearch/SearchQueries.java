package unified.qol.feature.unifiedsearch;

/**
 * Which queries Unified Search may add to (unified-search-v1.md §4, §4.4; Q-USR5 [Approved 2026-12-10]). Both vanilla
 * hosts search the whole text as typed; Unified only adds to ordinary text. A query whose first non-blank character
 * is {@code #} (the creative tag search) or that contains {@code :} (the identifier search of both hosts) belongs to
 * the host alone: the matcher is not called, so the host's result is returned unchanged. An empty or blank query
 * matches nothing in the core.
 */
final class SearchQueries {
    private SearchQueries() {
    }

    static boolean isPlainText(String raw) {
        String text = raw.strip();
        return !text.isEmpty() && text.charAt(0) != '#' && text.indexOf(':') < 0;
    }
}
