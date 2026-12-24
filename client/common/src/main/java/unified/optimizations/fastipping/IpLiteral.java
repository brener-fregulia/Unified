package unified.optimizations.fastipping;

import java.net.InetAddress;
import java.util.regex.Pattern;

/**
 * Strict IP literal classification (fast-ip-ping-v1.md §6). Pure: it never touches DNS. Anything it rejects keeps
 * vanilla's resolution, so only a wrong "yes" could change behavior; the accepted forms are therefore narrow.
 */
public final class IpLiteral {
    private static final Pattern DOTTED_QUAD = Pattern.compile("(0|[1-9][0-9]{0,2})([.](0|[1-9][0-9]{0,2})){3}");

    private IpLiteral() {
    }

    /**
     * The address bytes of a strict literal: a dotted quad with parts 0–255 and no leading zeros, or an IPv6 literal
     * without a scope id. Null for hostnames, legacy or shortened IPv4 forms and invalid text, and for a null or
     * empty {@code host}.
     */
    public static byte[] parse(String host) {
        if (host == null || host.isEmpty()) {
            return null;
        }
        if (DOTTED_QUAD.matcher(host).matches()) {
            String[] parts = host.split("\\.");
            byte[] bytes = new byte[4];
            for (int i = 0; i < 4; i++) {
                int part = Integer.parseInt(parts[i]); // at most three ASCII digits: the pattern guarantees it
                if (part > 255) {
                    return null;
                }
                bytes[i] = (byte) part;
            }
            return bytes;
        }
        if (host.indexOf(':') >= 0 && host.indexOf('%') < 0 && ipv6Characters(host)) {
            try {
                return InetAddress.ofLiteral(host).getAddress(); // 16 bytes, or 4 for an IPv4-mapped literal
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        return null;
    }

    /** Letters, digits (Unicode, as before; ofLiteral rejects what is not hexadecimal), ':' and '.' only. */
    private static boolean ipv6Characters(String host) {
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != ':' && c != '.') {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether {@code bytes} is an address that is not reachable on the public internet: loopback, private (RFC 1918),
     * link-local, carrier-grade NAT / Tailscale (100.64.0.0/10), IPv6 unique-local (fc00::/7) or link-local, and the
     * IPv4-mapped forms of those. Mojang's blocklist targets public servers, so these are where the reverse lookup is
     * both useless for the blocklist and most often slow (no PTR record).
     */
    public static boolean isNonPublic(byte[] bytes) {
        if (bytes.length == 4) {
            return isNonPublic4(bytes, 0);
        }
        if (bytes.length != 16) {
            return false;
        }
        if (zeros(bytes, 10) && u(bytes, 10) == 0xFF && u(bytes, 11) == 0xFF) {
            return isNonPublic4(bytes, 12); // IPv4-mapped
        }
        boolean loopback = zeros(bytes, 15) && u(bytes, 15) == 1;
        boolean uniqueLocal = (u(bytes, 0) & 0xFE) == 0xFC;
        boolean linkLocal = u(bytes, 0) == 0xFE && (u(bytes, 1) & 0xC0) == 0x80;
        return loopback || uniqueLocal || linkLocal;
    }

    private static boolean isNonPublic4(byte[] bytes, int at) {
        int a = u(bytes, at);
        int b = u(bytes, at + 1);
        return a == 127 || a == 10
                || (a == 172 && b >= 16 && b <= 31)
                || (a == 192 && b == 168)
                || (a == 169 && b == 254)
                || (a == 100 && b >= 64 && b <= 127);
    }

    /** Whether the first {@code count} bytes are zero. */
    private static boolean zeros(byte[] bytes, int count) {
        for (int i = 0; i < count; i++) {
            if (bytes[i] != 0) {
                return false;
            }
        }
        return true;
    }

    private static int u(byte[] bytes, int index) {
        return bytes[index] & 0xFF;
    }
}
