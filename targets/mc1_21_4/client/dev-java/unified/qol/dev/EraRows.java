package unified.qol.dev;

import net.minecraft.client.gui.components.AbstractSelectionList;

/** Where a list draws a row (1.21.4). */
final class EraRows {
    private EraRows() {
    }

    static double middle(AbstractSelectionList<?> list, int index) {
        return (list.getRowTop(index) + list.getRowBottom(index)) / 2.0;
    }
}
