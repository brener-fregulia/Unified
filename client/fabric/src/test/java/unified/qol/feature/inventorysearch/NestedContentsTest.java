package unified.qol.feature.inventorysearch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** US2.2 traversal: depth numbering, order, limits and unreadable contents. */
class NestedContentsTest {
    /** A stand-in item: a name and the items inside it. */
    record Box(String name, List<Box> inside) {
        static Box item(String name) {
            return new Box(name, List.of());
        }

        static Box of(String name, Box... inside) {
            return new Box(name, List.of(inside));
        }
    }

    private static final Function<Box, List<Box>> CHILDREN = Box::inside;

    private static List<String> names(NestedContents.Walk<Box> walk) {
        return walk.found().stream().map(f -> f.item().name() + "@" + f.depth()).toList();
    }

    @Test
    void depthsInSlotOrder() {
        Box shulker = Box.of("shulker", Box.item("log"), Box.of("bundle", Box.item("torch"),
                Box.of("inner", Box.item("diamond"))), Box.item("stone"));
        var walk = NestedContents.walk(shulker, CHILDREN);
        assertEquals(List.of("log@1", "bundle@1", "torch@2", "inner@2", "diamond@3", "stone@1"), names(walk));
        assertFalse(walk.limited());
        assertFalse(walk.malformed());
    }

    @Test
    void plainItemsAndEmptyContainersHaveNoContents() {
        assertEquals(List.of(), NestedContents.walk(Box.item("log"), CHILDREN).found());
        assertEquals(List.of(), NestedContents.walk(Box.of("empty bundle"), CHILDREN).found());
    }

    /** A chain of {@code n} bundles, each inside the previous one, with an item in the innermost one. */
    private static Box chain(int n) {
        Box inner = Box.item("gem");
        for (int i = n; i >= 1; i--) {
            inner = Box.of("bundle" + i, inner);
        }
        return inner;
    }

    @Test
    void theDeepestSurvivalChainFitsTheDepthLimit() {
        // A shulker box holding a bundle with 15 bundles nested in it: the item is at depth 17.
        Box shulker = Box.of("shulker", chain(16));
        var walk = NestedContents.walk(shulker, CHILDREN);
        assertEquals(17, walk.found().getLast().depth());
        assertEquals("gem", walk.found().getLast().item().name());
        assertFalse(walk.limited());
    }

    @Test
    void deeperDataStopsAtTheDepthLimit() {
        var walk = NestedContents.walk(chain(40), CHILDREN);
        assertEquals(NestedContents.MAX_DEPTH, walk.found().stream().mapToInt(NestedContents.Found::depth).max()
                .orElseThrow());
        assertTrue(walk.limited());
        assertTrue(walk.partial());
    }

    @Test
    void aFullSurvivalShulkerOfBundlesFitsTheEntryLimit() {
        List<Box> bundles = new ArrayList<>();
        for (int b = 0; b < 27; b++) {
            List<Box> items = new ArrayList<>();
            for (int i = 0; i < 64; i++) {
                items.add(Box.item("i" + i));
            }
            bundles.add(new Box("bundle" + b, items));
        }
        var walk = NestedContents.walk(new Box("shulker", bundles), CHILDREN);
        assertEquals(27 + 27 * 64, walk.found().size());
        assertFalse(walk.limited());
    }

    @Test
    void oversizedDataStopsAtTheEntryLimit() {
        List<Box> many = new ArrayList<>();
        for (int i = 0; i < 256; i++) {
            List<Box> items = new ArrayList<>();
            for (int j = 0; j < 64; j++) {
                items.add(Box.item("x"));
            }
            many.add(new Box("b", items));
        }
        var walk = NestedContents.walk(new Box("huge", many), CHILDREN);
        assertEquals(NestedContents.MAX_ENTRIES, walk.found().size());
        assertTrue(walk.limited());
        assertTrue(walk.partial());
    }

    @Test
    void unreadableContentsKeepReadableSiblingsAndQualifyResults() {
        Box broken = Box.item("broken");
        Box shulker = Box.of("shulker", Box.item("log"), broken, Box.item("stone"));
        var walk = NestedContents.walk(shulker, b -> {
            if (b == broken) {
                throw new IllegalStateException("malformed component");
            }
            return b.inside();
        });
        assertEquals(List.of("log@1", "broken@1", "stone@1"), names(walk));
        assertTrue(walk.malformed());
        assertTrue(walk.partial());
        assertEquals(List.of(), NestedContents.walk(broken, b -> {
            throw new IllegalStateException("x");
        }).found());
    }

    @Test
    void missingHiddenAndMalformedReadsArePartialEvenWithoutAnyMatches() {
        var root = Box.item("root");
        assertTrue(NestedContents.walk(root, CHILDREN, 17, 2048, b -> true).partial());
        assertTrue(NestedContents.walk(root, b -> null).partial());
        assertTrue(NestedContents.walk(root, CHILDREN, 17, 2048, b -> {
            throw new IllegalArgumentException("broken metadata");
        }).malformed());
        assertFalse(NestedContents.walk(root, CHILDREN).partial());
    }
}
