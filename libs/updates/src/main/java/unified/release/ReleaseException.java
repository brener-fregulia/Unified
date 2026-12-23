package unified.release;

/** Release metadata, a signature or an artifact was rejected; the message names the rule. */
public final class ReleaseException extends Exception {
    private static final long serialVersionUID = 1L;

    public ReleaseException(String message) {
        super(message);
    }

    public ReleaseException(String message, Throwable cause) {
        super(message, cause);
    }
}
