package unified.qol.core.era;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** The menu tab bar; 26.4 keeps the titles in the bar, not in the tabs (MV2.3 adapter). */
public final class EraTabs {
    private EraTabs() {}

    /** A screen-wide tab bar at the top, already laid out. */
    public static TabNavigationBar bar(TabManager manager, int width, Component... titles) {
        var builder = MenuTabBar.builder(manager, width);
        for (Component title : titles) {
            builder.addTab(title, new GridLayoutTab());
        }
        TabNavigationBar bar = builder.build();
        bar.arrangeElements(width);
        return bar;
    }

    /** Control and a digit select a tab. */
    public static boolean shortcut(TabNavigationBar bar, KeyEvent event) {
        return bar.keyPressed(event);
    }

    public static TabManager manager(Consumer<AbstractWidget> add, Consumer<AbstractWidget> remove,
            Consumer<Tab> selected) {
        return new TabManager(add, remove, selected, tab -> { });
    }

    public static int index(TabNavigationBar bar, Tab tab) {
        return bar.getTabs().indexOf(tab);
    }
}
