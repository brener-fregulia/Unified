package unified.test.era;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.QueryProperties;

/** 26.4 test-only constructors: key events carry a repeat flag, addresses query properties (MV2.2 adapter). */
public final class TestEra {
    /** What vanilla sends for one right-click on an entity: one interaction. */
    public static final int ENTITY_INTERACTIONS = 1;

    /** Vanilla can lock an animal's age (since 26.1). */
    public static final boolean AGE_LOCK = true;

    /** The Shift bit of a mouse or key event. */
    public static final int SHIFT = com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT;

    private TestEra() {}

    /** The {@code gamerule} command for a rule. */
    public static String gameRule(String name, Object value) {
        return "gamerule " + name + " " + value;
    }

    public static KeyEvent key(int key, int scancode, int modifiers) {
        return new KeyEvent(key, scancode, modifiers, false);
    }

    public static ServerAddress address(String host, int port) {
        return new ServerAddress(host, port, QueryProperties.EMPTY);
    }

    /** Whether the command tree the server sent this client has the path (26.4: the suggestion box's report). */
    public static boolean hasCommand(Minecraft mc, String... path) {
        if (mc.getConnection() == null) {
            return false;
        }
        var node = mc.getConnection().commandSuggestions().dumpReport();
        for (String name : path) {
            var children = node.getAsJsonObject().getAsJsonObject("children");
            node = children == null ? null : children.get(name);
            if (node == null) {
                return false;
            }
        }
        return true;
    }

    /** Sets a vanilla F3 entry's mode (Enhanced Debug tests): "never", "inOverlay" or "alwaysOn". */
    public static void debugStatus(Minecraft mc, net.minecraft.resources.Identifier id, String status) {
        mc.debugEntries.setStatus(net.minecraft.resources.ResourceKey.create(
                net.minecraft.client.core.registries.BuiltInClientRegistries.DEBUG_SCREEN_ENTRY.key(), id),
                net.minecraft.client.gui.components.debug.DebugScreenEntryStatus.valueOf(switch (status) {
                    case "alwaysOn" -> "ALWAYS_ON";
                    case "inOverlay" -> "IN_OVERLAY";
                    default -> "NEVER";
                }));
    }

    /** Whether a vanilla F3 entry is registered, i.e. listed on the F3 + F6 screen (ED2.1 tests). */
    public static boolean debugEntryRegistered(net.minecraft.resources.Identifier id) {
        return net.minecraft.client.core.registries.BuiltInClientRegistries.DEBUG_SCREEN_ENTRY.containsKey(id);
    }

    /** Waits until the client has drawn the chunks around the player (MV2.3). */
    public static void waitForChunks(net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext world) {
        world.getConnection().waitForChunksRender();
    }

    public static void waitForChunks(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection connection) {
        connection.waitForChunksRender();
    }

    /** Vanilla's options screen, opened from the title screen. */
    public static net.minecraft.client.gui.screens.Screen options(net.minecraft.client.gui.screens.Screen parent) {
        return new net.minecraft.client.gui.screens.options.OptionsScreen(parent, Minecraft.getInstance().options);
    }

    /** Chooses the sound's file, as playing it does. */
    public static void resolve(net.minecraft.client.resources.sounds.SoundInstance sound,
            net.minecraft.client.sounds.SoundManager sounds) {
        sound.resolveAndSelectSound(sounds);
    }

    /** A file of the vanilla pack itself, whatever packs are above it. */
    public static java.io.InputStream vanillaResource(Minecraft mc, net.minecraft.resources.Identifier id)
            throws java.io.IOException {
        return mc.getVanillaPackResources().asResourceManager().getResourceOrThrow(id).open();
    }

    /** Vanilla's own drop of a stack by a player, without client prediction. */
    public static net.minecraft.world.entity.item.ItemEntity drop(net.minecraft.world.entity.player.Player player,
            net.minecraft.world.item.ItemStack stack) {
        return player.drop(stack, true, net.minecraft.util.Prediction.SERVER_ONLY);
    }

    public static com.mojang.blaze3d.pipeline.RenderTarget renderTarget(Minecraft mc) {
        return mc.gameRenderer.mainRenderTarget();
    }

    /** Opens the integrated server to the local network, keeping the world's own game mode. */
    public static boolean openToLan(net.minecraft.server.MinecraftServer server, int port) {
        return ((net.minecraft.client.server.IntegratedServer) server).publishServer(
                net.minecraft.server.MinecraftServer.MultiplayerScope.LAN, port);
    }

    /** The chat, for the reference run without Unified Client (EraClient is part of the client). */
    public static net.minecraft.client.gui.components.ChatComponent chat(Minecraft mc) {
        return mc.gui.hud.getChat();
    }

