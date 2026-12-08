package unified.qol.feature.enhancedstats;

import java.util.List;

/** A General-tab section: one unit group's rows, under its header. */
public record GeneralSection(StatUnit unit, List<GeneralStat> rows) {
    public GeneralSection {
        rows = List.copyOf(rows);
    }
}
