package unified.optimizations.fastipping;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.net.spi.InetAddressResolver;
import java.net.spi.InetAddressResolverProvider;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Test runtime only (META-INF/services in src/test): counts the JVM's forward and reverse DNS lookups and answers
 * without any network: reverse lookups return a fixed name, forward lookups know only the names in {@link #HOSTS}.
 */
public final class CountingResolverProvider extends InetAddressResolverProvider {
    static final String PTR_NAME = "ptr.blocked.example";
    static final AtomicInteger FORWARD = new AtomicInteger();
    static final AtomicInteger REVERSE = new AtomicInteger();
    static final Map<String, byte[]> HOSTS = new HashMap<>(Map.of(
            "localhost", new byte[] {127, 0, 0, 1},
            "mc.example.com", new byte[] {(byte) 203, 0, 113, 5}));
    private static volatile byte[] lastReversed;

    static void reset() {
        FORWARD.set(0);
        REVERSE.set(0);
    }

    @Override
    public InetAddressResolver get(Configuration configuration) {
        return new InetAddressResolver() {
            @Override
            public Stream<InetAddress> lookupByName(String host, LookupPolicy policy) throws UnknownHostException {
                FORWARD.incrementAndGet();
                // The JDK confirms a PTR answer with a forward lookup of that name.
                byte[] bytes = host.equals(PTR_NAME) ? lastReversed : HOSTS.get(host);
                if (bytes == null) {
                    throw new UnknownHostException(host);
                }
                return Stream.of(InetAddress.getByAddress(host, bytes));
            }

            @Override
            public String lookupByAddress(byte[] addr) {
                REVERSE.incrementAndGet();
                lastReversed = addr.clone();
                return PTR_NAME;
            }
        };
    }

    @Override
    public String name() {
        return "unified-optimizations-test-counting";
    }
}
