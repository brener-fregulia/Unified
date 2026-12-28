package net.fabricmc.fabric.api.itemgroup.v1;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/** See {@link ItemGroupEvents}. */
public class FabricItemGroupEntries implements CreativeModeTab.Output {
    private final CreativeModeTab.Output output;

    FabricItemGroupEntries(CreativeModeTab.Output output) {
        this.output = output;
    }

    @Override
    public void accept(ItemStack stack, CreativeModeTab.TabVisibility visibility) {
        output.accept(stack, visibility);
    }
}
