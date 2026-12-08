package unified.qol.feature.enhancedstats

/**
 * Which rows the Items tab gets (enhanced-statistics-v1.md §2.6 G5, Q-ES3), free of Minecraft types.
 *
 * Vanilla lists items with an item counter above 0, plus `block.asItem()` for every mined block, and reads a row's
 * mined count from the item's own block. So a mined block whose item places another block (a wall torch: its item is
 * the torch, which places the standing torch) or that has no item (air) is never shown, and a row may appear for an
 * item whose own block was never mined. Here:
 * - item rows: items with an item counter above 0, and items whose own block (the one they place) was mined;
 * - block-only rows: mined blocks that no item row shows, in their recorded order.
 *
 * @param itemOf the block's item, or null when it has none (`asItem()` is air)
 * @param blockOf the block an item places, or null when it is not a block item
 */
object ItemRowRules {
    class Plan<I, B>(@get:JvmName("items") val items: List<I>, @get:JvmName("blocksOnly") val blocksOnly: List<B>)

    @JvmStatic
    fun <I : Any, B : Any> plan(itemsWithCounters: Collection<I>, mined: Map<B, Int>, itemOf: (B) -> I?,
            blockOf: (I) -> B?): Plan<I, B> {
        val items = LinkedHashSet(itemsWithCounters)
        for ((block, count) in mined) {
            val item = itemOf(block) ?: continue
            if (count > 0 && blockOf(item) == block) items.add(item)
        }
        val shown = items.mapNotNull(blockOf).toSet()
        val blocksOnly = mined.filter { (block, count) -> count > 0 && block !in shown }.keys.toList()
        return Plan(items.toList(), blocksOnly)
    }
}
