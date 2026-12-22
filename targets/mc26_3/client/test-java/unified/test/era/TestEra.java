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

    /** SA1 prototype: draw after the screen (26.3 passes the mouse and frame time too; 26.4 does not). */
    public static void afterExtract(net.minecraft.client.gui.screens.Screen screen,
            java.util.function.BiConsumer<net.minecraft.client.gui.screens.Screen,
                    net.minecraft.client.gui.GuiGraphicsExtractor> draw) {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> draw.accept(s, g));
    }

    /** Sets a vanilla F3 entry's mode (Enhanced Debug tests): "never", "inOverlay" or "alwaysOn". */
    public static void debugStatus(Minecraft mc, net.minecraft.resources.Identifier id, String status) {
        mc.debugEntries.setStatus(id, net.minecraft.client.gui.components.debug.DebugScreenEntryStatus.valueOf(
                switch (status) {
                    case "alwaysOn" -> "ALWAYS_ON";
                    case "inOverlay" -> "IN_OVERLAY";
                    default -> "NEVER";
                }));
    }

    /** Whether a vanilla F3 entry is registered, i.e. listed on the F3 + F6 screen (ED2.1 tests). */
    public static boolean debugEntryRegistered(net.minecraft.resources.Identifier id) {
        return net.minecraft.client.gui.components.debug.DebugScreenEntries.getEntry(id) != null;
    }
}
