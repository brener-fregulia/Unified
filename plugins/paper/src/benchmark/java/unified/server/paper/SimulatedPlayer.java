package unified.server.paper;

import java.lang.reflect.Proxy;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;

/**
 * A simulated player for the benchmark: a JDK proxy of {@link Player} that answers only what the companion asks
 * (identity, world, eye position, interaction range, online) and counts what the companion sends instead of writing
 * to a connection. It is never added to the server's player list, never touches a socket and never saves data.
 * Proxy calls add a little reflection cost to the measured path (a pessimistic bias, documented with the results).
 */
final class SimulatedPlayer {
    final UUID id = UUID.randomUUID();
    final String name;
    final Player player;
    long framesSent;
    long bytesSent;

    SimulatedPlayer(String name, Server server, World world, double x, double y, double z, Consumer<byte[]> sink) {
        this.name = name;
        Location eye = new Location(world, x, y + 1.62, z);
        AttributeInstance range = (AttributeInstance) Proxy.newProxyInstance(AttributeInstance.class.getClassLoader(),
                new Class<?>[] {AttributeInstance.class}, (proxy, m, args) -> switch (m.getName()) {
                    case "getValue", "getBaseValue" -> 4.5; // survival block interaction range
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
        this.player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[] {Player.class},
                (proxy, m, args) -> switch (m.getName()) {
                    case "getUniqueId" -> id;
                    case "getName" -> name;
                    case "isOnline" -> true;
                    case "getWorld" -> world;
                    case "getServer" -> server;
                    case "getEyeLocation" -> eye.clone();
                    case "getAttribute" -> range;
                    case "sendPluginMessage" -> {
                        framesSent++;
                        bytesSent += ((byte[]) args[2]).length;
                        sink.accept((byte[]) args[2]);
                        yield null;
                    }
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    case "toString" -> "SimulatedPlayer[" + name + "]";
                    default -> throw new UnsupportedOperationException("benchmark player: " + m.getName());
                });
    }
}
