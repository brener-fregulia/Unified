package unified.test.acceptance;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screens.TitleScreen;

/** Test-only bridge to the existing Fabric client GameTest entry points. */
public final class AcceptanceEvidence {
    private AcceptanceEvidence() {}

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
