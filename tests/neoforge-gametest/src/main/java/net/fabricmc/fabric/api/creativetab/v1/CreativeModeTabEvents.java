package net.fabricmc.fabric.api.creativetab.v1;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/** Facade over NeoForge's tab event. */
public final class CreativeModeTabEvents {
    private record Added(ResourceKey<CreativeModeTab> tab, ModifyOutput listener) {
    }

    private static final List<Added> ADDED = new ArrayList<>();

    private CreativeModeTabEvents() {
    }

    public static void install(IEventBus modBus) {
        modBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            for (Added added : ADDED) {
                if (added.tab.equals(event.getTabKey())) {
                    added.listener.modifyOutput(new FabricCreativeModeTabOutput(event));
                }
            }
        });
    }

    public static Event<ModifyOutput> modifyOutputEvent(ResourceKey<CreativeModeTab> tab) {
        return Event.of(listener -> ADDED.add(new Added(tab, listener)));
    }

    public interface ModifyOutput {
        void modifyOutput(FabricCreativeModeTabOutput output);
    }
}
