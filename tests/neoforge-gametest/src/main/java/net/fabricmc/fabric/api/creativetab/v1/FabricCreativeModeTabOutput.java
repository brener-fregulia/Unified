package net.fabricmc.fabric.api.creativetab.v1;

import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/** Facade over NeoForge's tab event. */
public class FabricCreativeModeTabOutput implements CreativeModeTab.Output {
    private final CreativeModeTab.Output output;

    FabricCreativeModeTabOutput(CreativeModeTab.Output output) {
        this.output = output;
    }

    @Override
    public void accept(ItemStack stack, CreativeModeTab.TabVisibility visibility) {
        output.accept(stack, visibility);
    }
}
