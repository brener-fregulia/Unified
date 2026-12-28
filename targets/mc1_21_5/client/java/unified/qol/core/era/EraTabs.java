package unified.qol.core.era;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.TabButton;
import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.network.chat.Component;
import unified.client.era.KeyEvent;

/** 1.21.5: the navigation bar is the menu tab bar and lays itself out for the width it was given (MV2.3 adapter). */
public final class EraTabs {
    private EraTabs() {}

    /** A screen-wide tab bar at the top, already laid out. */
    public static TabNavigationBar bar(TabManager manager, int width, Component... titles) {
        Tab[] tabs = new Tab[titles.length];
        for (int i = 0; i < titles.length; i++) {
            tabs[i] = new GridLayoutTab(titles[i]);
        }
        TabNavigationBar bar = TabNavigationBar.builder(manager, width).addTabs(tabs).build();
        bar.arrangeElements();
        return bar;
    }

    public static TabManager manager(Consumer<AbstractWidget> add, Consumer<AbstractWidget> remove,
            Consumer<Tab> selected) {
        return new TabManager(add, remove) {
            @Override
            public void setCurrentTab(Tab tab, boolean clickSound) {
                boolean other = tab != getCurrentTab();
                super.setCurrentTab(tab, clickSound);
                if (other) {
                    selected.accept(tab);
                }
            }
        };
    }

    public static int index(TabNavigationBar bar, Tab tab) {
        for (int i = 0; i < bar.children().size(); i++) {
            if (bar.children().get(i) instanceof TabButton button && button.tab() == tab) {
                return i;
            }
        }
        return -1;
    }

    /** Control and a digit select a tab. */
    public static boolean shortcut(TabNavigationBar bar, KeyEvent event) {
        return bar.keyPressed(event.key()); // the bar takes the key alone
    }
}
