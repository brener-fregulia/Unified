package unified.optimizations.era;

import java.net.InetAddress;

/** Java 25 parses address literals itself (version adapter). */
public final class Ipv6Literal {
    private Ipv6Literal() {}

    /** The bytes of an IPv6 literal without a zone; never a name lookup. Throws IllegalArgumentException otherwise. */
    public static byte[] parse(String literal) {
        return InetAddress.ofLiteral(literal).getAddress();
    }
}
