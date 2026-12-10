package unified.qol.feature.unifiedsearch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import unified.qol.search.match.ItemMatcher;
import unified.qol.search.match.ItemQuery;
import unified.qol.search.match.SearchEntry;
import unified.qol.search.match.SearchSnapshot;

/** §9: lazy snapshots, reused only for the same resource and host generations; no list identity or size checks. */
class SearchHostTest {
    private final AtomicInteger builds = new AtomicInteger();

    /** Entries from a mutable host list read at build time, with the "language" as a name suffix. */
    private java.util.function.Function<String, List<SearchEntry<String>>> builder(List<String> host) {
        return language -> {
            builds.incrementAndGet();
            List<SearchEntry<String>> out = new ArrayList<>();
            for (String name : host) {
                out.add(SearchEntry.of(name, "test:" + name, List.of(name + language), null, List.of()));
            }
            return out;
        };
    }

    @Test
    void nothingBeforeTheHostReportsEntries() {
        assertNull(new SearchHost<String, String>().snapshot(1, ""));
    }

    @Test
    void builtLazilyOnceAndReused() {
        SearchHost<String, String> host = new SearchHost<>();
        host.changed(builder(List.of("apple")));
        assertEquals(0, builds.get(), "nothing is prepared when the host changes");
        SearchSnapshot<String> first = host.snapshot(1, "");
        assertSame(first, host.snapshot(1, ""));
        assertEquals(1, builds.get());
    }

    @Test
    void newResourceGenerationRebuildsWithTheNewLanguage() {
        SearchHost<String, String> host = new SearchHost<>();
        host.changed(builder(List.of("apple")));
        host.snapshot(1, " pt");
        SearchSnapshot<String> english = host.snapshot(2, " en");
        assertEquals(2, builds.get());
        assertEquals(1, ItemMatcher.search(english, ItemQuery.of("apple en"), false).matches().size());
        assertEquals(0, ItemMatcher.search(english, ItemQuery.of("apple pt"), false).matches().size(),
                "no stale term from the previous language");
    }

    @Test
    void hostChangeIsDetectedEvenWithTheSameListObjectAndSize() {
        List<String> list = new ArrayList<>(List.of("apple", "bow"));
        SearchHost<String, String> host = new SearchHost<>();
        host.changed(builder(list));
        SearchSnapshot<String> before = host.snapshot(1, "");
        list.set(1, "mace"); // same object, same size, new content
        assertSame(before, host.snapshot(1, ""), "without an event the prepared snapshot stays (immutable)");
        assertEquals(1, ItemMatcher.search(before, ItemQuery.of("bow"), false).matches().size());
        host.changed(builder(list)); // the host's authoritative rebuild event
        SearchSnapshot<String> after = host.snapshot(1, "");
        assertNotSame(before, after);
        assertEquals(0, ItemMatcher.search(after, ItemQuery.of("bow"), true).matches().size(), "bow is gone");
        assertEquals(1, ItemMatcher.search(after, ItemQuery.of("mace"), false).matches().size());
        assertEquals(2, host.generation());
    }

    @Test
    void dropForcesARebuild() {
        SearchHost<String, String> host = new SearchHost<>();
        host.changed(builder(List.of("apple")));
        SearchSnapshot<String> first = host.snapshot(1, "");
        host.drop();
        assertNotSame(first, host.snapshot(1, ""));
        assertEquals(2, builds.get());
    }
}
