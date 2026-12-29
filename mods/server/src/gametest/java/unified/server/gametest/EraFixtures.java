package unified.server.gametest;

import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import unified.server.common.Players;

/** What the fixtures of these tests ask of Minecraft in a form that differs between releases (version adapter). */
final class EraFixtures {
    /** The saved data of a container that opens only with a diamond in the hand. */
    static final String DIAMOND_LOCK = "{lock:{items:\"minecraft:diamond\"}}";

    private EraFixtures() {
    }

    static void owner(TamableAnimal animal, UUID owner) {
        animal.setOwnerReference(EntityReference.of(owner));
    }

    static boolean locked(ShulkerBoxBlockEntity box) {
        return box.isLocked();
    }

    /** A player the server knows by name without asking anyone. */
    static void remember(MinecraftServer server, UUID id, String name) {
        Players.remember(server, id, name);
    }

    /** The packets waiting for the server's thread; 1.21.9's game-test server, unlike a real one, never handles them. */
    static void drain(MinecraftServer server) {
        server.packetProcessor().processQueuedPackets();
    }
}
