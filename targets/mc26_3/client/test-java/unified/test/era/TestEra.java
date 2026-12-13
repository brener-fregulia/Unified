package unified.test.era;

import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/** 26.3 test-only constructors whose signatures changed in 26.4 (MV2.2 adapter; never in the distributed JAR). */
public final class TestEra {
    private TestEra() {}

    public static KeyEvent key(int key, int scancode, int modifiers) {
        return new KeyEvent(key, scancode, modifiers);
    }

    public static ServerAddress address(String host, int port) {
        return new ServerAddress(host, port);
    }
}
