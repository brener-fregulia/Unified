package net.fabricmc.loader.api.entrypoint;

import net.fabricmc.loader.api.ModContainer;

/** Facade; see {@link net.fabricmc.loader.api.FabricLoader}. */
public interface EntrypointContainer<T> {
    T getEntrypoint();

    ModContainer getProvider();

    default String getDefinition() {
        return getEntrypoint().getClass().getName();
    }

    record One<T>(T getEntrypoint, ModContainer getProvider) implements EntrypointContainer<T> {
    }
}
