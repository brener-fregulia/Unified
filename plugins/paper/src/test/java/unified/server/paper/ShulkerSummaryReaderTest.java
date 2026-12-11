package unified.server.paper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

/** SC8 on Paper: the conservative access rules and the loot-table guard, against fake Bukkit objects. */
class ShulkerSummaryReaderTest {
    private final Fakes fakes = new Fakes();
    private boolean locked;
    private boolean loot;
    private boolean insideBorder = true;
    private boolean op;
    private int radius = 16;
    private int x = 100, z = 100;
    private World main;
    private World world;

    private Block block() {
        Map<String, Function<Object[], Object>> border = Map.of("isInside", a -> insideBorder);
        Map<String, Function<Object[], Object>> w = new HashMap<>();
        w.put("getWorldBorder", a -> fakes.of(WorldBorder.class, border));
        w.put("getSpawnLocation", a -> new Location(null, 0, 64, 0));
        main = fakes.of(World.class, w);
        if (world == null) {
            world = main;
        }
        Map<String, Function<Object[], Object>> box = new HashMap<>();
        box.put("isLocked", a -> locked);
        box.put("hasLootTable", a -> loot);
        Map<String, Function<Object[], Object>> b = new HashMap<>();
        b.put("getState", a -> fakes.of(ShulkerBox.class, box));
        b.put("getWorld", a -> world == null ? main : world);
        b.put("getLocation", a -> new Location(null, x, 64, z));
        b.put("getX", a -> x);
        b.put("getZ", a -> z);
        return fakes.of(Block.class, b);
    }

    private Player player() {
        Map<String, Function<Object[], Object>> s = new HashMap<>();
        s.put("getSpawnRadius", a -> radius);
        s.put("getWorlds", a -> List.of(main));
        Server server = fakes.of(Server.class, s);
        return fakes.of(Player.class, Map.of("getServer", a -> server, "isOp", a -> op));
    }

    @Test
    void anUnlockedBoxInsideTheBorderAndAwayFromSpawnMayBeViewed() {
        Block block = block();
        assertTrue(ShulkerSummaryReader.mayView(player(), block));
    }

    @Test
    void aLockedBoxIsWithheldWhateverThePlayerHolds() {
        locked = true;
        Block block = block();
        assertFalse(ShulkerSummaryReader.mayView(player(), block));
    }

    @Test
    void outsideTheWorldBorderIsWithheld() {
        insideBorder = false;
        Block block = block();
        assertFalse(ShulkerSummaryReader.mayView(player(), block));
    }

    @Test
    void spawnProtectionWithholdsForNonOperatorsInTheMainWorldOnly() {
        x = 10;
        z = -16;
        Block block = block();
        Player player = player();
        assertTrue(ShulkerSummaryReader.underSpawnProtection(player, block));
        assertFalse(ShulkerSummaryReader.mayView(player, block));
        op = true;
        assertFalse(ShulkerSummaryReader.underSpawnProtection(player, block));
        op = false;
        radius = 0;
        assertFalse(ShulkerSummaryReader.underSpawnProtection(player, block));
        radius = 16;
        z = -17;
        assertFalse(ShulkerSummaryReader.underSpawnProtection(player, block));
    }

    @Test
    void aPendingLootTableIsNeverReadOrGenerated() {
        loot = true;
        assertNull(ShulkerSummaryReader.read(block()));
        assertFalse(fakes.calls.stream().anyMatch(n -> n.startsWith("set") || n.equals("update")
                || n.equals("getInventory") || n.equals("getSnapshotInventory")), "untouched: " + fakes.calls);
    }
}
