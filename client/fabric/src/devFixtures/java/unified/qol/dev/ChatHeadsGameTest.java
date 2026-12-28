package unified.qol.dev;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.ChatScreen;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.core.config.FeatureChoice;
import unified.qol.core.era.EraClient;
import unified.qol.feature.chatheads.ChatHeadComponents;
import unified.qol.feature.chatheads.PlayerHeads;
import unified.qol.feature.chatheads.ChatHeadsFeature;
import unified.qol.feature.chatheads.ChatHeadsSettings;
import unified.qol.mixin.ChatComponentAccessor;
import unified.qol.mixin.PlayerTabOverlayAccessor;
import unified.qol.ui.screen.QolWorkspace;
import unified.server.common.Players;
import unified.settings.ui.UnifiedSettingsScreen;
import unified.test.era.ChatHeadsMod;
import unified.test.era.TestEra;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.language.I18n;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.ChatLog;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.LoggedChatEvent;
import net.minecraft.client.multiplayer.chat.LoggedChatMessage;
import net.minecraft.network.chat.Component;

/**
 * Development-only client game test for Chat Heads (chat-heads-v1.md CH-AC). Uses a disposable singleplayer world in
 * {@code build/run-gametest-chatheads}; it never touches a real installation, world or server. Assertions read the
 * chat's own messages; screenshots are saved for visual review.
 */
final class ChatHeadsGameTest {
    private final ClientGameTestContext ctx;
    private TestServerContext server;
    private String name;

    ChatHeadsGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        on(core -> {
            check(core.lifecycle().state("chat_heads") == FeatureState.ACTIVE, "enabled by default");
            check(core.lifecycle().state("food_hud") == FeatureState.ACTIVE, "Food HUD still enabled");
        });
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("time set noon");
            server.runCommand("gamemode survival @a");
            singleplayer();
        }
    }

    private int[] senderFace;
    private final int[][] initialFaces = new int[10][];

    // Match the real chat glyph against the single-row popup, independent of the randomized test UUID.
    private void verifyFace(java.nio.file.Path screenshot, String label) {
        boolean expected = List.of("msg", "give", "effect", "tp", "scale-one").contains(label);
        if (!expected && !List.of("many", "scrolled", "edge", "setting-off", "master-off",
                "coexist", "same-text-objective", "unknown",
                "selectors", "items", "blocks", "coordinates").contains(label)) {
            return;
        }
        try {
            var image = javax.imageio.ImageIO.read(screenshot.toFile());
            int scale = ctx.computeOnClient(mc -> (int) mc.getWindow().getGuiScale());
            if (label.equals("coexist")) {
                int[] reference = face(image, scale, ChatHeadsMod.CHAT_LEFT, 49);
                check(matches(image, scale, 25, reference) == 1, "one external face");
                check(matches(image, scale, 26, reference) == 0, "no trailing Unified face");
                return;
            }
            if (List.of("many", "scrolled", "edge").contains(label)) {
                // Ten visible rows. Twelve Down presses shift the first visible row by three.
                int left = ctx.computeOnClient(mc -> 4 + mc.font.width("/msg CH3LongProfile10") + 2);
                for (int row = 0; row < initialFaces.length; row++) {
                    int y = 26 + (9 - row) * 12;
                    if (label.equals("many")) {
                        initialFaces[row] = face(image, scale, left, y);
                    } else if (label.equals("edge")) {
                        check(matches(image, scale, y, initialFaces[row]) == 1, "edge face " + row);
                    } else if (row < 7) {
                        check(java.util.Arrays.equals(face(image, scale, left, y), initialFaces[row + 3]),
                                "scrolled face " + row);
                    }
                }
                check(!java.util.Arrays.equals(initialFaces[0], initialFaces[1]), "distinct player skins");
                return;
            }
            if (label.equals("msg")) senderFace = face(image, scale, 9, 49);
            int matches = matches(image, scale, 26, senderFace);
            check(matches == (expected ? 1 : 0), label + " sender faces in popup row: " + matches);
        } catch (java.io.IOException error) {
            throw new AssertionError(error);
        }
    }

    private static int matches(java.awt.image.BufferedImage image, int scale, int y, int[] expected) {
        int count = 0;
        for (int x = 0; x <= image.getWidth() / scale - 8; x++) {
            if (sameFace(expected, face(image, scale, x, y))) count++;
        }
        return count;
    }

    /** Equal but for the blending of a glyph: on 1.21.11 the Chat Heads mod's popup face differs by up to 3 of 255. */
    private static boolean sameFace(int[] a, int[] b) {
        for (int i = 0; i < a.length; i++) {
            for (int shift = 0; shift <= 16; shift += 8) {
                if (Math.abs((a[i] >> shift & 0xFF) - (b[i] >> shift & 0xFF)) > 4) return false;
            }
        }
        return true;
    }

    private static int[] face(java.awt.image.BufferedImage image, int scale, int left, int fromBottom) {
        int[] pixels = new int[64];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = image.getRGB((left + i % 8) * scale, image.getHeight() - (fromBottom - i / 8) * scale);
        }
        return pixels;
    }

    private void popup(String command, String label) {
        ctx.setScreen(() -> EraTest.chat());
        ctx.getInput().typeChars(command);
        ctx.waitTicks(4);
        verifyFace(ctx.takeScreenshot("chatheads-popup-" + label), label);
    }

    private void key(String key) {
        ctx.getInput().pressKey(InputConstants.getKey("key.keyboard." + key));
        ctx.waitTicks(2);
    }

    private void suggestionSetting(boolean enabled) {
        on(core -> {
            var choice = core.choices().get("chat_heads");
            core.saveAndApply(Map.of("chat_heads", choice.withSettings(
                    choice.settings().with(ChatHeadsSettings.SUGGESTIONS, enabled))));
            check(ChatHeadsFeature.suggestionsEnabled() == enabled, "live suggestion setting");
        });
    }

    private void suggestions() {
        server.runOnServer(s -> s.getPlayerList().getPlayers().forEach(p -> Players.op(s, p)));
        ctx.waitTicks(5);
        String prefix = name.substring(0, name.length() - 1);
        popup("/msg " + prefix, "msg");
        key("tab");
        shot("popup-tab");
        ctx.getInput().typeChars(" CH3");
        key("enter");
        ctx.waitFor(mc -> ClientEra.screen(mc) == null, 40);
        check(ctx.computeOnClient(mc -> EraClient.chat(mc).getRecentChat().getLast())
                .equals("/msg " + name + " CH3"), "TAB and Enter preserve command");
        popup("/tp " + prefix, "tp");
        key("escape");
        check(ctx.computeOnClient(mc -> ClientEra.screen(mc) instanceof ChatScreen), "Escape dismisses popup");
        shot("popup-dismissed");
        suggestionSetting(false);
        popup("/msg " + prefix, "setting-off");
        suggestionSetting(true);
        setEnabled(false);
        popup("/msg " + prefix, "master-off");
        setEnabled(true);
        popup("/give " + prefix, "give");
        popup("/effect give " + prefix, "effect");
        popup("/tp @", "selectors");
        popup("/give @s sto", "items");
        popup("/setblock ~ ~ ~ sto", "blocks");
        ctx.runOnClient(mc -> mc.player.setXRot(90));
        ctx.waitTicks(3);
        popup("/setblock ", "coordinates");
        popup("/msg NobodyCH3", "unknown");
        server.runCommand("scoreboard objectives add " + name + " dummy");
        ctx.waitTicks(4);
        popup("/scoreboard objectives remove " + prefix, "same-text-objective");
        server.runCommand("scoreboard objectives remove " + name);

        // Populate the disposable connection via vanilla player-list updates. No extra logins or saved players.
        var packet = server.computeOnServer(s -> {
            var players = new java.util.ArrayList<net.minecraft.server.level.ServerPlayer>();
            for (int i = 10; i < 25; i++) {
                var profile = new com.mojang.authlib.GameProfile(new UUID(0, i), "CH3LongProfile" + i);
                var player = new net.minecraft.server.level.ServerPlayer(s, s.overworld(), profile,
                        net.minecraft.server.level.ClientInformation.createDefault());
                player.connection = s.getPlayerList().getPlayers().getFirst().connection;
                players.add(player);
            }
            return net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(players);
        });
        ctx.runOnClient(mc -> mc.player.connection.handlePlayerInfoUpdate(packet));
        popup("/msg CH3", "many");
        for (int i = 0; i < 12; i++) key("down");
        verifyFace(ctx.takeScreenshot("chatheads-popup-scrolled"), "scrolled");
        popup("/execute positioned 10000 10000 10000 positioned 10000 10000 10000 run msg CH3", "edge");
        ctx.setScreen(() -> null);
        ctx.runOnClient(mc -> {
            mc.player.connection.handlePlayerInfoRemove(new net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket(
                    packet.entries().stream().map(e -> e.profileId()).toList()));
            mc.options.guiScale().set(1);
            mc.resizeGui();
        });
        popup("/msg " + prefix, "scale-one");
        ctx.setScreen(() -> null);
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(0);
            mc.resizeGui();
        });
    }

    private void singleplayer() {
        UUID self = ctx.computeOnClient(mc -> mc.player.getUUID());
        name = ctx.computeOnClient(mc -> Players.name(mc.player.getGameProfile()));

        // CH-AC-1 / CH-AC-6: player chat gets exactly one head from the sender profile, directly before the name.
        GuiMessage hello = chat("Hello from chat heads");
        check(heads(hello) == 1, "one head");
        check(self.equals(headProfile(hello.content())), "head from the sender profile");
        check(hello.content().getString().equals(ctx.computeOnClient(mc -> "<" + Players.name(mc.player.getGameProfile())
                + "> Hello from chat heads")), "text unchanged, no space added: " + hello.content().getString());
        check(TestEra.fromPlayer(hello), "player source kept");
        // CH-AC-3: the dev profile has no textures, so the glyph shows vanilla's default skin.
        shot("01-before-name-default-skin");

        // CH-AC-4 / CH-AC-12: the report log keeps the original message; the trust tag matches the feature off.
        check(loggedHeads() == 0, "report log holds the original message");
        setEnabled(false);
        GuiMessage plain = chat("Hello without heads");
        check(heads(plain) == 0, "no head while disabled");
        check(java.util.Objects.equals(plain.tag(), hello.tag()), "same trust tag on and off");
        check(java.util.Objects.equals(plain.signature() == null, hello.signature() == null), "signature kept");

        // CH-AC-9 (C-2): enabling updates lines already in chat; nothing is duplicated or reordered.
        List<GuiMessage> before = messages();
        setEnabled(true);
        List<GuiMessage> after = messages();
        check(after.size() == before.size(), "same number of messages");
        for (int i = 0; i < after.size(); i++) {
            check(after.get(i).addedTime() == before.get(i).addedTime(), "order and time kept");
            check(after.get(i).signature() == before.get(i).signature(), "signature object kept");
            check(after.get(i).tag() == before.get(i).tag(), "tag kept");
            check(after.get(i).content().getString().equals(before.get(i).content().getString()), "text kept");
            check(heads(after.get(i)) == expectedHeads(after.get(i)), "one head per player line, none on others");
        }
        shot("02-refreshed-after-enable");

        // CH-AC-5: system messages, command output and lookalike text never get a head.
        ctx.runOnClient(mc -> mc.player.connection.sendCommand("help"));
        ctx.waitTicks(10);
        server.runCommand("tellraw @a \"<" + name + "> fake player line\"");
        server.runCommand("say from the server console");
        ctx.waitTicks(10);
        for (GuiMessage message : messages()) {
            check(heads(message) == expectedHeads(message), "head count on " + message.content().getString());
        }
        // Console /say arrives as disguised chat: no sender profile, so no head (1.21.11 also marks it as a system line).
        check(messages().stream().anyMatch(m -> TestEra.marksDisguised(m)
                && m.content().getString().startsWith("[Server]") && heads(m) == 0), "disguised chat has no head");
        shot("03-system-messages-no-head");

        // CH-AC-6 / CH-AC-9: Before Line, live, for new and existing lines.
        setPosition("before_line");
        for (GuiMessage message : messages()) {
            check(heads(message) == expectedHeads(message), "existing lines moved, never stacked: "
                    + message.content().getString());
        }
        GuiMessage line = chat("Before line message");
        check(line.content().getSiblings().size() == 2 && heads(line) == 1, "head before the line");
        shot("04-before-line");
        setPosition("before_name");

        // Styled chat types: whispers are gray italic, team chat is colored; the head must not inherit that style.
        ctx.runOnClient(mc -> mc.player.connection.sendCommand("msg " + name + " styled whisper"));
        server.runCommand("team add blue");
        server.runCommand("team modify blue color blue");
        server.runCommand("team join blue @a");
        ctx.runOnClient(mc -> mc.player.connection.sendCommand("teammsg styled team message"));
        ctx.waitTicks(10);
        shot("04b-styled-chat-types");
        server.runCommand("team remove blue");

        // CH-AC-7: a long message wraps; the head stays on the first line.
        chat("This is a long chat message that keeps going so that it has to wrap onto several lines in the chat"
                + " window at the default chat width, to check that the head stays on the first line.");
        shot("05-long-message-wrap");

        // CH-AC-8: chat scale and GUI scale; the head is text, so it scales with it.
        for (double scale : new double[] {0.5, 1.0}) {
            ctx.runOnClient(mc -> {
                mc.options.chatScale().set(scale);
                EraClient.chat(mc).rescaleChat();
            });
            chat("Chat scale " + scale);
            shot("06-chat-scale-" + scale);
        }
        for (int gui : new int[] {1, 2, 3, 4}) {
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(gui);
                mc.resizeGui();
            });
            chat("GUI scale " + gui);
            shot("07-gui-scale-" + gui);
        }
        ctx.runOnClient(mc -> {
            mc.options.guiScale().set(0);
            mc.resizeGui();
        });

        // Scrolling: open chat and scroll up; heads move with their lines.
        for (int i = 0; i < 15; i++) {
            chat("Scroll line " + i);
        }
        ctx.getInput().pressKey(o -> o.keyChat);
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> EraClient.chat(mc).scrollChat(6));
        shot("08-scrolled");
        ctx.setScreen(() -> null);

        tab("unified-on");
        setEnabled(false);
        check(messages().stream().allMatch(m -> heads(m) == 0), "disabling removes every head");
        shot("11-disabled-existing-lines");
        tab("unified-off");
        status(false, "en_us");
        setEnabled(true);
        on(core -> check(core.lifecycle().state("food_hud") == FeatureState.ACTIVE, "Food HUD unaffected"));
        chat("CH3 sender");
        suggestions();
    }

    /** Use a list objective so vanilla shows TAB even with only one integrated player. */
    private void tab(String label) {
        server.runCommand("scoreboard objectives add ch2 dummy");
        server.runCommand("scoreboard objectives setdisplay list ch2");
        ctx.waitTicks(3);
        ctx.getInput().holdKey(o -> o.keyPlayerList);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> ((PlayerTabOverlayAccessor) EraClient.tabList(mc)).qolUnified$visible()),
                "vanilla player list opens");
        shot("tab-" + label);
        ctx.getInput().releaseKey(o -> o.keyPlayerList);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> !((PlayerTabOverlayAccessor) EraClient.tabList(mc)).qolUnified$visible()),
                "vanilla player list closes");
        server.runCommand("scoreboard objectives remove ch2");
    }

    private void status(boolean external, String language) {
        if (!ctx.computeOnClient(mc -> mc.getLanguageManager().getSelected().equals(language))) {
            ctx.runOnClient(mc -> {
                mc.options.languageCode = language;
                mc.getLanguageManager().setSelected(language);
            });
            var reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
            ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
            reload.join();
        }
        ctx.setScreen(() -> QolWorkspace.open(new TitleScreen(), "chat_heads"));
        ctx.waitForScreen(UnifiedSettingsScreen.class);
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            check(QolWorkspace.of(ClientEra.screen(mc)).orElseThrow().panelShows(ChatHeadsSettings.OVERLAP) == external,
                    "overlap guidance follows mod presence");
            check(I18n.get(ChatHeadsSettings.OVERLAP).contains(language.equals("pt_br") ? "duplicatas" : "duplicates"),
                    "localized guidance " + language);
        });
        shot("status-" + language);
        ctx.getInput().setCursorPos(ctx.computeOnClient(mc -> mc.getWindow().getScreenWidth() * 0.7),
                ctx.computeOnClient(mc -> mc.getWindow().getScreenHeight() * 0.6));
        ctx.getInput().scroll(-20);
        ctx.waitTicks(3);
        ctx.runOnClient(mc -> {
            String key = "qol_unified.feature.chat_heads.setting.command_suggestions";
            check(I18n.get(key).equals(language.equals("pt_br")
                    ? "Cabeças nas sugestões de comandos" : "Heads in command suggestions"), "popup label");
            check(I18n.get(key + ".description").equals(language.equals("pt_br")
                    ? "Exibe as cabeças dos jogadores conhecidos nas sugestões de comandos."
                    : "Displays player heads next to known players in command suggestions."), "popup description");
        });
        shot("suggestion-option-" + language);
        ctx.setScreen(() -> null);
    }

    /** CH2: the external mod alone owns message decoration, including after a saved explicit enable. */
    void compareWithReference(boolean saved) {
        check(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("chat_heads"), "Chat Heads loaded");
        on(core -> {
            FeatureChoice choice = core.choices().get("chat_heads");
            check(choice.enabled() && choice.explicitEnabled() == saved, "configured switch on");
            check(choice.settings().getEnum("position").equals(saved ? "before_line" : "before_name"), "position");
            check(core.lifecycle().state("chat_heads") == FeatureState.ACTIVE, "independent lifecycle");
            check(ChatHeadsFeature.position() == null, "message decoration suppressed");
        });
        try (var world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            name = ctx.computeOnClient(mc -> Players.name(mc.player.getGameProfile()));
            UUID self = ctx.computeOnClient(mc -> mc.player.getUUID());
            GuiMessage hello = chat("Hello from chat heads");
            UUID sender = ChatHeadsMod.beside(hello) != null ? ChatHeadsMod.beside(hello) : headProfile(hello.content());
            check(heads(hello) == 1 && self.equals(sender), "one external sender head");
            shot(saved ? "saved" : "default");
            if (saved) {
                return;
            }
            setEnabled(false);
            check(heads(chat("External decoration only")) == 1, "external head survives Unified OFF");
            setEnabled(true);
            check(heads(chat("Both mods enabled")) == 1, "explicit enable never stacks");
            check(!ChatHeadsFeature.suggestionsEnabled(), "external popup overlap");
            popup("/msg " + name.substring(0, name.length() - 1), "coexist");
            ctx.setScreen(() -> null);
            GuiMessage longLine = chat("Long player message " + "wrapped text ".repeat(13) + "end");
            check(heads(longLine) == 1 && TestEra.fromPlayer(longLine), "one head across wraps");
            shot("both-enabled");
            server.runCommand("tellraw @a \"CH2 system line\"");
            ctx.runOnClient(mc -> mc.player.connection.sendCommand("msg " + name + " CH2 whisper"));
            ctx.waitTicks(10);
            List<GuiMessage> before = messages();
            check(before.stream().anyMatch(m -> m.content().getString().contains("CH2 system line") && heads(m) == 0),
                    "system message unchanged");
            check(before.stream().anyMatch(m -> m.content().getString().contains("CH2 whisper") && heads(m) <= 1),
                    "whisper not doubled");
            int reports = loggedHeads();
            for (int i = 0; i < 3; i++) {
                setPosition("before_line");
                setEnabled(false);
                setPosition("before_name");
                setEnabled(true);
                ctx.runOnClient(mc -> EraClient.chat(mc).rescaleChat());
                List<GuiMessage> after = messages();
                check(after.size() == before.size(), "history size");
                for (int j = 0; j < before.size(); j++) {
                    check(before.get(j) == after.get(j), "external message, signature, source and tag retained");
                }
                check(loggedHeads() == reports && heads(hello) == 1, "report and displayed heads unchanged");
            }
            setPosition("before_line");
            check(heads(chat("After repeated changes")) == 1, "one head after live changes");
            shot("history");
            tab("coexist");
            status(true, "en_us");
            status(true, "pt_br");
        }
    }

    /** Third launch of the same profile after the disposable reference JAR has left its mods directory. */
    void restored() {
        check(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("chat_heads"), "reference absent");
        on(core -> {
            FeatureChoice choice = core.choices().get("chat_heads");
            check(choice.enabled() && choice.explicitEnabled(), "explicit ON preserved");
            check("before_line".equals(ChatHeadsFeature.position()), "saved position effective again");
        });
        try (var world = ctx.worldBuilder().create()) {
            TestEra.waitForChunks(world);
            GuiMessage message = chat("Restored Unified decoration");
            check(heads(message) == 1 && headProfile(message.content().getSiblings().getFirst()) != null,
                    "one restored glyph before the line");
            shot("restored");
            status(false, "en_us");
        }
    }

    /** Sends chat as the local player and returns its line once displayed. */
    private GuiMessage chat(String text) {
        ctx.runOnClient(mc -> mc.player.connection.sendChat(text));
        ctx.waitFor(mc -> latestWith(mc, text) != null, 100);
        return ctx.computeOnClient(mc -> latestWith(mc, text));
    }

    private static GuiMessage latestWith(Minecraft mc, String text) {
        for (GuiMessage message : ((ChatComponentAccessor) EraClient.chat(mc)).qolUnified$allMessages()) {
            if (message.content().getString().endsWith("> " + text)) {
                return message;
            }
        }
        return null;
    }

    private List<GuiMessage> messages() {
        return ctx.computeOnClient(mc -> List.copyOf(((ChatComponentAccessor) EraClient.chat(mc))
                .qolUnified$allMessages()));
    }

    /** One head on chat sent by the local player (with a sender profile), none on anything else. */
    private int expectedHeads(GuiMessage message) {
        return TestEra.fromPlayer(message) && message.content().getString().startsWith("<" + name + "> ")
                ? 1 : 0;
    }

    private static int heads(GuiMessage message) {
        return ChatHeadComponents.countHeads(message.content()) + (ChatHeadsMod.beside(message) == null ? 0 : 1);
    }

    private static UUID headProfile(Component component) {
        if (PlayerHeads.player(component) != null) {
            return Players.id(PlayerHeads.player(component));
        }
        if (component.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) {
            for (Object arg : t.getArgs()) {
                if (arg instanceof Component c && headProfile(c) != null) {
                    return headProfile(c);
                }
            }
        }
        for (Component sibling : component.getSiblings()) {
            UUID id = headProfile(sibling);
            if (id != null) {
                return id;
            }
        }
        return null;
    }

    /** Heads found in the player messages of vanilla's report log (should be none). */
    private int loggedHeads() {
        return ctx.computeOnClient(mc -> {
            ChatLog log = mc.getReportingContext().chatLog();
            int heads = 0;
            int players = 0;
            for (int i = log.start(); i <= log.end(); i++) {
                LoggedChatEvent event = log.lookup(i);
                if (event instanceof LoggedChatMessage.Player player) {
                    players++;
                    heads += ChatHeadComponents.countHeads(player.message().decoratedContent());
                    heads += ChatHeadComponents.countHeads(player.toContentComponent());
                }
            }
            check(players > 0, "player messages logged for reporting");
            return heads;
        });
    }

    private void setEnabled(boolean enabled) {
        on(core -> core.saveAndApply(Map.of("chat_heads", core.choices().get("chat_heads").withEnabled(enabled))));
        on(core -> check(core.lifecycle().state("chat_heads")
                == (enabled ? FeatureState.ACTIVE : FeatureState.INACTIVE), "state after toggle"));
        ctx.waitTicks(2);
    }

    private void setPosition(String position) {
        on(core -> {
            FeatureChoice choice = core.choices().get("chat_heads");
            core.saveAndApply(Map.of("chat_heads", choice.withSettings(choice.settings().with("position", position))));
        });
        ctx.waitTicks(2);
    }

    private void on(java.util.function.Consumer<CoreRuntime> assertion) {
        ctx.runOnClient(mc -> assertion.accept(QolUnifiedClient.core()));
    }

    private void shot(String name) {
        ctx.waitTicks(3);
        ctx.takeScreenshot("chatheads-" + name);
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Check failed: " + message);
        }
    }
}
