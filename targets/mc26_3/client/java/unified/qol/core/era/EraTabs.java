package unified.qol.core.era;

import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** The menu tab bar, a class of its own since 26.2 (MV2.3 adapter). */
public final class EraTabs {
    private EraTabs() {}

    /** A screen-wide tab bar at the top, already laid out. */
    public static TabNavigationBar bar(TabManager manager, int width, Component... titles) {
        Tab[] tabs = new Tab[titles.length];
        for (int i = 0; i < titles.length; i++) {
            tabs[i] = new GridLayoutTab(titles[i]);
        }
        TabNavigationBar bar = MenuTabBar.builder(manager, width).addTabs(tabs).build();
        bar.arrangeElements(width);
        return bar;
    }

    /** Control and a digit select a tab. */
    public static boolean keyPressed(TabNavigationBar bar, KeyEvent event) {
        return bar.keyPressed(event);
    }
}
