package unified.qol.feature.inventorysearch;

import net.minecraft.world.item.ItemStack;
import unified.qol.core.item.ContainerSearch;

/**
 * Implemented on every {@code AbstractContainerScreen} by {@code ContainerScreenSearchMixin}: the screen carries its
 * own Inventory Search session, so the state is scoped to that screen object and needs no global map.
 */
public interface InventorySearchHolder extends ContainerSearch {
    @Override
    default View qolUnified$containerSearch(ItemStack stack) {
        var session = qolUnified$searchSession();
        return session == null ? null : session.preview(stack);
    }

    InventorySearchSession qolUnified$searchSession();

    void qolUnified$setSearchSession(InventorySearchSession session);

    int qolUnified$leftPos();

    int qolUnified$topPos();

    int qolUnified$imageWidth();

    int qolUnified$titleLabelX();
}
