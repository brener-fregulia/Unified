package unified.client.neoforge;

import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforgespi.locating.IModFile;

/** The calls to NeoForge's mod loader whose shape differs between releases. */
final class EraFml {
    private EraFml() {
    }

    static boolean production() {
        return FMLLoader.getCurrent().isProduction();
    }

    static boolean contains(IModFile file, String path) {
        return file.getContents().containsFile(path);
    }
}
