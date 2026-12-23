package unified.client;

import java.nio.file.Path;
import unified.release.Platform;

/**
 * What the loader-independent client needs from the loader adapter (Fabric today; NeoForge's interim adapter runs
 * Settings only). One implementation per adapter, constructed by the adapter and passed to
 * {@link ClientBootstrap#start}; nothing is looked up by name.
 */
public interface ClientPlatform {
    /** The loader's configuration directory; every component keeps its existing file under it. */
    Path configDir();

    /** Whether another mod with this id is installed; for compatibility (conflict) detection. */
    boolean isModLoaded(String modId);

    /** Whether the game runs from a development environment (never true for a player install). */
    boolean isDevelopmentEnvironment();

    /** The loader this build is for, as release manifests name it (UPD2). */
    Platform releasePlatform();

    /** Unified Client's own version, as its loader descriptor states it. */
    String clientVersion();

    /** The running Minecraft release, e.g. {@code 26.4.1}. */
    String minecraftVersion();

    /**
     * Wires the Settings entry points to the loader: the key mapping (default U), the Options-screen button and the
     * title-screen key. Called once by the bootstrap, before any component starts.
     */
    void registerSettingsEntry();
}
