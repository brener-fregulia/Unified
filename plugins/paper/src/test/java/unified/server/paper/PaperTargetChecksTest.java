package unified.server.paper;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.ServerTickManager;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TrialSpawner;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import unified.protocol.NamespacedId;
import unified.protocol.Target;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.Extracted;

/** Paper's steps 4–9 against fake Bukkit objects: dimension identity, no chunk loading, block type, permission, data. */
class PaperTargetChecksTest {
    private static final NamespacedId OVERWORLD = NamespacedId.parse("minecraft:overworld");
    private static final Target.Block SPAWNER = new Target.Block(10, 64, -20,
            NamespacedId.parse("minecraft:trial_spawner"));

    private final Fakes fakes = new Fakes();
    private boolean chunkLoaded = true;
    private Material type = Material.TRIAL_SPAWNER;
    private org.bukkit.block.data.type.TrialSpawner.State state = org.bukkit.block.data.type.TrialSpawner.State.COOLDOWN;
    private boolean frozen;
    private boolean stepping;

    private Block block(World[] world) {
        Map<String, Function<Object[], Object>> data = Map.of("getTrialSpawnerState", a -> state);
        Map<String, Function<Object[], Object>> spawnerState = Map.of("getCooldownEnd", a -> 1_600L);
        Map<String, Function<Object[], Object>> answers = new HashMap<>();
        answers.put("getType", a -> type);
        answers.put("getBlockData", a -> fakes.of(org.bukkit.block.data.type.TrialSpawner.class, data));
        answers.put("getState", a -> fakes.of(TrialSpawner.class, spawnerState));
        answers.put("getWorld", a -> world[0]);
        return fakes.of(Block.class, answers);
    }

    private PaperTargetChecks checks(CompanionConfig config) {
        World[] world = new World[1];
        Block block = block(world);
        Map<String, Function<Object[], Object>> w = new HashMap<>();
        w.put("getKey", a -> NamespacedKey.minecraft("overworld"));
        w.put("getMinHeight", a -> -64);
        w.put("getMaxHeight", a -> 320);
        w.put("isChunkLoaded", a -> chunkLoaded);
        w.put("getBlockAt", a -> block);
        w.put("getGameTime", a -> 1_000L);
        world[0] = fakes.of(World.class, w);
        org.bukkit.Server server = fakes.of(org.bukkit.Server.class, Map.of("getServerTickManager", a -> ticks()));
        Player player = fakes.of(Player.class, Map.of("getWorld", a -> world[0], "getServer", a -> server));
        return new PaperTargetChecks(player, config);
    }

    private ServerTickManager ticks() {
        return fakes.of(ServerTickManager.class, Map.of("isFrozen", a -> frozen, "isStepping", a -> stepping));
    }

    @Test
    void theDimensionIsTheWorldKey() {
        PaperTargetChecks c = checks(CompanionConfig.defaults());
        assertTrue(c.inPlayerDimension(OVERWORLD));
        assertFalse(c.inPlayerDimension(NamespacedId.parse("minecraft:the_nether")));
    }

    @Test
    void anUnloadedChunkIsNeverReadOrLoaded() {
        chunkLoaded = false;
        PaperTargetChecks c = checks(CompanionConfig.defaults());
        assertFalse(c.isLoaded(SPAWNER));
        assertFalse(fakes.calls.contains("getBlockAt"), "no block access");
        assertFalse(fakes.calls.contains("getChunkAt"), "no chunk access that could load it");
        assertFalse(fakes.calls.contains("loadChunk"));
    }

    @Test
    void positionsOutsideTheWorldAreRejectedBeforeAnyChunkLookup() {
        PaperTargetChecks c = checks(CompanionConfig.defaults());
        for (Target.Block b : new Target.Block[] {
                new Target.Block(0, -65, 0, SPAWNER.blockType()), new Target.Block(0, 320, 0, SPAWNER.blockType()),
                new Target.Block(30_000_000, 64, 0, SPAWNER.blockType()),
                new Target.Block(0, 64, -30_000_000, SPAWNER.blockType())}) {
            assertFalse(c.isLoaded(b), b.toString());
        }
        assertFalse(fakes.calls.contains("isChunkLoaded"));
    }

