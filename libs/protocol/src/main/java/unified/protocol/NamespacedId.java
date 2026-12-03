package unified.protocol;

import unified.protocol.ProtocolException.Reason;

/**
 * A {@code namespace:path} identifier with Minecraft's character rules: namespace {@code [a-z0-9_.-]}, path
 * {@code [a-z0-9_.-/]}, both non-empty, at most {@link ProtocolLimits#MAX_ID_BYTES} in total. Used for capability ids,
 * dimensions and block or entity type ids. Never a translated label.
 */
public record NamespacedId(String namespace, String path) {
    public NamespacedId {
        if (namespace == null || path == null || namespace.isEmpty() || path.isEmpty()
                || namespace.length() + 1 + path.length() > ProtocolLimits.MAX_ID_BYTES) {
            throw new ProtocolException(Reason.BAD_ID, "length");
        }
        for (int i = 0; i < namespace.length(); i++) {
            if (!allowed(namespace.charAt(i), false)) {
                throw new ProtocolException(Reason.BAD_ID, "namespace character");
            }
        }
        for (int i = 0; i < path.length(); i++) {
            if (!allowed(path.charAt(i), true)) {
                throw new ProtocolException(Reason.BAD_ID, "path character");
            }
        }
    }

    public static NamespacedId of(String namespace, String path) {
        return new NamespacedId(namespace, path);
    }

    /** Parses {@code namespace:path}; a missing namespace is an error (no implicit {@code minecraft:}). */
    public static NamespacedId parse(String text) {
        int colon = text == null ? -1 : text.indexOf(':');
        if (colon <= 0) {
            throw new ProtocolException(Reason.BAD_ID, "no namespace");
        }
        return new NamespacedId(text.substring(0, colon), text.substring(colon + 1));
    }

    private static boolean allowed(char c, boolean path) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '.' || c == '-'
                || (path && c == '/');
    }

    @Override
    public String toString() {
        return namespace + ':' + path;
    }
}
