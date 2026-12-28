package unified.test.era;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/** A chat text's events (version adapter). */
public final class EraEvents {
    static { // before 1.21.5 a hover event's codecs name registered items
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private EraEvents() {
    }

    public static ClickEvent suggest(String command) {
        return new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command);
    }

    public static HoverEvent text(Component shown) {
        return new HoverEvent(HoverEvent.Action.SHOW_TEXT, shown);
    }
}
