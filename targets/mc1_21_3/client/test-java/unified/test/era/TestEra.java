package unified.test.era;

import net.minecraft.client.Minecraft;
import unified.client.era.KeyEvent;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/** 1.21.8 test-only access (version adapter; never in the distributed JAR). */
public final class TestEra {
    /** What vanilla sends for one right-click on an entity: interactAt, then interact. */
    public static final int ENTITY_INTERACTIONS = 2;

    /** Vanilla cannot lock an animal's age before 26.1 and ignores the AgeLocked tag. */
    public static final boolean AGE_LOCK = false;

    /** The Shift bit of a mouse or key event. */
    public static final int SHIFT = org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT;

    private TestEra() {}

    /** The {@code gamerule} command for a rule's current name; before 1.21.11 the names were in camel case. */
    public static String gameRule(String name, Object value) {
        String old = switch (name) {
            case "advance_time" -> "doDaylightCycle";
            case "immediate_respawn" -> "doImmediateRespawn";
            case "random_tick_speed" -> "randomTickSpeed";
            case "max_entity_cramming" -> "maxEntityCramming";
            case "reduced_debug_info" -> "reducedDebugInfo";
            default -> throw new IllegalArgumentException("no name before 1.21.11 for " + name);
        };
        return "gamerule " + old + " " + value;
    }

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

    /** Before 1.21.9 the F3 overlay has no entries: nothing to set. */
    public static void debugStatus(Minecraft mc, net.minecraft.resources.ResourceLocation id, String status) {
    }

    /** Whether a vanilla F3 entry is registered; there are none before 1.21.9. */
    public static boolean debugEntryRegistered(net.minecraft.resources.ResourceLocation id) {
        return false;
    }

    /** Waits until the client has drawn the chunks around the player (MV2.3). */
    public static void waitForChunks(net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext world) {
        waitForChunks();
    }

    public static void waitForChunks(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection connection) {
        waitForChunks();
    }

    /** Vanilla's options screen, opened from the title screen. */
    public static net.minecraft.client.gui.screens.Screen options(net.minecraft.client.gui.screens.Screen parent) {
        return new net.minecraft.client.gui.screens.options.OptionsScreen(parent, Minecraft.getInstance().options);
    }

    /** Chooses the sound's file, as playing it does. */
    public static void resolve(net.minecraft.client.resources.sounds.SoundInstance sound,
            net.minecraft.client.sounds.SoundManager sounds) {
        sound.resolve(sounds);
    }

    /** A file of the vanilla pack itself, whatever packs are above it. */
    public static java.io.InputStream vanillaResource(Minecraft mc, net.minecraft.resources.ResourceLocation id)
            throws java.io.IOException {
        return mc.getVanillaPackResources().asProvider().getResourceOrThrow(id).open();
    }

    /** Vanilla's own drop of a stack by a player, without client prediction. */
    public static net.minecraft.world.entity.item.ItemEntity drop(net.minecraft.world.entity.player.Player player,
            net.minecraft.world.item.ItemStack stack) {
        return player.drop(stack, true);
    }

    public static com.mojang.blaze3d.pipeline.RenderTarget renderTarget(Minecraft mc) {
        return mc.getMainRenderTarget();
    }

    /** Opens the integrated server to the local network, keeping the world's own game mode. */
    public static boolean openToLan(net.minecraft.server.MinecraftServer server, int port) {
        return ((net.minecraft.client.server.IntegratedServer) server).publishServer(
                null, false, port);
    }

    /** The chat, for the reference run without Unified Client (EraClient is part of the client). */
    public static net.minecraft.client.gui.components.ChatComponent chat(Minecraft mc) {
        return mc.gui.getChat();
    }

    /** 1.21.8 does not record where a chat message came from, but it tags the system's own messages. */
    public static boolean fromPlayer(net.minecraft.client.GuiMessage message) {
        return message.tag() != net.minecraft.client.GuiMessageTag.system()
                && message.tag() != net.minecraft.client.GuiMessageTag.systemSinglePlayer();
    }

    /** Whether a line has the mark vanilla gives disguised chat, which 1.21.8 adds as a system message. */
    public static boolean marksDisguised(net.minecraft.client.GuiMessage message) {
        return !fromPlayer(message);
    }

    /** A player's chat message as vanilla keeps it. */
    public static net.minecraft.client.GuiMessage playerMessage(int time,
            net.minecraft.network.chat.Component content, net.minecraft.network.chat.MessageSignature signature,
            net.minecraft.client.GuiMessageTag tag) {
        return new net.minecraft.client.GuiMessage(time, content, signature, tag);
    }

