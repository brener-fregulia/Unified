package unified.client.forge;

import net.minecraft.client.Minecraft;

/** What differs between Minecraft releases in the Forge adapter (26.1.x). */
final class EraForge {
    private EraForge() {
    }

    /** Whether the player hides the HUD (F1). */
    static boolean hudHidden() {
        return Minecraft.getInstance().options.hideGui;
    }
}
