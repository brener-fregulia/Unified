package unified.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** MV2.2: {@code /unified} completion keeps vanilla's matching rule on every Minecraft version. */
class SuggestionMatchTest {
    @Test
    void matchesAtTheStartOrAfterASeparator() {
        assertTrue(unified.server.common.AdminCommands.matches("", "trial_spawner.cooldown"));
        assertTrue(unified.server.common.AdminCommands.matches("tri", "trial_spawner.cooldown"));
        assertTrue(unified.server.common.AdminCommands.matches("spa", "trial_spawner.cooldown"));
        assertTrue(unified.server.common.AdminCommands.matches("cool", "trial_spawner.cooldown"));
        assertTrue(unified.server.common.AdminCommands.matches("b", "a/b"));
        assertFalse(unified.server.common.AdminCommands.matches("rial", "trial_spawner.cooldown"));
        assertFalse(unified.server.common.AdminCommands.matches("x", "trial_spawner.cooldown"));
    }
}
