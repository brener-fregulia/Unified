package unified.client.neoforge.viewer;

import java.util.Set;

/** Known faults of REI builds for NeoForge; names no REI type, so it can be read without REI. */
final class ReiFaults {
    /**
     * The builds whose filter submenus end the game (unified-search-v1.md §18.4): they call a private constructor of the
     * game. Exact versions, so that a corrected build is not held back; every new build must be checked.
     */
    private static final Set<String> CRASHING_MENU = Set.of("26.2.820", "26.3.825", "26.4.827");

    private ReiFaults() {
    }

    static boolean menuCrashes(String reiVersion) {
        return CRASHING_MENU.contains(reiVersion.split("\\+", 2)[0]);
    }
}
