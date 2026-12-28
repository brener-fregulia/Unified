package unified.server.forgetest;

import java.lang.reflect.Method;
import java.util.Map;
import net.minecraftforge.fml.common.Mod;
import unified.server.gametest.CommandTree;

/** Runs the server game tests of Unified Server Fabric on Forge's game-test server: the same compiled classes. */
@Mod(GameTests.MOD_ID)
public final class GameTests {
    static final String MOD_ID = "unified_server_gametest";

    public GameTests() {
        new CommandTree().onInitialize(); // registers the tests as well
    }

    /** Nothing for {@link GameTestData} to write: 1.21.4 has no game-test data. */
    static Map<String, Method> tests() {
        return Map.of();
    }
}
