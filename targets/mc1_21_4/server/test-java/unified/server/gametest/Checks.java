package unified.server.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The helper's assertions; 1.21.4's take a plain message. */
final class Checks {
    private Checks() {
    }

    static void assertTrue(GameTestHelper helper, boolean condition, String message) {
        helper.assertTrue(condition, message);
    }

    static void assertFalse(GameTestHelper helper, boolean condition, String message) {
        helper.assertFalse(condition, message);
    }

    static <N> void assertValueEqual(GameTestHelper helper, N expected, N actual, String message) {
        helper.assertValueEqual(actual, expected, message);
    }

    static <T extends BlockEntity> T blockEntity(GameTestHelper helper, BlockPos at, Class<T> type) {
        return type.cast(helper.getBlockEntity(at));
    }
}
