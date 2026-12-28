package unified.test.chat;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import unified.server.common.Players;
import unified.test.acceptance.AcceptanceEvidence;
import unified.test.era.ChatHeadsMod;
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
                    var line = TestEra.messages(TestEra.chat(mc)).stream().filter(m -> m.content().getString().endsWith(text))
                            .findFirst().orElseThrow();
                    if (ChatHeadsMod.heads(line) != 1) {
                        throw new AssertionError("Expected one external head: " + line);
                    }
                });
                ctx.takeScreenshot("chatheads-external-only");
                String name = ctx.computeOnClient(mc -> Players.name(mc.player.getGameProfile()));
                ctx.setScreen(() -> TestEra.chatScreen());
                ctx.getInput().typeChars("/msg " + name.substring(0, name.length() - 1));
                ctx.waitTicks(7);
                ctx.takeScreenshot("chatheads-popup-external");
                ctx.setScreen(() -> null);
            }
        });
    }
}
