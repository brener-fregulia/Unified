package unified.mlspike;

import java.nio.file.Path;

/**
 * The loader seam the shared code needs, prototype for MDA1 (multiloader-native-architecture.md §4).
 * Implemented once per loader; nothing here may reference client-only classes.
 */
public interface SpikePlatform {
    /** "fabric" or "neoforge". */
    String loaderName();

    /** The loader's configuration directory (Fabric: FabricLoader#getConfigDir, NeoForge: FMLPaths.CONFIGDIR). */
    Path configDir();

    /** The game directory, where the spike writes its report. */
    Path gameDir();

    boolean isModLoaded(String modId);
}
