package unified.qol.feature.enhancedstats;

/** One tab's remembered view: sort key, direction and (General only) unit group. */
public record TabView(SortKey sort, boolean descending, UnitGroup group) {
    public TabView withSort(SortKey sort, boolean descending) {
        return new TabView(sort, descending, group);
    }

    public TabView withGroup(UnitGroup group) {
        return new TabView(sort, descending, group);
    }
}
