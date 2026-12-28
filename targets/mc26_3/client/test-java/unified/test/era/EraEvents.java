package unified.test.era;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/** A chat text's events (version adapter). */
public final class EraEvents {
    private EraEvents() {
    }

    public static ClickEvent suggest(String command) {
        return new ClickEvent.SuggestCommand(command);
    }

    public static HoverEvent text(Component shown) {
        return new HoverEvent.ShowText(shown);
    }
}
