package unified.client.forge;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModInfo;

/** What differs between Minecraft releases in the Forge adapter (1.21.11; its names, not the table's). */
final class EraForge {
    private EraForge() {
    }

    /** Whether the player hides the HUD (F1). */
    static boolean hudHidden() {
        return Minecraft.getInstance().options.hideGui;
    }

    /** The mod list: one instance here, static methods since 26.1. */
    static Optional<? extends ModContainer> mod(String id) {
        return ModList.get().getModContainerById(id);
    }

    static boolean isLoaded(String id) {
        return ModList.get().isLoaded(id);
    }

    static List<IModInfo> mods() {
        return ModList.get().getMods();
    }

    static void addReloadListener(RegisterClientReloadListenersEvent event, PreparableReloadListener listener) {
        event.registerReloadListener(listener);
    }
}
