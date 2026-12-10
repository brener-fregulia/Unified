package unified.qol.feature.unifiedsearch;

/**
 * Implemented on the connection's {@code SessionSearchTrees} by a Mixin: Unified Search's hosts live and die with
 * the game's own search trees (one per connection), so a disconnect drops them with it.
 */
public interface UnifiedSearchTrees {
    SearchHosts qolUnified$searchHosts();
}
