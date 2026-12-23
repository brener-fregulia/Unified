package unified.qol.dev;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.test.era.TestEra;

/**
 * Development-only: creates the disposable world of the client benchmark workload {@code world-v1}
 * (docs/benchmarks/methodology.md §4). Not a test of Unified; it only uses the game-test driver to create a world the
 * way a player would, because Quick Play cannot create one and a dedicated server would need the EULA.
 *
 * <p>Fixed seed, default world type, creative and flying (no fall or mob damage, no gravity between the workload's
 * teleports), peaceful, time and weather frozen at noon and clear, no mob spawning; every chunk
 * within {@link #RADIUS} chunks of the origin is generated to full status, so the measured scenes render existing
 * chunks only (the new-chunk phase goes far outside that square). The world is copied to
 * {@code <game dir>/unified-bench-fixture/world} with {@code fixture.properties} (seed, origin surface height); the
 * harness adds the workload's data pack and keeps the copy as the template every run starts from.
 */
final class BenchmarkFixtureGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified_dev");
    static final String SEED = "20261208";
    /** Camera path spans x -40..40 around the origin; render distance 12 plus a margin. */
    static final int RADIUS = 17;

    private final ClientGameTestContext ctx;

    BenchmarkFixtureGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        Path save;
        int surface;
        try (TestSingleplayerContext world = ctx.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(BenchmarkFixtureGameTest::settings)
                .create()) {
            save = world.getWorldSave().getSaveDirectory();
            world.getServer().runCommand("time set 6000");
            world.getServer().runCommand("weather clear");
            world.getServer().runCommand("difficulty peaceful");
            long t0 = System.nanoTime();
            surface = world.getServer().computeOnServer(server -> {
                ServerLevel level = server.overworld();
                for (int x = -RADIUS; x <= RADIUS; x++) {
                    for (int z = -RADIUS; z <= RADIUS; z++) {
                        level.getChunk(x, z); // full status, generated now and saved with the world
                    }
                }
                return level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            });
            LOGGER.info("[benchfixture] {} chunks generated in {} ms; origin surface y={}",
                    (2 * RADIUS + 1) * (2 * RADIUS + 1), (System.nanoTime() - t0) / 1_000_000, surface);
            world.getServer().runCommand("tp @a 0.5 " + (surface + 20) + " 0.5 -45 25");
            world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().forEach(player -> {
                player.getAbilities().flying = true; // saved with the player; creative keeps it
                player.onUpdateAbilities();
            }));
            TestEra.waitForChunks(world);
        } // closing saves every chunk and returns to the title screen
        Path out = FabricLoader.getInstance().getGameDir().resolve("unified-bench-fixture");
        try {
            deleteTree(out);
            copyTree(save, out.resolve("world"));
            Files.writeString(out.resolve("fixture.properties"), "seed=" + SEED + "\nradius_chunks=" + RADIUS
                    + "\norigin_surface_y=" + surface
                    + "\ngame_mode=creative\nflying=true\ndifficulty=peaceful\nminecraft=" + net.minecraft.SharedConstants.getCurrentVersion()
                    .name() + "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        LOGGER.info("[benchfixture] world copied to {}", out);
    }

    private static void settings(WorldCreationUiState state) {
        state.setName("unified-bench-world-v1");
        state.setSeed(SEED);
        state.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
        state.setAllowCommands(true);
        state.getGameRules().set(GameRules.ADVANCE_TIME, false, null);
        state.getGameRules().set(GameRules.ADVANCE_WEATHER, false, null);
        state.getGameRules().set(GameRules.SPAWN_MOBS, false, null);
    }

    private static void copyTree(Path from, Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                if (p.getFileName().toString().equals("session.lock")) {
                    continue;
                }
                Path target = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) files.sorted(java.util.Comparator.reverseOrder())::iterator) {
                Files.delete(p);
            }
        }
    }
}
