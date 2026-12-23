package unified.test.acceptance;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

/** Test-only bridge to the existing Fabric client GameTest entry points. */
public final class AcceptanceEvidence {
    private AcceptanceEvidence() {}

    /**
     * The context for a scenario's own use: work handed to the client while already on the client thread runs at once, as
     * Fabric API does since 26.3. Before that a condition of {@code waitFor} could not call a helper that uses the client.
     */
    public static ClientGameTestContext nested(ClientGameTestContext context) {
        return (ClientGameTestContext) java.lang.reflect.Proxy.newProxyInstance(
                AcceptanceEvidence.class.getClassLoader(), new Class<?>[] {ClientGameTestContext.class},
                (proxy, method, args) -> {
                    boolean run = method.getName().equals("runOnClient");
                    if ((run || method.getName().equals("computeOnClient")) && Thread.currentThread().getName().equals("Render thread")) {
                        return onClient(run, args[0]);
                    }
                    try {
                        return method.invoke(context, args);
                    } catch (java.lang.reflect.InvocationTargetException failure) {
                        throw failure.getCause();
                    }
                });
    }

    @SuppressWarnings("unchecked")
    private static Object onClient(boolean run, Object work) throws Throwable {
        Minecraft mc = Minecraft.getInstance();
        if (run) {
            ((org.apache.commons.lang3.function.FailableConsumer<Minecraft, Throwable>) work).accept(mc);
            return null;
        }
        return ((org.apache.commons.lang3.function.FailableFunction<Minecraft, Object, Throwable>) work).apply(mc);
    }

    public static void run(ClientGameTestContext context, Runnable scenario) {
        String id = System.getProperty("unified.acceptance.case");
        if (id == null) {
            scenario.run();
            return;
        }
        try {
            context.waitForScreen(TitleScreen.class);
            if (id.equals("AT1-FAILURE")) {
                throw new AssertionError("AT1 controlled assertion");
            }
            String target = System.getenv("UNIFIED_ACCEPTANCE_MC");
            if (target != null && !target.equals("26.3")) {
                verifyClientArchive(target);
            }
            scenario.run();
            context.takeScreenshot("acceptance-complete");
            signal(id, "PASS");
        } catch (RuntimeException | AssertionError failure) {
            try {
                context.takeScreenshot("acceptance-failure");
            } catch (RuntimeException | AssertionError evidenceFailure) {
                failure.addSuppressed(evidenceFailure);
            }
            signal(id, failure instanceof Blocked ? "BLOCKED " + failure.getMessage() : "FAIL");
            throw failure;
        }
    }

    private static void verifyClientArchive(String target) {
        var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
        if (loader.getModContainer("unified_client").isEmpty()) {
            // MV2.2: a vanilla-client case carries no Unified mod; only the Minecraft version is checked.
            if (!loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion()
                    .getFriendlyString().equals(target)) {
                throw new AssertionError("Expected Minecraft " + target);
            }
            return;
        }
        var paths = loader.getModContainer("unified_client").orElseThrow().getOrigin().getPaths();
        if (paths.size() != 1 || !Files.isRegularFile(paths.getFirst())
                || !loader.getModContainer("minecraft").orElseThrow().getMetadata().getVersion()
                        .getFriendlyString().equals(target)) {
            throw new AssertionError("Expected packaged " + target + " client, got " + paths);
        }
        Path jar = paths.getFirst();
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar));
            Files.writeString(Path.of(System.getenv("UNIFIED_ACCEPTANCE_PROFILE"), "production-jar.txt"),
                    java.util.HexFormat.of().formatHex(digest) + "  " + jar.getFileName() + "\n");
        } catch (IOException | java.security.NoSuchAlgorithmException failure) {
            throw new AssertionError(failure);
        }
    }

    public static void blocked(String detail) {
        throw new Blocked(detail);
    }

    private static final class Blocked extends RuntimeException {
        Blocked(String detail) {
            super(detail);
        }
    }

    private static void signal(String id, String status) {
        Path verdict = Path.of(System.getenv("UNIFIED_ACCEPTANCE_PROFILE")).resolve("verdict.txt");
        try {
            Files.writeString(verdict, id + " " + status + "\n", StandardOpenOption.CREATE_NEW);
        } catch (IOException error) {
            throw new UncheckedIOException("could not record acceptance verdict", error);
        }
    }
}
