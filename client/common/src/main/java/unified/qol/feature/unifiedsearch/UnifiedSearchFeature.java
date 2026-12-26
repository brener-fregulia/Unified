package unified.qol.feature.unifiedsearch;

import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.jspecify.annotations.Nullable;
import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;
import unified.qol.core.gui.RecipeViewers;
import unified.qol.search.item.ItemSearchResources;

/**
 * Unified Search (unified-search-v1.md). The two search Mixins are installed once and act only while this feature is
 * active, so switching it is LIVE: the next search in the creative inventory or the recipe book follows the switch.
 * While enabled it retains the shared item search data ({@link ItemSearchResources}), which Inventory Search may also
 * retain; switching drops this feature's own prepared snapshots, never the other feature's data.
 */
public final class UnifiedSearchFeature implements Feature {
    private static volatile boolean active;
    // Set by registerHooks(), in the game only: drops the current connection's creative and recipe-book snapshots.
    private static @Nullable Runnable dropSnapshots;

    /** Installs the snapshot drop used when the switch changes and, with a recipe viewer, its search; once at client start. */
    public static void registerHooks() {
        if (RecipeViewers.present()) {
            ViewerSearch.registerHooks();
        }
        dropSnapshots = () -> {
            ClientPacketListener connection = Minecraft.getInstance().getConnection();
            if (connection != null) {
                ((UnifiedSearchTrees) connection.searchTrees()).qolUnified$searchHosts().drop();
            }
        };
    }

    @Override
    public FeatureDescriptor descriptor() {
        return UnifiedSearchSettings.DESCRIPTOR;
    }

    @Override
    public void enable(FeatureContext context) {
        Objects.requireNonNull(context, "context");
        dropSnapshots();
        if (!active) {
            ItemSearchResources.retain();
        }
        active = true;
    }

    @Override
    public void disable() {
        if (active) {
            active = false;
            ItemSearchResources.release();
        }
        dropSnapshots();
    }

    private static void dropSnapshots() {
        Runnable drop = dropSnapshots;
        if (drop != null) {
            drop.run();
        }
    }

    public static boolean isActive() {
        return active;
    }
}
