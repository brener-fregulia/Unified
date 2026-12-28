package unified.server.forgetest;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.RegisterEvent;
import unified.server.gametest.AdminProtocolGameTest;
import unified.server.gametest.BlockProgressGameTest;
import unified.server.gametest.CommandTree;
import unified.server.gametest.CompanionAdminGameTest;
import unified.server.gametest.CompanionLiveConfigGameTest;
import unified.server.gametest.CompanionSecurityGameTest;
import unified.server.gametest.CompanionServerGameTest;
import unified.server.gametest.EntityOwnerGameTest;
import unified.server.gametest.EntityTimersGameTest;
import unified.server.gametest.ShulkerSummaryGameTest;

/**
 * Runs the server game tests of Unified Server Fabric on Forge's game-test server: the same compiled classes. Forge
 * takes the functions through its registry event and the tests themselves as data ({@link GameTestData}).
 */
@Mod(GameTests.MOD_ID)
public final class GameTests {
    static final String MOD_ID = "unified_server_gametest";
    private static final List<Class<?>> TESTS = List.of(CompanionServerGameTest.class, CompanionSecurityGameTest.class,
            CompanionAdminGameTest.class, AdminProtocolGameTest.class, ShulkerSummaryGameTest.class,
            CompanionLiveConfigGameTest.class, EntityOwnerGameTest.class, BlockProgressGameTest.class,
            EntityTimersGameTest.class);

    public GameTests(FMLJavaModLoadingContext context) {
        new CommandTree().onInitialize();
        context.getModEventBus().addListener((RegisterEvent event) -> {
            if (event.getRegistryKey().equals(Registries.TEST_FUNCTION)) {
                tests().forEach((name, method) -> event.register(Registries.TEST_FUNCTION,
                        ResourceLocation.fromNamespaceAndPath(MOD_ID, name), () -> run(method)));
            }
        });
    }

    /** Every test method by its name in the registry. */
    static Map<String, Method> tests() {
        Map<String, Method> tests = new TreeMap<>();
        for (Class<?> type : TESTS) {
            for (Method method : type.getMethods()) {
                if (method.isAnnotationPresent(GameTest.class)) {
                    tests.put((type.getSimpleName() + "_" + method.getName()).toLowerCase(Locale.ROOT), method);
                }
            }
        }
        return tests;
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
