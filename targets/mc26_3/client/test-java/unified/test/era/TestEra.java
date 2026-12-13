package unified.test.era;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/** 26.3 test-only constructors whose signatures changed in 26.4 (MV2.2 adapter; never in the distributed JAR). */
public final class TestEra {
    private TestEra() {}

    public static KeyEvent key(int key, int scancode, int modifiers) {
        return new KeyEvent(key, scancode, modifiers);
    }

    public static ServerAddress address(String host, int port) {
        return new ServerAddress(host, port);
    }

    /** Whether the command tree the server sent this client has the path (26.3: the client's Brigadier tree). */
    public static boolean hasCommand(Minecraft mc, String... path) {
        if (mc.getConnection() == null) {
            return false;
        }
        var node = (com.mojang.brigadier.tree.CommandNode<?>) mc.getConnection().getCommands().getRoot();
        for (String name : path) {
            node = node.getChild(name);
            if (node == null) {
                return false;
            }
        }
        return true;
    }
}
