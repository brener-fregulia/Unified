package unified.optimizations.fastipping;

import unified.test.era.TestEra;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.multiplayer.resolver.AddressCheck;
import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddressResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The lookups are counted by {@link CountingResolverProvider}, installed for the test JVM only, so the absence of the
 * reverse lookup is proven by calls, not timings (fast-ip-ping-v1.md §10).
 */
class FastIpPingTest {
    /** Records what the blocklist predicates are asked, like vanilla's AddressCheck: host name and IP, then host. */
    private static final class RecordingCheck implements AddressCheck {
        private final Set<String> blocked;
        final List<String> asked = new ArrayList<>();

        RecordingCheck() {
            this(Set.of());
        }

        RecordingCheck(Set<String> blocked) {
            this.blocked = blocked;
        }

        @Override
        public boolean isAllowed(ResolvedServerAddress address) {
            String name = address.getHostName();
            String ip = address.getHostIp();
            asked.add("resolved:" + name + "/" + ip);
            return !blocked.contains(name) && !blocked.contains(ip);
        }

        @Override
        public boolean isAllowed(ServerAddress address) {
            asked.add("typed:" + address.getHost());
            return !blocked.contains(address.getHost());
        }
    }

    /** Vanilla's ServerNameResolver steps for a host that resolves directly: SYSTEM resolution, then the checks. */
    private static Optional<ResolvedServerAddress> vanilla(ServerAddress address, AddressCheck check) {
        Optional<ResolvedServerAddress> resolved = ServerAddressResolver.SYSTEM.resolve(address);
        if (resolved.isPresent()) {
            return check.isAllowed(resolved.get()) && check.isAllowed(address) ? resolved : Optional.empty();
        }
        return Optional.empty(); // the SRV step runs only here, in vanilla; the fast path never reaches it
    }

    private static int lookups() {
        return CountingResolverProvider.REVERSE.get() + CountingResolverProvider.FORWARD.get();
    }

    @BeforeEach
    void reset() throws Exception {
        // Load Minecraft's classes and logging first: their one-time setup resolves the local host name.
        TestEra.address("warm.up", 1);
        ResolvedServerAddress.from(new InetSocketAddress(InetAddress.getByAddress(new byte[] {1, 2, 3, 4}), 1));
        ServerAddressResolver.LOGGER.isDebugEnabled();
        CountingResolverProvider.reset();
    }

    @Test
    void vanillaReverseResolvesALiteralForTheBlocklist() {
        RecordingCheck check = new RecordingCheck();
        vanilla(TestEra.address("192.168.1.20", 25565), check);
        assertEquals(1, CountingResolverProvider.REVERSE.get(), "the problem: one PTR query per ping");
        assertTrue(check.asked.getFirst().startsWith("resolved:") && check.asked.getFirst().endsWith("/192.168.1.20"));
    }

    @Test
    void nonPublicLiteralsSkipEveryLookupAndKeepPortAndChecks() throws Exception {
        List<Map.Entry<String, Integer>> cases = List.of(Map.entry("192.168.1.20", 25565),
                Map.entry("127.0.0.1", 25570), Map.entry("100.101.102.103", 1), Map.entry("10.0.0.7", 65535),
                Map.entry("::1", 25565), Map.entry("fd7a:115c:a1e0::1", 25566));
        for (Map.Entry<String, Integer> c : cases) {
            String host = c.getKey();
            int port = c.getValue();
            reset();
            RecordingCheck check = new RecordingCheck();
            Optional<ResolvedServerAddress> result = FastIpPing.resolve(TestEra.address(host, port), check);
            assertNotNull(result, host);
            assertEquals(0, CountingResolverProvider.REVERSE.get(), host + ": no reverse lookup");
            assertEquals(0, CountingResolverProvider.FORWARD.get(), host + ": no forward lookup");
            ResolvedServerAddress resolved = result.get();
            assertEquals(port, resolved.getPort(), host + ": port preserved");
            assertEquals(port, resolved.asInetSocketAddress().getPort());
            assertEquals(InetAddress.ofLiteral(host), resolved.asInetSocketAddress().getAddress(), host);
            assertEquals(List.of("resolved:" + host + "/" + resolved.getHostIp(), "typed:" + host), check.asked,
                    host + ": vanilla's two checks in vanilla's order, with the typed text as the host name");
        }
    }

    @Test
    void blockedAddressesAreStillRefused() {
        assertEquals(Optional.empty(),
                FastIpPing.resolve(TestEra.address("192.168.1.20", 25565), new RecordingCheck(Set.of("192.168.1.20"))));
        assertEquals(0, CountingResolverProvider.REVERSE.get());
    }

    @Test
    void publicLiteralsHostnamesAndInvalidTextKeepVanilla() {
        for (String host : List.of("8.8.8.8", "2001:db8::1", "localhost", "mc.example.com", "999.1.1.1", "1..2.3",
                "127.1", "fe80::1%eth0", "")) {
            assertNull(FastIpPing.resolve(TestEra.address(host, 25565), new RecordingCheck()), host);
            assertEquals(0, lookups(), "after " + host);
        }
        assertEquals(0, lookups(), "deciding to fall back performs no lookup");
        // A hostname then resolves as in vanilla: one forward lookup, the name kept, no reverse lookup.
        RecordingCheck check = new RecordingCheck();
        Optional<ResolvedServerAddress> result = vanilla(TestEra.address("localhost", 25565), check);
        assertTrue(result.isPresent());
        assertEquals(1, CountingResolverProvider.FORWARD.get());
        assertEquals(0, CountingResolverProvider.REVERSE.get());
        // An unknown name fails resolution, where vanilla would try its SRV record next.
        assertFalse(vanilla(TestEra.address("no-such-host.invalid", 25565), new RecordingCheck()).isPresent());
    }
}
