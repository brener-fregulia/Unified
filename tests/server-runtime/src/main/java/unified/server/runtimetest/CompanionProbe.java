package unified.server.runtimetest;

import unified.server.common.CompanionServer;
import unified.server.UnifiedServerFabric;

/** Companion-side reads; loaded only when Unified Server Fabric is installed. Server thread. */
final class CompanionProbe {
    private CompanionProbe() {
    }

    static int sessions() {
        CompanionServer companion = UnifiedServerFabric.current();
        return companion == null ? -1 : companion.sessionCount();
    }

    static long queries() {
        CompanionServer companion = UnifiedServerFabric.current();
        return companion == null ? -1 : companion.stats().queries();
    }
}
