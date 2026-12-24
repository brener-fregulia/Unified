package unified.qol.core.item;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import unified.client.era.ClientEra;

/** Screen-owned search presentation shared by container tooltips and interactive panels. */
public interface ContainerSearch {
    @Nullable View qolUnified$containerSearch(ItemStack stack);

    static @Nullable View of(ItemStack stack) {
        return ClientEra.screen(Minecraft.getInstance()) instanceof ContainerSearch screen
                ? screen.qolUnified$containerSearch(stack) : null;
    }

    interface View {
        Component label();

        /** Whether anything inside matches the query (Inventory Tabs marks the box's tab, SA3.1). */
        default boolean hasMatches() {
            return true;
        }

        /** Ordinal counts occupied cells only, in the same order as the container component. */
        void draw(GuiGraphicsExtractor graphics, Font font, int ordinal, int x, int y);
    }
}
