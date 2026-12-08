package unified.optimizations.fastipping;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.Optional;
import net.minecraft.client.multiplayer.resolver.AddressCheck;
import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Server-list ping resolution for non-public literal IPs without the reverse DNS lookup (fast-ip-ping-v1.md §5).
 *
 * <p>Vanilla resolves a literal with {@code InetAddress.getByName} (no lookup, but no hostname kept), and then its
 * blocklist check asks the address for a hostname, which is a reverse (PTR) query. Here the address is built from the
 * literal's bytes with the typed text as its hostname, so the same check runs on the typed text and the IP, in
 * vanilla's order, without a query. For any other host (public IPs, hostnames, invalid text) the caller runs vanilla.
 *
 * <p>Stateless; runs on the server pinger threads.
 */
public final class FastIpPing {
    private FastIpPing() {
    }

    /**
     * The fast result (empty when the blocklist refuses the address), or null when vanilla must resolve
     * {@code address}. The null/empty distinction is the Mixin's contract: null falls back to vanilla.
     */
    @SuppressWarnings("OptionalAssignedToNull")
    public static Optional<ResolvedServerAddress> resolve(ServerAddress address, AddressCheck check) {
        String host = address.getHost();
        byte[] bytes = IpLiteral.parse(host);
        if (bytes == null || !IpLiteral.isNonPublic(bytes)) {
            return null;
        }
        InetAddress inet;
        try {
            inet = InetAddress.getByAddress(host, bytes);
        } catch (UnknownHostException | RuntimeException e) {
            return null;
        }
        ResolvedServerAddress resolved = ResolvedServerAddress.from(new InetSocketAddress(inet, address.getPort()));
        // Vanilla's order: the resolved address (host name and IP), then the typed address.
        return check.isAllowed(resolved) && check.isAllowed(address) ? Optional.of(resolved) : Optional.empty();
    }
}
