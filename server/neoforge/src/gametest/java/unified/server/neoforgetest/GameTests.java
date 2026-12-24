package unified.server.neoforgetest;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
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

/** Runs the server game tests of Unified Server Fabric on NeoForge's game-test server: the same classes. */
@Mod(GameTests.MOD_ID)
public final class GameTests {
    static final String MOD_ID = "unified_server_gametest";
    private static final List<Class<?>> TESTS = List.of(CompanionServerGameTest.class, CompanionSecurityGameTest.class,
            CompanionAdminGameTest.class, AdminProtocolGameTest.class, ShulkerSummaryGameTest.class,
            CompanionLiveConfigGameTest.class, EntityOwnerGameTest.class, BlockProgressGameTest.class,
            EntityTimersGameTest.class);

    private final Map<Identifier, Method> tests = new TreeMap<>();

    public GameTests(IEventBus modBus) {
        for (Class<?> type : TESTS) {
            for (Method method : type.getMethods()) {
                if (method.isAnnotationPresent(GameTest.class)) {
                    tests.put(Identifier.fromNamespaceAndPath(MOD_ID, (type.getSimpleName() + "_" + method.getName())
                            .toLowerCase(Locale.ROOT)), method);
                }
            }
        }
        new CommandTree().onInitialize();
        modBus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION, registry ->
                tests.forEach((id, method) -> registry.register(id, run(method)))));
        modBus.addListener((RegisterGameTestsEvent event) -> {
            var environment = event.registerEnvironment(Identifier.fromNamespaceAndPath(MOD_ID, "default"));
            tests.forEach((id, method) -> event.registerTest(id, new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, id), new TestData<>(environment,
                            Identifier.fromNamespaceAndPath(MOD_ID, "empty"),
                            method.getAnnotation(GameTest.class).maxTicks(), 0, true))));
        });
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
