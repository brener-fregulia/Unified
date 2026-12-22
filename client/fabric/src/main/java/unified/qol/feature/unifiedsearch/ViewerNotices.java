package unified.qol.feature.unifiedsearch;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import unified.qol.core.gui.RecipeViewers;
import unified.qol.core.gui.RecipeViewers.SearchUse;
import unified.qol.ui.FeatureNotices;

/** Unified Settings says, for each installed recipe viewer, whether its search uses Unified Search (RV3). */
public final class ViewerNotices {
    public static final String PREFIX = "qol_unified.unified_search.viewer.";
    public static final String USED = PREFIX + "used";
    public static final String CHOOSE = PREFIX + "choose";
    public static final String UNAVAILABLE = PREFIX + "unavailable";

    private ViewerNotices() {
    }

    public static void register() {
        FeatureNotices.register(UnifiedSearchSettings.ID, ViewerNotices::lines);
    }

    private static List<Component> lines() {
        List<Component> lines = new ArrayList<>();
        for (String id : RecipeViewers.installed()) {
            RecipeViewers.Viewer viewer = RecipeViewers.attached(id);
            String key = key(viewer == null ? null : viewer.searchUse(), Minecraft.getInstance().level != null);
            if (key != null) {
                String name = FabricLoader.getInstance().getModContainer(id).map(m -> m.getMetadata().getName())
                        .orElse(id);
                lines.add(Component.translatable(key, name));
            }
        }
        return lines;
    }

    /** Null: nothing certain to say (a viewer that starts only in a world, seen from the title screen). */
    static @Nullable String key(@Nullable SearchUse use, boolean inWorld) {
        if (use == SearchUse.USED) {
            return USED;
        }
        if (use == SearchUse.PLAYER_CHOICE) {
            return CHOOSE;
        }
        return use == SearchUse.UNAVAILABLE || inWorld ? UNAVAILABLE : null;
    }
}
