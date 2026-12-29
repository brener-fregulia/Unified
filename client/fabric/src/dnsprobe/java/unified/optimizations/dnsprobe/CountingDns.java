package unified.optimizations.dnsprobe;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.net.spi.InetAddressResolver;
import java.net.spi.InetAddressResolverProvider;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Development game tests only (on the boot class path of the fastipping run): wraps the JVM's built-in resolver and counts lookups, so the tests prove which pings
 * perform a reverse (PTR) lookup. The JDK loads it from the boot class path while the game code runs in
 * Fabric's class loader, so the counters live in the JDK-shared system properties table.
 */
public final class CountingDns extends InetAddressResolverProvider {
    public static final String REVERSE = "unified_optimizations.test.dns.reverse";
    public static final String FORWARD = "unified_optimizations.test.dns.forward";

    /**
     * As a Java agent (NeoForge and Forge runs). The JDK chooses its resolver once, at the first lookup, with the context
     * class loader of the thread that happens to ask; a mod loader's threads can have one that does not find this class.
     */
    public static void premain(String arguments) throws UnknownHostException {
        Thread.currentThread().setContextClassLoader(ClassLoader.getSystemClassLoader());
        InetAddress.getByName("localhost");
        if (counter(FORWARD).get() == 0) {
            throw new IllegalStateException("the JDK did not take the counting resolver");
        }
        reset();
    }

    @Override
    public InetAddressResolver get(Configuration configuration) {
        InetAddressResolver builtin = configuration.builtinResolver();
        return new InetAddressResolver() {
            @Override
            public Stream<InetAddress> lookupByName(String host, LookupPolicy policy) throws UnknownHostException {
                counter(FORWARD).incrementAndGet();
                return builtin.lookupByName(host, policy);
            }

            @Override
            public String lookupByAddress(byte[] addr) throws UnknownHostException {
                counter(REVERSE).incrementAndGet();
                return builtin.lookupByAddress(addr);
            }
        };
    }

    @Override
    public String name() {
        return "unified-optimizations-gametest-counting";
    }

    public static AtomicInteger counter(String name) {
        return (AtomicInteger) System.getProperties().computeIfAbsent(name, k -> new AtomicInteger());
    }

    public static void reset() {
        counter(REVERSE).set(0);
        counter(FORWARD).set(0);
    }
}
