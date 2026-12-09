package unified.settings.neoforgetest;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import unified.settings.api.PanelArea;
import unified.settings.api.SettingsWorkspace;
import unified.settings.api.UnifiedSettingsProvider;
import unified.settings.api.WorkspaceFeature;
import unified.settings.api.WorkspaceHost;

/**
 * The test mod's synthetic Settings provider, registered explicitly by the test mod (development only). Its workspace
 * has one feature, "alpha", and counts the session callbacks the library makes (attach, opened, panel, closed), which
 * is how a module's draft is opened and dropped on cancel.
 */
public final class TestSettingsProvider implements UnifiedSettingsProvider {
    static final String FEATURE = "alpha";
    static final AtomicInteger ATTACHED = new AtomicInteger();
    static final AtomicInteger OPENED = new AtomicInteger();
    static final AtomicInteger PANELS = new AtomicInteger();
    static final AtomicInteger CLOSED = new AtomicInteger();

    @Override
    public String getModuleId() {
        return SettingsNeoForgeRuntimeTest.MOD_ID;
    }

    @Override
    public String getNameKey() {
        return "unified_settings_neoforge_test.name";
    }

    @Override
    public int getOrder() {
        return 99;
    }

    @Override
    public @Nullable Screen openSettings(@Nullable Screen parent) {
        return null;
    }

    @Override
    public @Nullable SettingsWorkspace workspace() {
        return new SettingsWorkspace() {
            @Override
            public List<WorkspaceFeature> features() {
                return List.of(new WorkspaceFeature("general", "unified_settings_neoforge_test.general", FEATURE,
                        "unified_settings_neoforge_test.alpha", "Alpha", "Test feature", List.of()));
            }

            @Override
            public void attach(WorkspaceHost host) {
                ATTACHED.incrementAndGet();
            }

            @Override
            public void opened() {
                OPENED.incrementAndGet();
            }

            @Override
            public void panel(String featureId, PanelArea area) {
                PANELS.incrementAndGet();
                area.add(new StringWidget(area.getX(), area.getY(), area.getWidth(), 20,
                        Component.literal("Alpha panel"), area.getFont()));
            }

            @Override
            public void closed() {
                CLOSED.incrementAndGet();
            }
        };
    }
}
