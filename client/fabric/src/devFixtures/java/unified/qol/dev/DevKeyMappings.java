package unified.qol.dev;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import unified.client.era.ClientEra;

/**
 * Development-only modded key mappings, registered through Fabric like any mod's, so the keyboard map can be tested
 * with modded bindings: one on Q (the same key as vanilla's Drop) and one unbound.
 */
public final class DevKeyMappings implements ClientModInitializer {
    static final String ON_Q = "key.qol_unified_dev.sample_on_q";
    static final String UNBOUND = "key.qol_unified_dev.sample_unbound";

    /** Every key Zoom has had: the game test framework restores the default options before a test starts. */
    static final Set<String> ZOOM_KEYS = ConcurrentHashMap.newKeySet();

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("qol_unified_dev", "samples"));
        KeyMappingHelper.registerKeyMapping(new KeyMapping(ON_Q, ClientEra.KEYBOARD,
                InputConstants.KEY_Q, category));
        KeyMappingHelper.registerKeyMapping(new KeyMapping(UNBOUND, ClientEra.KEYBOARD,
                InputConstants.UNKNOWN.getValue(), category));
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            KeyMapping zoom = KeyMapping.get("qol_unified.key.zoom");
            if (zoom != null) {
                ZOOM_KEYS.add(zoom.saveString());
            }
        });
    }
}
