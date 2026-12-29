package net.fabricmc.loader.api;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

/** What the shared scenarios ask Fabric Loader, answered by NeoForge. Test only. */
public interface FabricLoader {
    static FabricLoader getInstance() {
        return NeoForge.INSTANCE;
    }

    Path getGameDir();

    Path getConfigDir();

    boolean isModLoaded(String id);

    /** Not Fabric's: what {@code ModMetadata.getVersion} answers here. */
    String version(String id);

    String[] getLaunchArguments(boolean sanitize);

    Optional<ModContainer> getModContainer(String id);

    <T> List<EntrypointContainer<T>> getEntrypointContainers(String key, Class<T> type);

    final class NeoForge implements FabricLoader {
        private static final NeoForge INSTANCE = new NeoForge();

        @Override
        public Path getGameDir() {
            return FMLPaths.GAMEDIR.get();
        }

        @Override
        public Path getConfigDir() {
            return FMLPaths.CONFIGDIR.get();
        }

        @Override
        public String version(String id) {
            return ModList.get().getModContainerById(id).map(mod -> mod.getModInfo().getVersion().toString()).orElse("unknown");
        }

        @Override
        public boolean isModLoaded(String id) {
            return ModList.get().isLoaded(id);
        }

        /** The game's program arguments as the JVM started with them (since Fabric's 26.4 game tests). */
        @Override
        public String[] getLaunchArguments(boolean sanitize) {
            return ProcessHandle.current().info().arguments().orElse(new String[0]);
        }

        @Override
        public Optional<ModContainer> getModContainer(String id) {
            return isModLoaded(id) ? Optional.of(new ModContainer.Loaded(id)) : Optional.empty();
        }

        /** The one scenario entry point of this run. */
        @Override
        public <T> List<EntrypointContainer<T>> getEntrypointContainers(String key, Class<T> type) {
            String entry = System.getProperty("unified.test.entry");
            if (!key.equals("fabric-client-gametest") || entry == null) {
                return List.of();
            }
            try {
                T test = type.cast(Class.forName(entry).getConstructor().newInstance());
                return List.of(new EntrypointContainer.One<>(test, new ModContainer.Loaded("unified_neoforge_gametest")));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
