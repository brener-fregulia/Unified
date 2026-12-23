package unified.qol.feature.lightoverlay;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Bounds, budget, invalidation and world changes of the reading cache (light-overlay-v1.md §5, LO-AC-3 to LO-AC-6). */
class LightSectionsTest {
    private final LightSections sections = new LightSections();
    private final List<LightSections.Key> sampled = new ArrayList<>();
    private final Set<Long> unloaded = new HashSet<>();
    private int light = 7;
    private long now;

    private int[] sample(int x, int y, int z) {
        if (unloaded.contains((long) x << 32 | z & 0xFFFFFFFFL)) {
            return null;
        }
        sampled.add(new LightSections.Key(x, y, z));
        return new int[] {LightLabel.pack(8, 8, 8, light, 15, 16, false)};
    }

    private boolean tick(int x, int y, int z, int horizontal, int vertical) {
        return sections.tick(x, y, z, horizontal, vertical, -4, 19, now++, this::sample);
    }

    private void settle(int x, int y, int z, int horizontal, int vertical) {
        for (int i = 0; i < 200 && tick(x, y, z, horizontal, vertical); i++) {
            // until nothing changes
        }
    }

    private int blockAt(int x, int y, int z) {
        int[] found = {-1};
        sections.visit(x, y, z, 1, 1, 10, (a, b, c, label) -> found[0] = LightLabel.block(label));
        return found[0];
    }

    @Test
    void labelsRoundTrip() {
        for (int value = 0; value < 16; value++) {
            int label = LightLabel.pack(value, 15 - value, 3, value, 15 - value, value, value % 2 == 0);
            assertEquals(value, LightLabel.x(label));
            assertEquals(15 - value, LightLabel.y(label));
            assertEquals(3, LightLabel.z(label));
            assertEquals(value, LightLabel.block(label));
            assertEquals(15 - value, LightLabel.sky(label));
            assertEquals(value, LightLabel.height(label));
            assertEquals(value % 2 == 0, LightLabel.hint(label));
        }
        assertEquals(LightLabel.MAX_HEIGHT, LightLabel.height(LightLabel.pack(0, 0, 0, 0, 0, 99, true)));
    }

    @Test
    void samplesNearestFirstWithinTheBudget() {
        tick(8, 72, 8, 32, 16);
        assertEquals(LightSections.PER_TICK, sampled.size());
        assertEquals(new LightSections.Key(0, 4, 0), sampled.getFirst());
    }

    @Test
    void keepsOnlySectionsInRangeWhenThePlayerMovesFast() {
        for (int x = 0; x < 100_000; x += 500) {
            tick(x, 72, 8, 32, 16);
            assertTrue(sections.size() <= LightSections.PER_TICK + 1);
        }
        settle(8, 72, 8, 32, 16);
        assertTrue(sections.size() <= 5 * 5 * 3, "at most the sections a range of 32 by 16 touches");
    }

    @Test
    void aChangedSectionIsReadAgainAtOnceAndOthersAreNot() {
        settle(8, 72, 8, 4, 2);
        sampled.clear();
        light = 3;
        assertFalse(tick(8, 72, 8, 4, 2));
        assertEquals(7, blockAt(8, 72, 8));
        sections.dirty(0, 4, 0);
        sections.dirty(9, 9, 9);
        assertEquals(7, blockAt(8, 72, 8), "the old number stays until the new one is known");
        assertTrue(tick(8, 72, 8, 4, 2));
        assertEquals(List.of(new LightSections.Key(0, 4, 0)), sampled);
        assertEquals(3, blockAt(8, 72, 8));
    }

    @Test
    void aMissedChangeAppearsAfterTheMaximumAge() {
        settle(8, 72, 8, 4, 2);
        light = 1;
        for (int i = 0; i <= LightSections.MAX_AGE + 1; i++) {
            tick(8, 72, 8, 4, 2);
        }
        assertEquals(1, blockAt(8, 72, 8));
    }

    @Test
    void unloadedChunksShowNothingAndUseNoBudget() {
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                if (x != 2 || z != 2) {
                    unloaded.add((long) x << 32 | z & 0xFFFFFFFFL);
                }
            }
        }
        tick(8, 72, 8, 32, 2);
        assertEquals(Set.of(2), new HashSet<>(sampled.stream().map(LightSections.Key::x).toList()));
        assertTrue(sections.unload(2, 2));
        assertEquals(0, sections.size());
        unloaded.clear();
        settle(8, 72, 8, 4, 2);
        assertEquals(7, blockAt(8, 72, 8), "a chunk that arrives later is read");
        unloaded.add(0L);
        sections.dirtyColumn(0, 0);
        assertTrue(tick(8, 72, 8, 4, 2));
        assertEquals(-1, blockAt(8, 72, 8), "a chunk lost without an event disappears when read again");
    }

    @Test
    void clearForgetsTheWorldAndTheLabelLimitHolds() {
        settle(8, 72, 8, 32, 16);
        int[] visited = {0};
        assertEquals(3, sections.visit(8, 72, 8, 32, 16, 3, (x, y, z, label) -> visited[0]++));
        assertEquals(3, visited[0]);
        sections.clear();
        assertEquals(0, sections.visit(8, 72, 8, 32, 16, 3, (x, y, z, label) -> visited[0]++));
    }

    @Test
    void negativeCoordinatesAndWorldLimits() {
        settle(-8, -60, -8, 4, 16);
        sampled.forEach(key -> assertTrue(key.y() >= -4 && key.x() < 0 && key.z() < 0, key.toString()));
        assertEquals(7, sections.visit(-8, -56, -8, 0, 0, 5, (x, y, z, label) ->
                assertArrayEquals(new int[] {-8, -56, -8}, new int[] {x, y, z})) == 1 ? 7 : -1);
    }

    @Test
    void digitsStayInsideTheirWidthAndDiffer() {
        Set<List<Double>> shapes = new HashSet<>();
        for (int value = 0; value < 16; value++) {
            List<Double> shape = new ArrayList<>();
            double width = LightDigits.width(value);
            LightDigits.emit(value, (u0, v0, u1, v1) -> {
                assertTrue(u0 >= 0 && u0 < u1 && u1 <= width + 1e-9 && v0 >= 0 && v0 < v1 && v1 <= 1);
                shape.addAll(List.of(u0, v0, u1, v1));
            });
            assertTrue(shapes.add(shape), "unique " + value);
        }
    }
}
