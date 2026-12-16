package unified.qol.feature.targetinfo;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * The layers of one language for the keys whose effective text is blank (BUG-TI-02.2; target-info-v1.md §29.3).
 * Fed every entry of that language's files in the game's own load order (namespace by namespace, each resource stack
 * from the lowest-priority pack to the highest, later entries replacing earlier ones), it keeps, for each key the
 * filter accepts, the highest-priority entry with visible text and the pack of the entry that wins (the blank one).
 * Nothing else is stored, so the result stays small however many language files are loaded.
 */
final class TranslationLayers {
    /**
     * What the layers hold for a key: {@code text} is the highest-priority entry with visible text (null when every
     * entry is blank) and {@code textPack} its pack; {@code blankPack} is the pack of the winning entry when that entry
     * is blank (null when the winning entry has visible text).
     */
    record Recovery(@Nullable String text, @Nullable String textPack, @Nullable String blankPack) {
    }

    private static final class Entry {
        private String winner = "";
        private String winnerPack = "";
        private @Nullable String text;
        private @Nullable String textPack;
    }

    private final Predicate<String> keep;
    private final Map<String, Entry> entries = new HashMap<>();

    /** @param keep which keys to track; the others are skipped as they arrive */
    TranslationLayers(Predicate<String> keep) {
        this.keep = Objects.requireNonNull(keep, "keep");
    }

    /** One language-file entry, in load order (lowest priority first). */
    void add(String pack, String key, String value) {
        if (!keep.test(key)) {
            return;
        }
        Entry entry = entries.computeIfAbsent(key, k -> new Entry());
        entry.winner = value;
        entry.winnerPack = pack;
        if (EntityDetails.hasVisibleText(value)) {
            entry.text = value;
            entry.textPack = pack;
        }
    }

    /** The recovery data of every tracked key that appeared in at least one layer. */
    Map<String, Recovery> build() {
        Map<String, Recovery> out = new HashMap<>();
        entries.forEach((key, e) -> out.put(key, new Recovery(e.text, e.textPack,
                EntityDetails.hasVisibleText(e.winner) ? null : e.winnerPack)));
        return Map.copyOf(out);
    }
}
