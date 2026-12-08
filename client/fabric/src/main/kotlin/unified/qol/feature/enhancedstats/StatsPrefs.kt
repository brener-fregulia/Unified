package unified.qol.feature.enhancedstats

/** One tab's remembered view: sort key, direction and (General only) unit group. */
data class TabView(
    @get:JvmName("sort") val sort: SortKey,
    @get:JvmName("descending") val descending: Boolean,
    @get:JvmName("group") val group: UnitGroup,
) {
    fun withSort(sort: SortKey, descending: Boolean): TabView = copy(sort = sort, descending = descending)

    fun withGroup(group: UnitGroup): TabView = copy(group = group)
}

/**
 * The screen preferences remembered between sessions (Q-ES1): the last tab, hide zeros, and each tab's view. Stored as
 * the feature's `last_tab` and `hide_zeros` settings and its `view` map (one entry per tab; enhanced-statistics-v1.md
 * §7). Reading is lenient: an unknown tab, a sort a tab does not offer, or a missing entry falls back to the default,
 * so an edited or older configuration never breaks the screen. Immutable.
 */
class StatsPrefs(
    @get:JvmName("tab") val tab: StatsTab,
    @get:JvmName("hideZeros") val hideZeros: Boolean,
    views: Map<StatsTab, TabView>,
) {
    private val views: Map<StatsTab, TabView> = StatsTab.entries.associateWith { views[it] ?: DEFAULT_VIEW }

    fun view(tab: StatsTab): TabView = views.getValue(tab)

    fun withTab(tab: StatsTab): StatsPrefs = StatsPrefs(tab, hideZeros, views)

    fun withHideZeros(hide: Boolean): StatsPrefs = StatsPrefs(tab, hide, views)

    fun withView(tab: StatsTab, view: TabView): StatsPrefs = StatsPrefs(this.tab, hideZeros, views + (tab to view))

    /** The `view` map setting's value: `{tab: {sort, descending, group}}`, every tab present. */
    fun viewSetting(): Map<String, Map<String, Any>> = StatsTab.entries.associate { tab ->
        val v = view(tab)
        tab.id to mapOf(SORT to v.sort.id, DESCENDING to v.descending, GROUP to v.group.id)
    }

    override fun equals(other: Any?): Boolean =
        other is StatsPrefs && other.tab == tab && other.hideZeros == hideZeros && other.views == views

    override fun hashCode(): Int = listOf(tab, hideZeros, views).hashCode()

    companion object {
        const val SORT = "sort"
        const val DESCENDING = "descending"
        const val GROUP = "group"

        /** Alphabetical, ascending, all groups: the approved default order for every tab. */
        @JvmField
        val DEFAULT_VIEW = TabView(SortKey.NAME, false, UnitGroup.ALL)

        @JvmField
        val DEFAULTS = StatsPrefs(StatsTab.GENERAL, false, emptyMap())

        @JvmStatic
        fun read(lastTab: String?, hideZeros: Boolean, view: Map<String, Map<String, Any>>?): StatsPrefs {
            val views = HashMap<StatsTab, TabView>()
            for (tab in StatsTab.entries) {
                val entry = view?.get(tab.id) ?: continue
                val sort = SortKey.byId(entry[SORT] as? String)?.takeIf { it in tab.sorts } ?: SortKey.NAME
                val descending = entry[DESCENDING] as? Boolean ?: false
                val group = (UnitGroup.byId(entry[GROUP] as? String) ?: UnitGroup.ALL)
                    .takeIf { tab == StatsTab.GENERAL } ?: UnitGroup.ALL
                views[tab] = TabView(sort, descending, group)
            }
            return StatsPrefs(StatsTab.byId(lastTab) ?: StatsTab.GENERAL, hideZeros, views)
        }
    }
}
