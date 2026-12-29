package net.fabricmc.loader.api.metadata;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import unified.client.LoaderHooks;

/** Facade; see {@link net.fabricmc.loader.api.FabricLoader}. */
public interface ModMetadata {
    String getId();

    default String getName() {
        return LoaderHooks.get().modName(getId()).orElse(getId());
    }

    default Version getVersion() {
        return () -> FabricLoader.getInstance().version(getId());
    }
}
