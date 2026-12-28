package unified.server.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The helper's assertions with a plain message, which 1.21.10's helper does not take. */
final class Checks {
    private Checks() {
    }

    static void assertTrue(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, Component.literal(message));
    }

    static void assertFalse(GameTestHelper helper, boolean condition, String message) {
        helper.assertFalse(condition, Component.literal(message));
    }

    static <N> void assertValueEqual(GameTestHelper helper, N expected, N actual, String message) {
        helper.assertValueEqual(expected, actual, Component.literal(message));
    }

    static <T extends BlockEntity> T blockEntity(GameTestHelper helper, BlockPos at, Class<T> type) {
        return helper.getBlockEntity(at, type);
    }
}
