package unified.uspike.client;

import java.nio.file.Path;

/** The loader seam of the universal client spike; one implementation per adapter, chosen by the loader's own entry. */
public interface ClientPlatform {
    /** "fabric" or "neoforge". */
    String loaderName();

    Path configDir();

    Path gameDir();

    boolean isModLoaded(String modId);

    /** The Mixin configuration only this loader declares (besides the shared one). */
    String platformMixinConfig();

    void onClientTick(Runnable action);

    void onClientStopping(Runnable action);
}