    /** Every message the chat keeps, without Unified Client's accessor (test runs use Mojang's names). */
    @SuppressWarnings("unchecked")
    public static java.util.List<net.minecraft.client.GuiMessage> messages(
            net.minecraft.client.gui.components.ChatComponent chat) {
        try {
            var field = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
            field.setAccessible(true);
            return java.util.List.copyOf((java.util.List<net.minecraft.client.GuiMessage>) field.get(chat));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** The world's field of view, which 1.21.8 computes for each frame (test runs use Mojang's names). */
    public static float fov(Minecraft mc) {
        try {
            var method = net.minecraft.client.renderer.GameRenderer.class.getDeclaredMethod("getFov",
                    net.minecraft.client.Camera.class, float.class, boolean.class);
            method.setAccessible(true);
            return ((Number) method.invoke(mc.gameRenderer, mc.gameRenderer.getMainCamera(), 1.0f, true)).floatValue(); // a double up to 1.21.1
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    public static final int MOUSE_BUTTON_4 = org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_4;
    public static final int MOUSE_BUTTON_5 = org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_5;

    /** Opens or closes the whole F3 overlay. */
    public static void debugOverlay(Minecraft mc, boolean open) {
        if (mc.getDebugOverlay().showDebugScreen() != open) {
            mc.getDebugOverlay().toggleOverlay();
        }
    }

    /** A new world where time, weather and mob spawning stand still. */
    public static void freeze(net.minecraft.client.gui.screens.worldselection.WorldCreationUiState state) {
        var rules = state.getGameRules();
        rules.getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, null);
    }

    /** Vanilla's status ping of a server list entry. */
    public static void ping(net.minecraft.client.multiplayer.ServerStatusPinger pinger,
            net.minecraft.client.multiplayer.ServerData server, Runnable success) throws java.net.UnknownHostException {
        pinger.pingServer(server, () -> { }, success);
    }

    /** A mouse button event with modifier keys, as the window system sends it: Fabric's test input sends none. */
    public static void mouse(Minecraft mc, int button, int modifiers, int action) {
        if (action != 0) {
            holdModifiers(modifiers, true); // until the button's release, as in a drag
        }
        ((net.fabricmc.fabric.mixin.client.gametest.input.MouseAccessor) mc.mouseHandler).invokeOnMouseButton(
                mc.getWindow().getWindow(), button, action, modifiers);
        if (action == 0) {
            holdModifiers(modifiers, false);
        }
    }

    /** The window system's handle of the game window. */
    public static long window(Minecraft mc) {
        return mc.getWindow().getWindow();
    }

    /** Leaves the world for the title screen. */
    public static void disconnect(Minecraft mc, net.minecraft.network.chat.Component reason) {
        mc.level.disconnect();
        mc.disconnect(new net.minecraft.client.gui.screens.TitleScreen(), false);
    }

    /** An empty chat screen. */
    public static net.minecraft.client.gui.screens.Screen chatScreen() {
        return new net.minecraft.client.gui.screens.ChatScreen("");
    }

    /** A key event with modifier keys, as the window system sends it: Fabric's test input sends none. */
    public static void key(Minecraft mc, int key, int code, int modifiers, int action) {
        holdModifiers(modifiers, true);
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), key, code, action, modifiers);
        holdModifiers(modifiers, false);
    }

    /** The modifiers {@link #holdModifiers} put down itself: a key the scenario holds stays held. */
    private static final java.util.Set<Object> PUT_DOWN = new java.util.HashSet<>();

    /** 1.21.8 asks the keyboard for Shift, Control and Alt, not the event: Fabric's test keyboard must hold them. */
    @SuppressWarnings("unchecked")
    private static void holdModifiers(int modifiers, boolean down) {
        try {
            var field = Class.forName("net.fabricmc.fabric.impl.client.gametest.TestInputImpl")
                    .getDeclaredField("KEYS_DOWN");
            field.setAccessible(true);
            var held = (java.util.Set<com.mojang.blaze3d.platform.InputConstants.Key>) field.get(null);
            int[][] keys = {{org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT},
                {org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL},
                {org.lwjgl.glfw.GLFW.GLFW_MOD_ALT, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT}};
            for (int[] key : keys) {
                if ((modifiers & key[0]) != 0) {
                    var name = com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(key[1]);
                    if (down) {
                        if (held.add(name)) PUT_DOWN.add(name);
                    } else if (PUT_DOWN.remove(name)) {
                        held.remove(name);
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Leaves the level of a connection, as Save and Quit does first. */
    public static void leaveLevel(Minecraft mc, net.minecraft.network.chat.Component reason) {
        mc.level.disconnect();
    }

    /**
     * As the test module's own wait, without the four corner chunks: servers before 1.21.4 never send them, and the
     * module, made for 1.21.4, would wait for them forever.
     */
    private static void waitForChunks() {
        boolean[] done = {false};
        for (int tick = 0; tick < 1200; tick++) {
            net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl.runOnClient(
                    () -> done[0] = chunksDrawn(Minecraft.getInstance()));
            if (done[0]) {
                return;
            }
            net.fabricmc.fabric.impl.client.gametest.threading.ThreadingImpl.runTick();
        }
        throw new AssertionError("the chunks around the player were not drawn in 60 seconds");
    }

    private static boolean chunksDrawn(Minecraft mc) {
        int distance = mc.options.getEffectiveRenderDistance();
        var centre = mc.player.chunkPosition();
        for (int x = -distance; x <= distance; x++) {
            for (int z = -distance; z <= distance; z++) {
                boolean corner = Math.abs(x) == distance && Math.abs(z) == distance;
                if (!corner && mc.level.getChunk(centre.x + x, centre.z + z,
                        net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) == null) {
                    return false;
                }
            }
        }
        return ((net.fabricmc.fabric.mixin.client.gametest.ClientWorldAccessor) mc.level).getChunkUpdaters().isEmpty()
                && mc.levelRenderer.hasRenderedAllSections();
    }
}
