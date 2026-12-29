package unified.server.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.Services;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import unified.server.common.Players;

/** What the fixtures of these tests ask of Minecraft in a form that differs between releases (1.21.8). */
final class EraFixtures {
    /** The saved data of a container that opens only with a diamond in the hand. */
    static final String DIAMOND_LOCK = "{lock:{items:\"minecraft:diamond\"}}";

    private EraFixtures() {
    }

    static void owner(TamableAnimal animal, UUID owner) {
        animal.setOwnerReference(new EntityReference<>(owner));
    }

    static boolean locked(ShulkerBoxBlockEntity box) {
        return box.saveWithoutMetadata(box.getLevel().registryAccess()).contains("lock");
    }

    /** A player the server knows by name without asking anyone; this release's test server has no profile cache. */
    static void remember(MinecraftServer server, UUID id, String name) {
        if (server.getProfileCache() == null) {
            try {
                var field = MinecraftServer.class.getDeclaredField("services");
                field.setAccessible(true);
                var none = (Services) field.get(server);
                var file = Files.createTempFile("unified-usercache", ".json").toFile();
                file.deleteOnExit();
                field.set(server, new Services(none.sessionService(), none.servicesKeySet(), none.profileRepository(),
                        new GameProfileCache(none.profileRepository(), file)));
            } catch (ReflectiveOperationException | IOException e) {
                throw new AssertionError("test profile cache", e);
            }
        }
        Players.remember(server, id, name);
    }

    /** Nothing to do: in 1.21.8 packets wait among the server's own tasks. */
    static void drain(MinecraftServer server) {
    }
}
