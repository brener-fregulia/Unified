package unified.qol.dev;

import java.util.Objects;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.era.ClientEra;
import unified.protocol.Capabilities;
import unified.qol.core.companion.CompanionClient;

/**
 * Development-only: this client, on any loader, joins a real dedicated server with Unified Server and negotiates, twice.
 * {@code tests/packaged/dedicated.py} starts the server, names its port and checks the server's side.
 */
final class CompanionTcpGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified_dev");

    private final ClientGameTestContext ctx;

    CompanionTcpGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        String address = "127.0.0.1:" + Objects.requireNonNull(System.getenv("UNIFIED_TEST_SERVER_PORT"), "server port");
        for (int visit = 1; visit <= 2; visit++) {
            ctx.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                    new ServerData("Unified companion", address, ServerData.Type.OTHER), false, null));
            ctx.waitFor(mc -> ClientEra.screen(mc) instanceof DisconnectedScreen
                    || mc.player != null && mc.level != null && ClientEra.screen(mc) == null, 20 * 120);
            if (ctx.computeOnClient(mc -> mc.player == null)) {
                throw new AssertionError("the server refused the connection on visit " + visit + " (see its log)");
            }
            ctx.waitFor(mc -> CompanionClient.session().isPresent(), 20 * 15);
            boolean granted = ctx.computeOnClient(mc -> CompanionClient.session().orElseThrow()
                    .supports(Capabilities.TRIAL_SPAWNER_COOLDOWN));
            if (!granted) {
                throw new AssertionError("the default provider was not granted on visit " + visit);
            }
            LOGGER.info("[companiontcp] visit {}: negotiated", visit);
            ctx.waitTicks(20 * 8); // the server's side is read now
            ctx.takeScreenshot("companiontcp-" + visit);
            ctx.runOnClient(mc -> unified.test.era.TestEra.disconnect(mc, Component.literal("Unified: leaving")));
            ctx.waitFor(mc -> mc.level == null && mc.getConnection() == null, 20 * 30);
            if (ctx.computeOnClient(mc -> CompanionClient.session().isPresent())) {
                throw new AssertionError("the session outlived the connection");
            }
            ctx.setScreen(TitleScreen::new);
            ctx.waitForScreen(TitleScreen.class);
        }
    }
}
