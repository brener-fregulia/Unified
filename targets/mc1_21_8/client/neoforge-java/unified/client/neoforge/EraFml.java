package unified.client.neoforge;

import java.nio.file.Files;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforgespi.locating.IModFile;

/** The calls to NeoForge's mod loader whose shape differs between releases (1.21.8). */
final class EraFml {
    private EraFml() {
    }

    static boolean production() {
        return FMLLoader.isProduction();
    }

    static boolean contains(IModFile file, String path) {
        return Files.exists(file.findResource(path.split("/")));
    }
}
