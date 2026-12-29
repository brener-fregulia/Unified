package net.fabricmc.loader.api;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.minecraftforge.fml.loading.FMLPaths;
import unified.settings.forgetest.TestMods;

/** What the shared scenarios ask Fabric Loader, answered by Forge. Test only. */
public interface FabricLoader {
    static FabricLoader getInstance() {
        return Forge.INSTANCE;
    }

    Path getGameDir();

    Path getConfigDir();

    boolean isModLoaded(String id);

    /** Not Fabric's: what {@code ModMetadata.getVersion} answers here. */
    String version(String id);

    String[] getLaunchArguments(boolean sanitize);

    Optional<ModContainer> getModContainer(String id);

    <T> List<EntrypointContainer<T>> getEntrypointContainers(String key, Class<T> type);

    final class Forge implements FabricLoader {
        private static final Forge INSTANCE = new Forge();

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
            return "unknown"; // no Forge scenario depends on another mod's version
        }

        @Override
        public boolean isModLoaded(String id) {
            return TestMods.isLoaded(id);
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
            // The module recorded the default options before Forge added the mods' keys: record them again.
            net.fabricmc.fabric.impl.client.gametest.context.ClientGameTestContextImpl.initGameOptions(
                    net.minecraft.client.Minecraft.getInstance().options);
            try {
                T test = type.cast(Class.forName(entry).getConstructor().newInstance());
                return List.of(new EntrypointContainer.One<>(test, new ModContainer.Loaded("unified_forge_gametest")));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
