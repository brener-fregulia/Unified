package unified.protocol;

/**
 * An opaque provider-defined revision. The protocol only compares revisions for equality; a provider may derive it
 * from a fingerprint of its fields, a counter, or not supply one at all ({@link #NONE}). It is never a cryptographic
 * hash and never proof of authorization: the server validates every query before comparing.
 */
public record Revision(boolean present, long value) {
    public static final Revision NONE = new Revision(false, 0);

    public Revision {
        if (!present && value != 0) {
            throw new ProtocolException(ProtocolException.Reason.BAD_VALUE, "absent revision with a value");
        }
    }

    public static Revision of(long value) {
        return new Revision(true, value);
    }

    /** True only when both are present and equal: an absent revision never matches anything. */
    public boolean matches(Revision other) {
        return present && other != null && other.present && value == other.value;
    }
}
