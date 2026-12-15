package unified.qol.feature.enhancedstats;

/** The three tabs' prepared search data, built together from one {@link StatsData} (ES2). */
public record StatsSearchIndexes(StatsSearchIndex general, StatsSearchIndex items, StatsSearchIndex mobs) {
}
