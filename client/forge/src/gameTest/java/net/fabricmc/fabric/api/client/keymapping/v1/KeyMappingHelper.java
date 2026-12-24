package net.fabricmc.fabric.api.client.keymapping.v1;

import net.minecraft.client.KeyMapping;
import unified.test.forge.GameTests;

/** Facade for the shared scenarios: another mod's keys, registered with Forge as that mod would. */
public final class KeyMappingHelper {
    private KeyMappingHelper() {
    }

    public static KeyMapping registerKeyMapping(KeyMapping mapping) {
        GameTests.registerKey(mapping);
        return mapping;
    }
}
