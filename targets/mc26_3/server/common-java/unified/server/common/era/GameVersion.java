package unified.server.common.era;

import net.minecraft.SharedConstants;

/** The running Minecraft release, such as {@code 1.21.5} (version adapter). */
public final class GameVersion {
    private GameVersion() {
    }

    public static String name() {
        return SharedConstants.getCurrentVersion().name();
    }
}
