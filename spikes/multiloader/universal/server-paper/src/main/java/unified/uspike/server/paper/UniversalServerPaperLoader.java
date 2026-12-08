package unified.uspike.server.paper;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.JarLibrary;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.jar.JarFile;

/**
 * Paper does not read nested JARs: extract the one shared library (the same META-INF/jars entry Fabric and NeoForge
 * read) into the plugin's data directory and add it to this plugin's class path.
 */
public final class UniversalServerPaperLoader implements PluginLoader {
    @Override
    public void classloader(PluginClasspathBuilder builder) {
        Path source = builder.getContext().getPluginSource();
        Path dir = builder.getContext().getDataDirectory().resolve("libraries");
        try (JarFile jar = new JarFile(source.toFile())) {
            var entry = jar.stream().filter(e -> e.getName().startsWith("META-INF/jars/") && e.getName().endsWith(".jar"))
                    .findFirst().orElseThrow(() -> new IllegalStateException("no nested shared library in " + source));
            Files.createDirectories(dir);
            Path target = dir.resolve(entry.getName().substring("META-INF/jars/".length()));
            try (InputStream in = jar.getInputStream(entry)) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            builder.addLibrary(new JarLibrary(target));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
