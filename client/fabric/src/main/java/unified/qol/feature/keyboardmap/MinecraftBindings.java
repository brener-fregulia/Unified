package unified.qol.feature.keyboardmap;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import unified.qol.core.era.EraInputs;

/**
 * Reads vanilla and modded key mappings from {@link Options#keyMappings} and writes them back only through vanilla's
 * own API: {@link KeyMapping#setKey}, {@link KeyMapping#resetMapping()} and {@link Options#save()} (keymap-v1.md F-9,
 * F-10). No other storage.
 */
final class MinecraftBindings implements RemapSession.BindingStore {
    private final Options options;
    private final Map<Class<?>, BindingOwner> origins = new HashMap<>();

    private BindingOwner owner(KeyMapping mapping) {
        var site = ((MappingOrigin) mapping).unified$creator();
        if (site == null) return BindingOwner.UNKNOWN;
        if (site.creator() == Options.class) return BindingOwner.MINECRAFT;
        BindingOwner creator = classOwner(site.creator());
        if (creator == BindingOwner.UNKNOWN) return creator;
        // A bundled factory may construct mappings for its parent. Containment alone is not proof.
        var parent = FabricLoader.getInstance().getModContainer(creator.id()).flatMap(m -> m.getContainingMod());
        if (parent.isEmpty()) return creator;
        BindingOwner caller = classOwner(site.caller());
        return caller.id().equals(parent.get().getMetadata().getId()) ? caller : BindingOwner.UNKNOWN;
    }

    private BindingOwner classOwner(Class<?> creator) {
        if (creator == null) return BindingOwner.UNKNOWN;
        return origins.computeIfAbsent(creator, type -> {
            String path = type.getName().replace('.', '/') + ".class";
            return BindingOwner.unique(FabricLoader.getInstance().getAllMods().stream()
                    .filter(mod -> mod.findPath(path).isPresent())
                    .map(mod -> new BindingOwner(mod.getMetadata().getId(), mod.getMetadata().getName())).toList());
        });
    }

    private static Binding.Context context(KeyMapping mapping) {
        return Binding.Context.UNKNOWN;
    }

    MinecraftBindings(Options options) {
        this.options = options;
    }

    private KeyMapping[] registered;
    private InputConstants.Key[] keys;
    private Language language;
    private BindingCatalog cached;

    /** Cheap snapshot validation also catches assignments made outside the map and language reloads. */
    boolean changed() {
        if (language != Language.getInstance()
                || !Arrays.equals(registered, options.keyMappings)) return true;
        for (int i = 0; i < registered.length; i++) {
            if (keys[i] != KeyMappingHelper.getBoundKeyOf(registered[i])) {
                return true;
            }
        }
        return false;
    }

    /** One pass over all mappings, in vanilla's Key Binds order. */
    BindingCatalog snapshot() {
        if (cached != null && !changed()) return cached;
        language = Language.getInstance();
        registered = options.keyMappings.clone();
        keys = Arrays.stream(registered).map(KeyMappingHelper::getBoundKeyOf)
                .toArray(InputConstants.Key[]::new);
        KeyMapping[] mappings = registered.clone();
        Arrays.sort(mappings);
        var bindings = new ArrayList<Binding>(mappings.length);
        for (KeyMapping mapping : mappings) {
            InputId input = toInput(KeyMappingHelper.getBoundKeyOf(mapping));
            bindings.add(new Binding(mapping.getName(), Component.translatable(mapping.getName()).getString(),
                    mapping.getCategory().label().getString(),
                    input == null ? "" : mapping.getTranslatedKeyMessage().getString(), input,
                    toInput(mapping.getDefaultKey()), owner(mapping), context(mapping)));
        }
        return cached = new BindingCatalog(bindings);
    }

    @Override
    public void assign(String id, InputId input) {
        KeyMapping mapping = find(id);
        if (mapping != null) {
            mapping.setKey(input == null ? InputConstants.UNKNOWN : toKey(input));
            apply();
        }
    }

    @Override
    public void reset(String id) {
        KeyMapping mapping = find(id);
        if (mapping != null) {
            mapping.setKey(mapping.getDefaultKey());
            apply();
        }
    }

    private void apply() {
        KeyMapping.resetMapping();
        options.save();
    }

    private KeyMapping find(String id) {
        for (KeyMapping mapping : options.keyMappings) {
            if (mapping.getName().equals(id)) {
                return mapping;
            }
        }
        return null;
    }

    static InputId toInput(InputConstants.Key key) {
        if (key == null || key.equals(InputConstants.UNKNOWN)) {
            return null;
        }
        return key.getType() == InputConstants.Type.MOUSE ? InputId.mouse(EraInputs.sdlButton(key.getValue()))
                : InputId.key(EraInputs.scancode(key));
    }

    static InputConstants.Key toKey(InputId input) {
        return input.kind() == InputId.Kind.MOUSE ? InputConstants.Type.MOUSE.getOrCreate(EraInputs.button(input.code()))
                : EraInputs.key(input.code());
    }

    /** The OS-provided name of a physical key or mouse button (F-3). */
    static String label(InputId input) {
        return toKey(input).getDisplayName().getString();
    }

    static List<InputId> standardMouseButtons() {
        return List.of(InputId.mouse(1), InputId.mouse(3), InputId.mouse(2), InputId.mouse(4), InputId.mouse(5));
    }
}
