package unified.test.chat;

import java.util.ArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import unified.test.acceptance.AcceptanceEvidence;
import unified.test.era.TestEra;

/** Reference-only control. Observe the real chat through vanilla's line filter without a Unified accessor. */
public final class ChatReferenceTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        AcceptanceEvidence.run(ctx, () -> {
            var loader = FabricLoader.getInstance();
            if (loader.isModLoaded("unified_client") || !loader.isModLoaded("chat_heads")) {
                throw new AssertionError("Expected Chat Heads without Unified Client");
            }
            try (var world = ctx.worldBuilder().create()) {
                TestEra.waitForChunks(world);
                String text = "CH2 external control";
                ctx.runOnClient(mc -> mc.player.connection.sendChat(text));
                ctx.waitTicks(15);
                ctx.runOnClient(mc -> {
                    var lines = new ArrayList<GuiMessage>();
                    var chat = TestEra.chat(mc);
                    chat.setVisibleMessageFilter(lines::add);
                    chat.setVisibleMessageFilter(message -> true);
                    var line = lines.stream().filter(m -> m.content().getString().endsWith(text))
                            .findFirst().orElseThrow();
                    if (heads(line.content()) != 1) {
                        throw new AssertionError("Expected one external head: " + line);
                    }
                });
                ctx.takeScreenshot("chatheads-external-only");
                String name = ctx.computeOnClient(mc -> mc.player.getGameProfile().name());
                ctx.setScreen(() -> new net.minecraft.client.gui.screens.ChatScreen("", false));
                ctx.getInput().typeChars("/msg " + name.substring(0, name.length() - 1));
                ctx.waitTicks(7);
                ctx.takeScreenshot("chatheads-popup-external");
                ctx.setScreen(() -> null);
            }
        });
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
