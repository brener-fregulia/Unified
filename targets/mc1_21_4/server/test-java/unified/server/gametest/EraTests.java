package unified.server.gametest;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.level.block.Rotation;
import unified.server.common.CompanionHost;

/** 1.21.4: game tests are functions in a list of the game, not registry entries. The same tests on every loader. */
final class EraTests {
    private static final List<Class<?>> TESTS = List.of(CompanionServerGameTest.class, CompanionSecurityGameTest.class,
            CompanionAdminGameTest.class, AdminProtocolGameTest.class, ShulkerSummaryGameTest.class,
            CompanionLiveConfigGameTest.class, EntityOwnerGameTest.class, BlockProgressGameTest.class,
            EntityTimersGameTest.class);

    private EraTests() {
    }

    static void register() {
        String empty = EraTests.class.getResource("/data/fabric-gametest-api-v1/gametest/structure/empty.snbt") != null
                ? "fabric-gametest-api-v1:empty" : "unified_server_gametest:empty";
        for (Class<?> type : TESTS) {
            for (Method method : type.getMethods()) {
                GameTest test = method.getAnnotation(GameTest.class);
                if (test != null) {
                    GameTestRegistry.getAllTestFunctions().add(new TestFunction("defaultBatch",
                            (type.getSimpleName() + "." + method.getName()).toLowerCase(Locale.ROOT), empty,
                            Rotation.NONE, test.maxTicks(), 0L, true, run(method)));
                }
            }
        }
    }

    private static Consumer<GameTestHelper> run(Method method) {
        return helper -> {
            try {
                method.invoke(method.getDeclaringClass().getConstructor().newInstance(), helper);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException failure) {
                    throw failure;
                }
                throw new IllegalStateException(e.getCause());
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        };
    }
}