    /** Registers an F3 entry once, in the client registry 26.4 uses. */
    public static void registerDebugEntry(net.minecraft.resources.Identifier id, net.minecraft.client.gui.components.debug.DebugScreenEntry entry) {
        if (!net.minecraft.client.core.registries.BuiltInClientRegistries.DEBUG_SCREEN_ENTRY.containsKey(id)) {
            net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.DEBUG_SCREEN_ENTRY, id, entry);
        }
    }

    /** Whether a chat message came from a player. */
    public static boolean fromPlayer(net.minecraft.client.multiplayer.chat.GuiMessage message) {
        return message.source() == net.minecraft.client.multiplayer.chat.GuiMessageSource.PLAYER;
    }

    /** Whether a line has the mark vanilla gives disguised chat: a player source. */
    public static boolean marksDisguised(net.minecraft.client.multiplayer.chat.GuiMessage message) {
        return fromPlayer(message);
    }

    /** A player's chat message as vanilla keeps it. */
    public static net.minecraft.client.multiplayer.chat.GuiMessage playerMessage(int time,
            net.minecraft.network.chat.Component content, net.minecraft.network.chat.MessageSignature signature,
            net.minecraft.client.multiplayer.chat.GuiMessageTag tag) {
        return new net.minecraft.client.multiplayer.chat.GuiMessage(time, content, signature,
                net.minecraft.client.multiplayer.chat.GuiMessageSource.PLAYER, tag);
    }

    /** Every message the chat keeps, without Unified Client's accessor. */
    public static java.util.List<net.minecraft.client.multiplayer.chat.GuiMessage> messages(
            net.minecraft.client.gui.components.ChatComponent chat) {
        var all = new java.util.ArrayList<net.minecraft.client.multiplayer.chat.GuiMessage>();
        chat.setVisibleMessageFilter(all::add);
        chat.setVisibleMessageFilter(message -> true);
        return all;
    }

    /** The world's field of view as rendered last. */
    public static float fov(Minecraft mc) {
        return mc.gameRenderer.mainCamera().getFov();
    }

    public static final int MOUSE_BUTTON_4 = com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_4;
    public static final int MOUSE_BUTTON_5 = com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_5;

    /** Opens or closes the whole F3 overlay. */
    public static void debugOverlay(Minecraft mc, boolean open) {
        mc.debugEntries.setOverlayVisible(open);
    }

    /** A new world where time, weather and mob spawning stand still. */
    public static void freeze(net.minecraft.client.gui.screens.worldselection.WorldCreationUiState state) {
        var rules = state.getGameRules();
        rules.set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME, false, null);
        rules.set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_WEATHER, false, null);
        rules.set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, null);
    }

    /** Vanilla's status ping of a server list entry. */
    public static void ping(net.minecraft.client.multiplayer.ServerStatusPinger pinger,
            net.minecraft.client.multiplayer.ServerData server, Runnable success) throws java.net.UnknownHostException {
        pinger.pingServer(server, () -> { }, success, net.minecraft.server.network.EventLoopGroupHolder.remote(false));
    }

    /** A mouse button event with modifier keys, as the window system sends it: Fabric's test input sends none. */
    public static void mouse(Minecraft mc, int button, int modifiers, int action) {
        ((net.fabricmc.fabric.mixin.client.gametest.input.MouseHandlerAccessor) mc.mouseHandler).invokeOnButton(
                mc.getWindow().handle(), new net.minecraft.client.input.MouseButtonInfo(button, modifiers), action);
    }

    /** The window system's handle of the game window. */
    public static long window(Minecraft mc) {
        return mc.getWindow().handle();
    }

    /** Leaves the world for the title screen. */
    public static void disconnect(Minecraft mc, net.minecraft.network.chat.Component reason) {
        mc.disconnectFromWorld(reason);
    }

    /** An empty chat screen. */
    public static net.minecraft.client.gui.screens.Screen chatScreen() {
        return new net.minecraft.client.gui.screens.ChatScreen("", false);
    }

    /** A key event with modifier keys, as the window system sends it: Fabric's test input sends none. */
    public static void key(Minecraft mc, int key, int code, int modifiers, int action) {
        ((net.fabricmc.fabric.mixin.client.gametest.input.KeyboardHandlerAccessor) mc.keyboardHandler).invokeKeyPress(
                window(mc), action, key(key, code, modifiers));
    }

    /** Leaves the level of a connection, as Save and Quit does first. */
    public static void leaveLevel(Minecraft mc, net.minecraft.network.chat.Component reason) {
        mc.level.disconnect(reason);
    }
}
