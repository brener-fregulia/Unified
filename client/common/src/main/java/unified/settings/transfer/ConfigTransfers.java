package unified.settings.transfer;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.qol.core.era.EraKeys;

/** The running client's {@link ConfigTransfer}, the start of a waiting import, and Unified's own key bindings. */
public final class ConfigTransfers {
    /**
     * Every key binding Unified registers, in the order shown. These exact names are the whole ownership rule: no
     * other binding is ever exported or changed.
     */
    static final List<String> KEY_BINDINGS = List.of("key.unified_settings.open", "key.qol_unified.open_keyboard_map",
            "qol_unified.key.zoom", "qol_unified.key.light_overlay");
    /** Named keys only: a raw scan code depends on the keyboard. */
    private static final Pattern KEY = Pattern.compile("key\\.(keyboard\\.[a-z0-9.]{1,40}|mouse\\.([a-z]{1,20}|[0-9]{1,2}))");
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_settings");

    private static @Nullable ConfigTransfer transfer;
    private static ConfigTransfer.@Nullable Applied applied;
    private static volatile Map<String, String> waitingKeys = Map.of();

    /** @param inUse the names of the bindings that already use an imported key */
    public record KeyPreview(Map<String, String> usable, int changes, int skipped, List<String> inUse) {
    }

    private ConfigTransfers() {
    }

    /** Called once by the bootstrap, before any owner reads its configuration. */
    public static void start(ConfigTransfer newTransfer) {
        transfer = newTransfer;
        applied = newTransfer.applyPending();
        ConfigTransfer.Applied result = applied;
        waitingKeys = result == null ? Map.of() : result.keys();
    }

    public static ConfigTransfer transfer() {
        ConfigTransfer current = transfer;
        if (current == null) {
            throw new IllegalStateException("Unified Client is not started");
        }
        return current;
    }

    /** What this start imported, or null. */
    public static ConfigTransfer.@Nullable Applied applied() {
        return applied;
    }

    /** Sets the key bindings of an import this start applied, once Minecraft has loaded its own options. */
    public static void onClientTick(Minecraft minecraft) {
        Map<String, String> keys = waitingKeys;
        if (keys.isEmpty()) {
            return;
        }
        waitingKeys = Map.of();
        keys = preview(minecraft, keys).usable(); // the pending file is a file too: check it again
        keys.forEach((name, key) -> EraKeys.get(name).setKey(InputConstants.getKey(key)));
        KeyMapping.resetMapping();
        minecraft.options.save();
        LOGGER.info("Imported {} key bindings", keys.size());
    }

    /** Unified's own bindings now; one on a raw scan code is left out. */
    public static Map<String, String> currentKeys() {
        Map<String, String> keys = new LinkedHashMap<>();
        for (String name : KEY_BINDINGS) {
            KeyMapping mapping = EraKeys.get(name);
            if (mapping != null && KEY.matcher(mapping.saveString()).matches()) {
                keys.put(name, mapping.saveString());
            }
        }
        return keys;
    }

    /** What setting {@code keys} would do; changes nothing. */
    public static KeyPreview preview(Minecraft minecraft, Map<String, String> keys) {
        Map<String, String> usable = new LinkedHashMap<>();
        int changes = 0;
        for (String name : KEY_BINDINGS) {
            String key = keys.get(name);
            KeyMapping mapping = EraKeys.get(name);
            if (key == null || mapping == null || !valid(key)) {
                continue;
            }
            usable.put(name, key);
            changes += key.equals(mapping.saveString()) ? 0 : 1;
        }
        List<String> inUse = new ArrayList<>();
        for (KeyMapping other : minecraft.options.keyMappings) {
            if (!other.isUnbound() && !usable.containsKey(other.getName()) && usable.containsValue(other.saveString())) {
                inUse.add(other.getName());
            }
        }
        return new KeyPreview(usable, changes, keys.size() - usable.size(), List.copyOf(inUse));
    }

    private static boolean valid(String key) {
        if (!KEY.matcher(key).matches()) {
            return false;
        }
        try {
            InputConstants.getKey(key);
            return true;
        } catch (IllegalArgumentException e) {
            return false; // a key this Minecraft does not know
        }
    }

    /** Exports the files and Unified's key bindings. */
    public static ConfigTransfer.Export export() throws IOException {
        return transfer().export(currentKeys());
    }
}
