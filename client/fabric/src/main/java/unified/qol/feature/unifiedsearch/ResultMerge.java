package unified.qol.feature.unifiedsearch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import unified.qol.search.match.SearchMatch;
import unified.qol.search.match.SearchResult;

/**
 * Appends Unified matches to a host's own result (unified-search-v1.md §4.1): the host's entries first, unchanged and
 * in their order, then each matched host entry not already there, in Unified ranking order. Entries are compared by
 * identity, the host's own notion of one entry (two enchanted books are equal items but two entries), never by item
 * id or {@code equals}. Several snapshot entries of one host entry (a recipe collection with several results) give it
 * once.
 */
final class ResultMerge {
    private ResultMerge() {
    }

    static <K> List<K> append(List<K> hostResults, SearchResult<K> unified) {
        if (unified.isEmpty()) {
            return hostResults;
        }
        Set<K> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        seen.addAll(hostResults);
        List<K> out = null;
        for (SearchMatch<K> match : unified.matches()) {
            K host = match.entry().host();
            if (seen.add(host)) {
                if (out == null) {
                    out = new ArrayList<>(hostResults.size() + unified.matches().size());
                    out.addAll(hostResults);
                }
                out.add(host);
            }
        }
        return out == null ? hostResults : out;
    }
}
