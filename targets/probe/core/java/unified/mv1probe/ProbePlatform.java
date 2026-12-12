package unified.mv1probe;

import java.nio.file.Path;

/** What the loader entry point tells the shared probe (MV1). Plain Java; one implementation per loader. */
public interface ProbePlatform {
    /** "fabric", "neoforge" or "forge". */
    String loader();

    /** The loader's own version string. */
    String loaderVersion();

    /** The running Minecraft release, as the loader reports it. */
    String minecraft();

    Path gameDir();

    Path configDir();
}
