package unified.server.runtimetest;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import net.fabricmc.loader.api.FabricLoader;

/**
 * AT3: records the SHA-256 of every input artifact a network acceptance case runs (production JARs, pinned server
 * builds, fixture plugins) in {@code production-jars.txt} beside the verdict; the runner copies it into the evidence.
 */
final class AcceptanceInputs {
    private AcceptanceInputs() {
    }

    static boolean acceptance() {
        return System.getProperty("unified.acceptance.case") != null;
    }

    /** The Fabric mods added from production JARs; checks that each Unified mod loaded from exactly that archive. */
    static void recordFabricMods() {
        String added = System.getProperty("fabric.addMods", "");
        for (String path : added.split(File.pathSeparator)) {
            if (!path.isBlank()) {
                record("fabric-mod", Path.of(path));
            }
        }
        for (String id : new String[] {"unified_client", "unified_server"}) {
            FabricLoader.getInstance().getModContainer(id).ifPresent(mod -> {
                var origin = mod.getOrigin().getPaths();
                ServerRuntimeGameTest.check(origin.size() == 1 && added.contains(origin.getFirst().toString()),
                        id + " loaded from its production archive, was " + origin);
            });
        }
    }

    static void record(String role, Path file) {
        if (!acceptance()) {
            return;
        }
        Path evidence = Path.of(System.getenv("UNIFIED_ACCEPTANCE_PROFILE")).resolve("production-jars.txt");
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
            Files.writeString(evidence, HexFormat.of().formatHex(digest) + "  " + role + "  " + file.getFileName()
                    + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        } catch (NoSuchAlgorithmException error) {
            throw new AssertionError(error);
        }
    }
}
