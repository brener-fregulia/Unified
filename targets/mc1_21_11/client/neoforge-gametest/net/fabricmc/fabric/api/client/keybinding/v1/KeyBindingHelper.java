package net.fabricmc.fabric.api.client.keybinding.v1;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/** The facade's key registration under the name Fabric API gives it before Minecraft 26.1. */
public final class KeyBindingHelper {
    private KeyBindingHelper() {
    }

    public static KeyMapping registerKeyBinding(KeyMapping mapping) {
        return KeyMappingHelper.registerKeyMapping(mapping);
    }
}
