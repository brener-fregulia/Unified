package unified.optimizations.era;

import java.net.InetAddress;
import java.net.UnknownHostException;

/** Java 21 has no {@code InetAddress.ofLiteral} (version adapter). */
public final class Ipv6Literal {
    private Ipv6Literal() {}

    /** The bytes of an IPv6 literal without a zone; never a name lookup. Throws IllegalArgumentException otherwise. */
    public static byte[] parse(String literal) {
        // getByName reads a text that starts like an address and contains a colon as a literal or refuses it. Only that
        // form gets there, so it never asks a name server.
        if (!literal.matches("[0-9A-Fa-f:][0-9A-Fa-f:.]*") || literal.indexOf(':') < 0) {
            throw new IllegalArgumentException(literal);
        }
        try {
            return InetAddress.getByName(literal).getAddress();
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException(literal, e);
        }
    }
}
