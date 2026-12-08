package unified.qol.feature.enhancedstats;

import unified.qol.search.SearchText;
import unified.qol.search.SearchableText;

/** One Mobs-tab row: an entity type with its two counters. */
public final class MobStat {
    private final String id;
    private final String name;
    private final int killed;
    private final int killedBy;
    private final String killedText;
    private final String killedByText;
    private final String sortName;
    private final SearchableText text;

    public MobStat(String id, String name, int killed, int killedBy, String killedText, String killedByText) {
        this.id = id;
        this.name = name;
        this.killed = killed;
        this.killedBy = killedBy;
        this.killedText = killedText;
        this.killedByText = killedByText;
        this.sortName = SearchText.fold(name);
        this.text = SearchableText.of(name, id);
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public int killed() {
        return killed;
    }

    public int killedBy() {
        return killedBy;
    }

    public String killedText() {
        return killedText;
    }

    public String killedByText() {
        return killedByText;
    }

    public SearchableText text() {
        return text;
    }

    /** The folded name the lists sort by. */
    String sortName() {
        return sortName;
    }
}
