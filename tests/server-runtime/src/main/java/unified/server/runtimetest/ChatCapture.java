package unified.server.runtimetest;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.Component;

/** AT3: system messages the client received (command replies), with their styles. Client thread. */
final class ChatCapture {
    private static final List<Component> MESSAGES = new ArrayList<>();
    private static boolean installed;

    private ChatCapture() {
    }

    static synchronized void install() {
        if (!installed) {
            installed = true;
            ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
                if (!overlay) {
                    synchronized (ChatCapture.class) {
                        MESSAGES.add(message);
                    }
                }
            });
        }
    }

    static synchronized void clear() {
        MESSAGES.clear();
    }

    static synchronized List<Component> messages() {
        return List.copyOf(MESSAGES);
    }

    static List<String> texts() {
        return messages().stream().map(Component::getString).toList();
    }
}
