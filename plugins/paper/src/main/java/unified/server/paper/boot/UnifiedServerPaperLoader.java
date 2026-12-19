package unified.server.paper.boot;

import io.papermc.paper.ServerBuildInfo;
import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.JarLibrary;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * R4-S1: the Paper loader of the universal Unified Server JAR ({@code loader:} in its {@code paper-plugin.yml}; the
 * separate Paper fallback JAR bundles the protocol unpacked and has no loader).
 *
 * <p>Runs before the plugin's classes are loaded. It refuses (fail closed) a Paper server whose Minecraft release
 * this artifact was not validated on ({@value #PLATFORMS}, key {@code paper.minecraft}), then puts the verified
 * cached copy of each Paper library ({@link NestedLibraries}) on this plugin's own isolated class path. The protocol
 * and (SA4) the Minecraft-based companion core are listed for Paper; the core holds the one Shulker Access engine that
 * the Paper adapter attaches on a qualified build, and nothing else of it is used on Paper. The Fabric adapter is never
 * added, and no Fabric, NeoForge or Mixin class is ever on this class path.
 *
 * <p>Any refusal throws, so Paper does not load the plugin and nothing was registered.
 */
public final class UnifiedServerPaperLoader implements PluginLoader {
    /** Validated platforms of this artifact, written at build time. */
    public static final String PLATFORMS = "META-INF/unified/server-platforms.properties";
    static final String PLATFORM = "paper";

    @Override
    public void classloader(PluginClasspathBuilder builder) {
        var context = builder.getContext();
        Path source = context.getPluginSource();
        String minecraft = ServerBuildInfo.buildInfo().minecraftVersionId();
        List<String> validated = validated(source);
        if (!validated.contains(minecraft)) {
            throw new IllegalStateException("Unified Server: this artifact is not validated on Paper " + minecraft
                    + " (validated: " + (validated.isEmpty() ? "none" : String.join(", ", validated))
                    + "); refusing to load");
        }
        try {
            for (NestedLibraries.Prepared prepared : NestedLibraries.prepare(source, context.getDataDirectory(),
                    PLATFORM, message -> context.getLogger().info("Unified Server: " + message))) {
                builder.addLibrary(new JarLibrary(prepared.path()));
            }
        } catch (NestedLibraries.LibraryException e) {
            throw new IllegalStateException("Unified Server: refusing to load, library integrity check failed: "
                    + e.getMessage(), e);
        }
    }

    static List<String> validated(Path source) {
        try (ZipFile zip = new ZipFile(source.toFile())) {
            ZipEntry entry = zip.getEntry(PLATFORMS);
            if (entry == null) {
                return List.of();
            }
            Properties properties = new Properties();
            try (InputStream in = zip.getInputStream(entry)) {
                properties.load(in);
            }
            return Arrays.stream(properties.getProperty("paper.minecraft", "").split(","))
                    .map(String::strip).filter(s -> !s.isEmpty()).toList();
        } catch (IOException e) {
            return List.of();
        }
    }
}
