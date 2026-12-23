package unified.update;

import java.net.URI;
import java.time.Instant;
import java.util.Optional;

/**
 * What is known about updates now. {@code latest} is the newest release that applies to this installation (also when it
 * is the installed one) and {@code page} its release page; both only ever come from a verified manifest.
 */
public record UpdateStatus(State state, Optional<String> latest, Optional<URI> page, Optional<Instant> lastCheck,
        boolean checking) {
    public enum State {
        /** This build cannot verify a manifest (no trusted key, or no released version), so it never asks for one. */
        UNSUPPORTED,
        NEVER_CHECKED,
        /** The last check found nothing newer for this exact installation. */
        CURRENT,
        AVAILABLE,
        /** The last check failed: no answer, or one that was not verified. */
        UNKNOWN
    }

    static UpdateStatus of(State state, Optional<Instant> lastCheck) {
        return new UpdateStatus(state, Optional.empty(), Optional.empty(), lastCheck, false);
    }

    UpdateStatus withChecking(boolean now) {
        return new UpdateStatus(state, latest, page, lastCheck, now);
    }

    public boolean available() {
        return state == State.AVAILABLE;
    }

    /** One line for a server's log and {@code /unified status}. */
    public String line() {
        String result = switch (state) {
            case UNSUPPORTED -> "this build cannot verify releases";
            case NEVER_CHECKED -> "not checked yet";
            case CURRENT -> "nothing newer for this server";
            case AVAILABLE -> latest.orElse("a newer version") + " is available: " + page.map(URI::toString).orElse("");
            case UNKNOWN -> "unknown (the last check failed)";
        };
        return result + lastCheck.map(time -> "; last check " + time).orElse("") + (checking ? "; checking now" : "");
    }
}