    @Test
    void onlyATrialSpawnerOfTheRequestedTypeMatches() {
        PaperTargetChecks c = checks(CompanionConfig.defaults());
        assertTrue(c.isLoaded(SPAWNER));
        assertTrue(c.typeMatches(SPAWNER, TrialSpawnerCooldown.GRANT));
        assertFalse(c.typeMatches(new Target.Block(10, 64, -20, NamespacedId.parse("minecraft:spawner")),
                TrialSpawnerCooldown.GRANT), "the client named another block");
        type = Material.SPAWNER;
        assertFalse(c.typeMatches(new Target.Block(10, 64, -20, NamespacedId.parse("minecraft:spawner")),
                TrialSpawnerCooldown.GRANT), "replaced by another block");
        assertFalse(c.typeMatches(new Target.Entity(1, new java.util.UUID(1, 2),
                NamespacedId.parse("minecraft:horse")), TrialSpawnerCooldown.GRANT));
    }

    @Test
    void theProviderSwitchIsThePermission() {
        assertTrue(checks(CompanionConfig.defaults()).permitted(TrialSpawnerCooldown.GRANT));
        assertFalse(checks(new CompanionConfig(true, false, false, 4, 8, 64, 500, false))
                .permitted(TrialSpawnerCooldown.GRANT));
    }

    @Test
    void withoutATimerInTheApiNothingIsAnswered() {
        org.junit.jupiter.api.Assumptions.assumeFalse(TrialSpawnerTimer.AVAILABLE);
        PaperTargetChecks c = checks(CompanionConfig.defaults());
        c.isLoaded(SPAWNER);
        assertNull(c.extract(SPAWNER, TrialSpawnerCooldown.GRANT, null), "no time is made up");
    }

    @Test
    void coolingDownReadsTheAuthoritativeEndAndNothingIsWritten() {
        org.junit.jupiter.api.Assumptions.assumeTrue(TrialSpawnerTimer.AVAILABLE);
        PaperTargetChecks c = checks(CompanionConfig.defaults());
        c.isLoaded(SPAWNER);
        Extracted e = TrialSpawnerReader.read(fakes.of(Block.class, Map.of()), ticks());
        assertNull(e, "not a trial spawner: no data");
        Extracted data = c.extract(SPAWNER, TrialSpawnerCooldown.GRANT, null);
        assertArrayEquals(TrialSpawnerReader.of(true, 1_000, 1_600, false).data(), data.data());
        assertFalse(fakes.calls.stream().anyMatch(n -> n.startsWith("set") || n.equals("update")),
                "read-only: " + fakes.calls);
    }

    @Test
    void otherStatesAreNotCoolingDownAndFrozenTimeStopsTheCountdown() {
        org.junit.jupiter.api.Assumptions.assumeTrue(TrialSpawnerTimer.AVAILABLE);
        Block[] holder = new Block[1];
        World[] world = new World[1];
        world[0] = fakes.of(World.class, Map.of("getGameTime", a -> 1_000L));
        holder[0] = block(world);
        state = org.bukkit.block.data.type.TrialSpawner.State.WAITING_FOR_PLAYERS;
        Extracted idle = TrialSpawnerReader.read(holder[0], ticks());
        assertEquals(TrialSpawnerReader.of(false, 0, 0, false).revision(), idle.revision());
        assertArrayEquals(TrialSpawnerReader.of(false, 0, 0, false).data(), idle.data());
        state = org.bukkit.block.data.type.TrialSpawner.State.COOLDOWN;
        frozen = true;
        assertTrue(TrialSpawnerCooldown.decode(TrialSpawnerReader.read(holder[0], ticks()).data()).snapshot()
                .frozen());
        stepping = true;
        assertFalse(TrialSpawnerCooldown.decode(TrialSpawnerReader.read(holder[0], ticks()).data()).snapshot()
                .frozen(), "stepping advances game time");
    }
}
