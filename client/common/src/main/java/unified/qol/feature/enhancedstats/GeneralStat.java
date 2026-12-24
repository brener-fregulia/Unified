package unified.qol.feature.enhancedstats;

import unified.qol.search.SearchText;
import unified.qol.search.SearchableText;

/**
 * One General-tab statistic. {@link #value} is the client's counter value; the text fields are built once, when the
 * rows are built from the counter (on open and when the server sends statistics), never while drawing.
 */
public final class GeneralStat {
    private final String id;
    private final String name;
    private final StatUnit unit;
    private final int value;
    private final String formatted;
    private final String sortName;
    private final SearchableText text;

    public GeneralStat(String id, String name, StatUnit unit, int value, String formatted) {
        this.id = id;
        this.name = name;
        this.unit = unit;
        this.value = value;
        this.formatted = formatted;
        this.sortName = SearchText.fold(name);
        this.text = SearchableText.of(name, id);
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public StatUnit unit() {
        return unit;
    }

    public int value() {
        return value;
    }

    public String formatted() {
        return formatted;
    }

    public SearchableText text() {
        return text;
    }

    /** The folded name the lists sort by. */
    String sortName() {
        return sortName;
    }
}
