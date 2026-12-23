package net.fabricmc.loader.api;

import java.nio.file.Path;
import java.util.Optional;
import net.fabricmc.loader.api.metadata.ModMetadata;

/** Facade; see {@link FabricLoader}. */
public interface ModContainer {
    ModMetadata getMetadata();

    Optional<Path> findPath(String file);

    record Loaded(String id) implements ModContainer {
        @Override
        public ModMetadata getMetadata() {
            return () -> id;
        }

        @Override
        public Optional<Path> findPath(String file) {
            return Optional.empty();
        }
    }
}
