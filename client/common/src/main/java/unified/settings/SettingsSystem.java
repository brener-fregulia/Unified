package unified.settings;

import java.nio.file.Path;
import java.util.Objects;

/**
 * The Settings system's one piece of loader state: the configuration directory, set once by the client bootstrap
 * ({@code unified.client.ClientBootstrap}) before any component starts. Settings keeps its file at
 * {@code <configDir>/unified_settings/config.json}, the path it has always used.
 *
 * <p>Replaces the reflective {@code SettingsPlatform} lookup of the separately installed library (R1): with one client
 * mod, the bootstrap constructs the platform and hands the directory over, so no class is found by name.
 */
public final class SettingsSystem {
    private static volatile Path configDir;

    private SettingsSystem() {
    }

    /** Sets the loader's configuration directory; a second call with another directory is a programming error. */
    public static synchronized void install(Path directory) {
        Objects.requireNonNull(directory, "directory");
        if (configDir != null && !configDir.equals(directory)) {
            throw new IllegalStateException("Unified Settings is already installed for " + configDir);
        }
        configDir = directory;
    }

    /** The loader's configuration directory. */
    public static Path configDir() {
        Path directory = configDir;
        if (directory == null) {
            throw new IllegalStateException("Unified Settings is not initialized");
        }
        return directory;
    }
}
