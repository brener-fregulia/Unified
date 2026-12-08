package unified.qol.feature.enhancedstats;

import java.util.List;
import org.jspecify.annotations.Nullable;
import unified.qol.search.SearchText;
import unified.qol.search.SearchableText;

/**
 * One Items-tab row: an item, or a block whose mined count the vanilla screen cannot show ({@link #blockOnly},
 * Q-ES3). {@code values} holds one entry per {@link ItemColumn}; -1 means "not applicable" (an item that is not a
 * block has no mined count; a block-only row has only a mined count), which is drawn as vanilla's "-" and never
 * counted as 0. {@link #payload} is the item stack drawn as the icon, opaque here.
 */
public final class ItemStat {
    private final String id;
    private final String name;
    private final int[] values;
    private final List<String> formatted;
    private final boolean blockOnly;
    private final @Nullable Object payload;
    private final String sortName;
    private final SearchableText text;

    /** @throws IllegalArgumentException unless there is one value and one formatted text per column */
    public ItemStat(String id, String name, int[] values, List<String> formatted, boolean blockOnly,
            @Nullable Object payload) {
        this.id = id;
        this.name = name;
        this.values = values.clone();
        this.formatted = List.copyOf(formatted);
        this.blockOnly = blockOnly;
        this.payload = payload;
        this.sortName = SearchText.fold(name);
        this.text = SearchableText.of(name, id);
        if (this.values.length != ItemColumn.ENTRIES.size() || this.formatted.size() != this.values.length) {
            throw new IllegalArgumentException("Failed requirement.");
        }
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public boolean blockOnly() {
        return blockOnly;
    }

    public @Nullable Object payload() {
        return payload;
    }

    public SearchableText text() {
        return text;
    }

    public int value(ItemColumn column) {
        return values[column.ordinal()];
    }

    public String formatted(ItemColumn column) {
        return formatted.get(column.ordinal());
    }

    /** The folded name the lists sort by. */
    String sortName() {
        return sortName;
    }
}
