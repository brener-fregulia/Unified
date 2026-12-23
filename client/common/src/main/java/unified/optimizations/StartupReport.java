package unified.optimizations;

import java.nio.file.Path;

/** The one-line startup report, logged by {@link UnifiedOptimizationsClient}. */
public final class StartupReport {
    private StartupReport() {
    }

    /** The report when no optimization is active. */
    public static String message(Path gameConfigDirectory) {
        return message(gameConfigDirectory, 0);
    }

    public static String message(Path gameConfigDirectory, int optimizations) {
        String state = optimizations == 0 ? "no optimizations active" : optimizations + " optimizations active";
        return "Unified: Optimizations initialized (" + state + "). Configuration directory: "
                + OptimizationsPaths.configDirectory(gameConfigDirectory);
    }
}
