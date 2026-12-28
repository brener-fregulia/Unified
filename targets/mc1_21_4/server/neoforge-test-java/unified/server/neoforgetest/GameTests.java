package unified.server.neoforgetest;

import net.neoforged.fml.common.Mod;
import unified.server.gametest.CommandTree;

/** Runs the server game tests of Unified Server Fabric on NeoForge's game-test server: the same classes. */
@Mod("unified_server_gametest")
public final class GameTests {
    public GameTests() {
        new CommandTree().onInitialize(); // registers the tests as well
    }
}
