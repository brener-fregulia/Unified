package unified.settings.transfer;

import java.io.IOException;

/** A bundle that is refused as a whole. The message is for the log; {@link #reason()} is what the player is told. */
public final class BundleException extends IOException {
    private static final long serialVersionUID = 1L;

    public enum Reason {
        NOT_A_BUNDLE, DAMAGED, TOO_LARGE, NEWER_FORMAT
    }

    private final Reason reason;

    BundleException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
