package unified.qol.feature.lightoverlay;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The bounded per-section cache of light readings (light-overlay-v1.md §5). Plain Java and single-threaded: the
 * client thread owns it. Only sections within the range are kept; each tick samples at most {@link #PER_TICK} missing
 * or changed ones, nearest first, and re-reads at most one old section, so a change no event reported still appears.
 */
final class LightSections {
    static final int PER_TICK = 4;
    /** An unchanged section is read again after this many ticks. */
    static final int MAX_AGE = 100;

    /** Reads one section. */
    interface Sampler {
        /** The readings of a section, or null while its chunk is not loaded. */
        int[] sample(int x, int y, int z);
    }

    record Key(int x, int y, int z) {
    }

    private static final class Entry {
        int[] labels;
        long sampled;
        boolean dirty;
    }

    private final Map<Key, Entry> entries = new HashMap<>();
    private int samples;

    void clear() {
        entries.clear();
    }

    /** A block or light change inside a section. The readings stay until the section is sampled again. */
    void dirty(int x, int y, int z) {
        Entry entry = entries.get(new Key(x, y, z));
        if (entry != null) {
            entry.dirty = true;
        }
    }

    /** A chunk was replaced: every section of the column is read again. */
    void dirtyColumn(int x, int z) {
        entries.forEach((key, entry) -> {
            if (key.x == x && key.z == z) {
                entry.dirty = true;
            }
        });
    }

    /** A chunk left the client: its readings disappear at once. */
    boolean unload(int x, int z) {
        return entries.keySet().removeIf(key -> key.x == x && key.z == z);
    }

    /**
     * Follows the player and samples within the budget.
     *
     * @return whether any reading changed or left
     */
    boolean tick(int blockX, int blockY, int blockZ, int horizontal, int vertical, int minSection, int maxSection,
            long now, Sampler sampler) {
        int x0 = blockX - horizontal >> 4;
        int x1 = blockX + horizontal >> 4;
        int z0 = blockZ - horizontal >> 4;
        int z1 = blockZ + horizontal >> 4;
        int y0 = Math.max(blockY - vertical >> 4, minSection);
        int y1 = Math.min(blockY + vertical >> 4, maxSection);
        boolean changed = entries.keySet().removeIf(k -> k.x < x0 || k.x > x1 || k.z < z0 || k.z > z1
                || k.y < y0 || k.y > y1);
        List<Key> pending = new ArrayList<>();
        Key oldest = null;
        long oldestTime = now - MAX_AGE;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) {
                    Key key = new Key(x, y, z);
                    Entry entry = entries.get(key);
                    if (entry == null || entry.dirty) {
                        pending.add(key);
                    } else if (entry.sampled <= oldestTime) {
                        oldest = key;
                        oldestTime = entry.sampled;
                    }
                }
            }
        }
        pending.sort(Comparator.comparingLong(k -> distance(k, blockX, blockY, blockZ)));
        int budget = PER_TICK;
        for (Key key : pending) {
            if (budget == 0) {
                break;
            }
            int[] labels = sampler.sample(key.x, key.y, key.z);
            if (labels == null) {
                changed |= entries.remove(key) != null; // not loaded costs nothing and is asked again next tick
                continue;
            }
            budget--;
            changed |= store(key, labels, now);
        }
        if (oldest != null) {
            int[] labels = sampler.sample(oldest.x, oldest.y, oldest.z);
            changed |= labels == null ? entries.remove(oldest) != null : store(oldest, labels, now);
        }
        return changed;
    }

    private boolean store(Key key, int[] labels, long now) {
        samples++;
        Entry entry = entries.computeIfAbsent(key, k -> new Entry());
        boolean changed = !java.util.Arrays.equals(entry.labels, labels);
        entry.labels = labels;
        entry.sampled = now;
        entry.dirty = false;
        return changed;
    }

    private static long distance(Key key, int x, int y, int z) {
        long dx = key.x * 16L + 8 - x;
        long dy = key.y * 16L + 8 - y;
        long dz = key.z * 16L + 8 - z;
        return dx * dx + dy * dy + dz * dz;
    }

    interface Visitor {
        void label(int x, int y, int z, int label);
    }

    /** Every reading whose space lies in the vertical cylinder around the block position, up to {@code max}. */
    int visit(int blockX, int blockY, int blockZ, int horizontal, int vertical, int max, Visitor visitor) {
        List<Key> keys = new ArrayList<>(entries.keySet());
        keys.sort(Comparator.comparingLong(k -> distance(k, blockX, blockY, blockZ)));
        int count = 0;
        for (Key key : keys) {
            for (int label : entries.get(key).labels) {
                int x = key.x * 16 + LightLabel.x(label);
                int y = key.y * 16 + LightLabel.y(label);
                int z = key.z * 16 + LightLabel.z(label);
                int dx = x - blockX;
                int dz = z - blockZ;
                if (dx * dx + dz * dz > horizontal * horizontal || Math.abs(y - blockY) > vertical) {
                    continue;
                }
                if (count++ == max) {
                    return max;
                }
                visitor.label(x, y, z, label);
            }
        }
        return count;
    }

    int size() {
        return entries.size();
    }

    /** Sections sampled since the start; for tests. */
    int samples() {
        return samples;
    }
}
