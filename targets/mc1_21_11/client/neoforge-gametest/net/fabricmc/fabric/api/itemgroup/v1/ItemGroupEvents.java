package net.fabricmc.fabric.api.itemgroup.v1;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;

/** The facade's tab event under the name Fabric API gives it before Minecraft 26.1. */
public final class ItemGroupEvents {
    private ItemGroupEvents() {
    }

    public static Event<ModifyEntries> modifyEntriesEvent(ResourceKey<CreativeModeTab> tab) {
        return Event.of(listener -> CreativeModeTabEvents.modifyOutputEvent(tab)
                .register(output -> listener.modifyEntries(new FabricItemGroupEntries(output))));
    }

    public interface ModifyEntries {
        void modifyEntries(FabricItemGroupEntries entries);
    }
}
