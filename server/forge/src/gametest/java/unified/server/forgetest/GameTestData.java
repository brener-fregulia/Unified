package unified.server.forgetest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.gametest.v1.GameTest;

/** Build step (gameTestData): writes the test_instance file of every server game test into the folder it is given. */
public final class GameTestData {
    private GameTestData() {
    }

    public static void main(String[] args) throws IOException {
        Path dir = Files.createDirectories(Path.of(args[0], "data", GameTests.MOD_ID, "test_instance"));
        for (var test : GameTests.tests().entrySet()) {
            Files.writeString(dir.resolve(test.getKey() + ".json"), """
                    {
                      "type": "minecraft:function",
                      "function": "%1$s:%2$s",
                      "environment": "minecraft:default",
                      "structure": "%1$s:empty",
                      "max_ticks": %3$d,
                      "required": true
                    }
                    """.formatted(GameTests.MOD_ID, test.getKey(), test.getValue().getAnnotation(GameTest.class).maxTicks()));
        }
    }
}
