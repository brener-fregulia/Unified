package unified.qol.dev.mixin;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Development-only (Unified Search game test): the creative search box, tab selection and refresh. */
@Mixin(CreativeModeInventoryScreen.class)
public interface CreativeScreenAccess {
    @Accessor("searchBox")
    EditBox qolDev$searchBox();

    @Invoker("selectTab")
    void qolDev$selectTab(CreativeModeTab tab);

    @Invoker("refreshSearchResults")
    void qolDev$refreshSearchResults();
}
