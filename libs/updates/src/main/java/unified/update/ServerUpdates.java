package unified.update;

import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A server companion's own update check (UPD2), the same on every platform. It exists only while {@code updates.check}
 * is on; its result is one log line and the {@code /unified status} line, for administrators only. Called on the
 * server thread; the check itself runs on the checker's thread.
 */
public final class ServerUpdates {
    private final Supplier<UpdateChecker> factory;
    private final Consumer<String> log;
    private UpdateChecker checker;
    private boolean closed;

    /** @param factory creates the checker when the key is first on: nothing exists before that */
    public ServerUpdates(Supplier<UpdateChecker> factory, Consumer<String> log) {
        this.factory = factory;
        this.log = log;
    }

    /** Follows the configuration: turning the key on runs a check if one is due; turning it off stops everything. */
    public void configure(boolean enabled) {
        if (closed || enabled == (checker != null)) {
            return;
        }
        if (!enabled) {
            stop();
            return;
        }
        UpdateChecker created = factory.get();
        checker = created;
        if (created.status().state() == UpdateStatus.State.UNSUPPORTED) {
            log.accept("Update check: " + created.status().line());
            return;
        }
        created.onChecked(status -> log.accept("Update check: " + status.line()));
        created.checkIfDue(created.defaultChannel());
    }

    /** The status line, or null while the check is off. */
    public String status() {
        return checker == null ? null : checker.status().line();
    }

    /** The server is stopping. */
    public void close() {
        closed = true;
        stop();
    }

    private void stop() {
        if (checker != null) {
            checker.close();
            checker = null;
        }
    }
}
