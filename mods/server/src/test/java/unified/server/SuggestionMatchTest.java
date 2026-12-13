package unified.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** MV2.2: {@code /unified} completion keeps vanilla's matching rule on every Minecraft version. */
class SuggestionMatchTest {
    @Test
    void matchesAtTheStartOrAfterASeparator() {
        assertTrue(FabricAdminCommand.matches("", "trial_spawner.cooldown"));
        assertTrue(FabricAdminCommand.matches("tri", "trial_spawner.cooldown"));
        assertTrue(FabricAdminCommand.matches("spa", "trial_spawner.cooldown"));
        assertTrue(FabricAdminCommand.matches("cool", "trial_spawner.cooldown"));
        assertTrue(FabricAdminCommand.matches("b", "a/b"));
        assertFalse(FabricAdminCommand.matches("rial", "trial_spawner.cooldown"));
        assertFalse(FabricAdminCommand.matches("x", "trial_spawner.cooldown"));
    }
}
