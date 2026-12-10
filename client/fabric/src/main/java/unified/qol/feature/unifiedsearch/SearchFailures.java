package unified.qol.feature.unifiedsearch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Logs a search failure once per host and session, not on every keystroke; the host's own result is kept. */
final class SearchFailures {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");
    private static final java.util.Set<String> REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private SearchFailures() {
    }

    static void report(String host, RuntimeException e) {
        if (REPORTED.add(host)) {
            LOGGER.error("Feature {}: search in the {} failed; showing the game's own results (logged once)",
                    UnifiedSearchSettings.ID, host, e);
        }
    }
}
