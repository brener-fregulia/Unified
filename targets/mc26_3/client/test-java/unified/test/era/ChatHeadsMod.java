package unified.test.era;

import java.util.UUID;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.contents.objects.PlayerSprite;

/** What the Chat Heads mod adds to a chat message, observed without Unified's code (version adapter, test only). */
public final class ChatHeadsMod {
    /** Where the mod draws the face in a chat line, from the left, in GUI pixels. */
    public static final int CHAT_LEFT = 9;

    private ChatHeadsMod() {
    }

    /** The player whose head the mod draws beside the message; null here: its heads are glyphs in the text. */
    public static UUID beside(GuiMessage message) {
        return null;
    }

    /** Heads of a message in a game without Unified. */
    public static int heads(GuiMessage message) {
        return heads(message.content());
    }

    private static int heads(Component c) {
        int count = c.getContents() instanceof ObjectContents object && object.contents() instanceof PlayerSprite ? 1 : 0;
        if (c.getContents() instanceof TranslatableContents translation) {
            for (Object arg : translation.getArgs()) {
                if (arg instanceof Component child) {
                    count += heads(child);
                }
            }
        }
        for (Component child : c.getSiblings()) {
            count += heads(child);
        }
        return count;
    }
}
