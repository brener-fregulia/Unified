package unified.uspike.shared;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Proves that the client and server spike mods share one copy of this library when both are installed: each
 * registers here, so a single copy sees both names, two copies would each see one. Also carries post-start checks
 * other mods contribute (the server mod's Mixin check, run by the client once the title screen is up).
 */
public final class SharedCopy {
    private static final Map<String, String> USERS = new ConcurrentHashMap<>();
    private static final List<Runnable> LATE_CHECKS = new CopyOnWriteArrayList<>();

    private SharedCopy() {
    }

    /** Registers a user and returns every user this copy has seen, sorted. */
    public static String register(String who, String detail) {
        USERS.put(who, detail);
        return users();
    }

    public static String users() {
        return String.join(",", USERS.keySet().stream().sorted().toList());
    }

    /** A stable identity of this class instance, to compare across mods. */
    public static String identity() {
        return Integer.toHexString(System.identityHashCode(SharedCopy.class));
    }

    public static void addLateCheck(Runnable check) {
        LATE_CHECKS.add(check);
    }

    public static void runLateChecks() {
        LATE_CHECKS.forEach(Runnable::run);
    }
}
