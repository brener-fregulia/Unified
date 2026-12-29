package unified.qol.dev;

import net.minecraft.client.gui.components.AbstractSelectionList;

/** Where a list draws a row (1.21.1: only the list may ask; test runs use Mojang's names). */
final class EraRows {
    private EraRows() {
    }

    static double middle(AbstractSelectionList<?> list, int index) {
        return (edge(list, "getRowTop", index) + edge(list, "getRowBottom", index)) / 2.0;
    }

    private static int edge(AbstractSelectionList<?> list, String name, int index) {
        try {
            var method = AbstractSelectionList.class.getDeclaredMethod(name, int.class);
            method.setAccessible(true);
            return (int) method.invoke(list, index);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
