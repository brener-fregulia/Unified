package unified.server.paper;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.lang.reflect.Proxy;
import org.bukkit.Keyed;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;

/**
 * Offline adapter benchmark only (never on a server's class path): lets Bukkit's registry-backed constants such as
 * {@link Attribute#BLOCK_INTERACTION_RANGE} initialize without a server. Attribute lookups return a placeholder
 * attribute (the simulated player answers any attribute with the survival interaction range); nothing else resolves.
 */
@SuppressWarnings("removal") // the interface still declares the Class overload; it must be implemented
public final class FakeRegistryAccess implements RegistryAccess {
    @Override
    public <T extends Keyed> Registry<T> getRegistry(Class<T> type) {
        return registry(type == Attribute.class);
    }

    @Override
    public <T extends Keyed> Registry<T> getRegistry(RegistryKey<T> key) {
        return registry(key == RegistryKey.ATTRIBUTE);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Keyed> Registry<T> registry(boolean attributes) {
        return (Registry<T>) Proxy.newProxyInstance(Registry.class.getClassLoader(), new Class<?>[] {Registry.class},
                (proxy, m, args) -> switch (m.getName()) {
                    case "getOrThrow", "get" -> attributes ? attribute() : null;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }

    private static Attribute attribute() {
        return (Attribute) Proxy.newProxyInstance(Attribute.class.getClassLoader(), new Class<?>[] {Attribute.class},
                (proxy, m, args) -> switch (m.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }
}
