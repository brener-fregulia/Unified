package unified.qol.feature.keyboardmap;

import java.util.List;

/** Stable identity independent of display names, translation keys and categories. */
public record BindingOwner(String id, String name) {
    public static final BindingOwner UNKNOWN = new BindingOwner("?", "");
    public static final BindingOwner MINECRAFT = new BindingOwner("minecraft", "Minecraft");
    public static final BindingOwner UNIFIED = new BindingOwner("unified_client", "Unified");

    static BindingOwner unique(List<BindingOwner> candidates) {
        return candidates.size() == 1 ? candidates.getFirst() : UNKNOWN;
    }
}
