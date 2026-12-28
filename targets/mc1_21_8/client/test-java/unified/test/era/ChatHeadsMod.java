package unified.test.era;

import java.util.UUID;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.multiplayer.PlayerInfo;

/** What the Chat Heads mod adds to a chat message, observed without Unified's code (1.21.8, test only). */
public final class ChatHeadsMod {
    /** Where the mod draws the face in a chat line, from the left, in GUI pixels. */
    public static final int CHAT_LEFT = 10;

    private ChatHeadsMod() {
    }

    /** The player whose head the mod draws beside the message, or null: text has no head glyphs before 1.21.9. */
    public static UUID beside(GuiMessage message) {
        try {
            Object data = message.getClass().getMethod("chatheads$getHeadData").invoke(message);
            var player = (PlayerInfo) data.getClass().getMethod("playerInfo").invoke(data);
            return player == null ? null : player.getProfile().getId();
        } catch (NoSuchMethodException absent) {
            return null; // the mod is not installed
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Heads of a message in a game without Unified. */
    public static int heads(GuiMessage message) {
        return beside(message) == null ? 0 : 1;
    }
}
