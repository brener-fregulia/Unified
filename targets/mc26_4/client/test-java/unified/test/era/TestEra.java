package unified.test.era;

import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.QueryProperties;

/** 26.4 test-only constructors: key events carry a repeat flag, addresses query properties (MV2.2 adapter). */
public final class TestEra {
    private TestEra() {}

    public static KeyEvent key(int key, int scancode, int modifiers) {
        return new KeyEvent(key, scancode, modifiers, false);
    }

    public static ServerAddress address(String host, int port) {
        return new ServerAddress(host, port, QueryProperties.EMPTY);
    }
}
