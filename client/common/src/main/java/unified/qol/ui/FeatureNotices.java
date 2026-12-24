package unified.qol.ui;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;

/**
 * Lines a feature shows under its description that depend on what is installed or chosen now (for example which recipe
 * viewers use Unified Search). Internal to the mod, like {@link FeatureActions}; read when the panel is built.
 */
public final class FeatureNotices {
    private static final Map<String, Supplier<List<Component>>> NOTICES = new ConcurrentHashMap<>();

    private FeatureNotices() {
    }

    public static void register(String featureId, Supplier<List<Component>> notice) {
        NOTICES.put(featureId, notice);
    }

    public static List<Component> of(String featureId) {
        Supplier<List<Component>> notice = NOTICES.get(featureId);
        return notice == null ? List.of() : notice.get();
    }
}
