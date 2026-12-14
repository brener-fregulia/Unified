package unified.protocol.server;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import unified.protocol.NamespacedId;
import unified.protocol.admin.AdminDetail;
import unified.protocol.admin.AdminOp;
import unified.protocol.admin.AdminPayload;
import unified.protocol.admin.AdminStatus;
import unified.protocol.admin.AdminValue;
import unified.protocol.message.Message.AdminRequest;
import unified.protocol.message.Message.AdminResult;

/**
 * Answers {@code ADMIN_REQUEST} frames (SC9.2; administration specification §5.3–§5.6) for one endpoint. Typed
 * operations only, never command text. Every request is checked against the platform's permissions when it runs
 * (a permission revoked mid-session applies at once). Writes go through {@link LiveConfig}, the same path as
 * {@code /unified config set} and {@code /unified reload}: strict validation, atomic persistence, rollback and one
 * audit line per applied change. Server thread only.
 *
 * <p>Order for each request: a remembered request id gets its remembered result (never applied twice); a lower,
 * unremembered id is {@code INVALID} ({@link AdminDetail#REQUEST_ID}); the admin bucket (2/s, burst 4) and one write
 * per second give {@code BUSY} (not remembered, so the same id may be retried); then permission, key, type and range,
 * the base revision ({@code CONFLICT}) and the change. The revision in a result is 0 for a player who may not read the
 * configuration.
 */
public final class AdminDesk<P> {
    /** What the platform supplies: identity, permissions, the live configuration and checks. */
    public interface Backend<P> {
        /** Version information every Unified client may see (Q-SC23). */
        AdminPayload.Info info();

        /** The diagnostic permission ({@code unified:admin} / {@code unified.admin}). */
        boolean mayRead(P player);

        /** The configuration permission ({@code unified:admin.config} / {@code unified.admin.config}). */
        boolean mayChange(P player);

        /** The running configuration, or {@code null} where it cannot be administered (the integrated host). */
        LiveConfig live();

        /** Local health checks with stable ids, PASS 0, WARN 1, FAIL 2. */
        List<AdminPayload.Check> checks();
    }

    /** At most this many schema entries per page (§5.4 list bound). */
    public static final int PAGE_SIZE = AdminPayload.MAX_ENTRIES;

    private final Backend<P> backend;

    public AdminDesk(Backend<P> backend) {
        this.backend = backend;
    }

    public Backend<P> backend() {
        return backend;
    }

    /** The result for one decoded request; {@code counters} supplies the endpoint's counters. */
    AdminResult answer(ServerSession session, P player, UUID id, String name, AdminRequest request, long now,
            java.util.function.Supplier<List<AdminPayload.Counter>> counters) {
        int requestId = request.requestId();
        AdminOp op = request.op();
        AdminResult remembered = session.remembered(requestId);
        if (remembered != null) {
            return replay(player, remembered);
        }
        if (requestId <= session.highestAdminId()) {
            return new AdminResult(requestId, op.code(), AdminStatus.INVALID, 0, AdminDetail.REQUEST_ID, null);
        }
        if (!session.adminBucket().tryAcquire() || op.writes() && !session.writeAllowed(now)) {
            return AdminResult.of(requestId, op.code(), AdminStatus.BUSY, 0);
        }
        AdminResult result = compute(player, id, name, requestId, op, counters);
        // Only an attempt that reached LiveConfig spends the write slot; refusals still spent a request token.
        if (op.writes() && (result.status() == AdminStatus.OK || result.status() == AdminStatus.FAILED)) {
            session.wrote(now);
        }
        session.remember(result);
        return result;
    }

    /**
     * A remembered result, re-authorized now (SC9.2-D7 as corrected 2026-12-14): the effect is never repeated, but a
     * player who lost the permission the operation needs gets {@code DENIED} instead of the remembered values, and a
     * player who lost the read permission no longer sees the revision.
     */
    private AdminResult replay(P player, AdminResult remembered) {
        boolean read = mayRead(player);
        boolean allowed = switch (remembered.op()) {
            case AdminOp.SCHEMA, AdminOp.DIAGNOSTICS -> read;
            case AdminOp.SET, AdminOp.RELOAD -> mayWrite(player);
            default -> true; // INFO is public (Q-SC23); an unknown op carried nothing
        };
        if (!allowed) {
            return AdminResult.of(remembered.requestId(), remembered.op(), AdminStatus.DENIED, 0);
        }
        if (!read && remembered.revision() != 0) {
            return new AdminResult(remembered.requestId(), remembered.op(), remembered.status(), 0,
                    remembered.detail(), remembered.payload());
        }
        return remembered;
    }

    /** The read tier: {@code admin}. */
    private boolean mayRead(P player) {
        return backend.mayRead(player);
    }

    /**
     * The write tier (SC9.2-D6 as corrected 2026-12-14): {@code admin.config} counts only together with
     * {@code admin}. A player holding the write permission alone could change values they cannot read, so they get
     * neither; nothing is granted that the platform did not grant.
     */
    private boolean mayWrite(P player) {
        return backend.mayRead(player) && backend.mayChange(player);
    }

    /** A request over the server's global budgets: BUSY, never remembered. */
    static AdminResult busy(AdminRequest request) {
        return AdminResult.of(request.requestId(), request.op().code(), AdminStatus.BUSY, 0);
    }

    private AdminResult compute(P player, UUID id, String name, int requestId, AdminOp op,
            java.util.function.Supplier<List<AdminPayload.Counter>> counters) {
        LiveConfig live = backend.live();
        boolean read = mayRead(player);
        long revision = read && live != null ? live.revision() : 0;
        switch (op) {
            case AdminOp.Info info -> {
                return new AdminResult(requestId, op.code(), AdminStatus.OK, revision, null, backend.info());
            }
            case AdminOp.Schema schema -> {
                if (live == null) {
                    return AdminResult.of(requestId, op.code(), AdminStatus.UNSUPPORTED_OPERATION, 0);
                }
                if (!read) {
                    return AdminResult.of(requestId, op.code(), AdminStatus.DENIED, 0);
                }
                AdminPayload.SchemaPage page = page(live.config(), schema.page(), mayWrite(player));
                if (page == null) {
                    return new AdminResult(requestId, op.code(), AdminStatus.INVALID, revision, AdminDetail.RANGE, null);
                }
                return new AdminResult(requestId, op.code(), AdminStatus.OK, revision, null, page);
            }
            case AdminOp.Set set -> {
                if (live == null) {
                    return AdminResult.of(requestId, op.code(), AdminStatus.UNSUPPORTED_OPERATION, 0);
                }
                if (!mayWrite(player)) {
                    return AdminResult.of(requestId, op.code(), AdminStatus.DENIED, revision);
                }
                ConfigKey key = ConfigKey.byKey(set.key());
                if (key == null) {
                    return AdminResult.of(requestId, op.code(), AdminStatus.UNKNOWN_KEY, revision);
                }
                AdminDetail invalid = validate(key, set.value());
                if (invalid != null) {
                    return new AdminResult(requestId, op.code(), AdminStatus.INVALID, revision, invalid, null);
                }
                if (set.baseRevision() != live.revision()) {
                    return AdminResult.of(requestId, op.code(), AdminStatus.CONFLICT, live.revision());
                }
                LiveConfig.Outcome outcome = live.set(actor(name, id), key.key(), set.value().text());
                return written(requestId, op, outcome, AdminDetail.RANGE);
            }
            case AdminOp.Reload reload -> {
                if (live == null) {
                    return AdminResult.of(requestId, op.code(), AdminStatus.UNSUPPORTED_OPERATION, 0);
                }
                if (!mayWrite(player)) {
                    return AdminResult.of(requestId, op.code(), AdminStatus.DENIED, revision);
                }
                if (reload.baseRevision() != live.revision()) {
                    return AdminResult.of(requestId, op.code(), AdminStatus.CONFLICT, live.revision());
                }
                return written(requestId, op, live.reload(actor(name, id)), AdminDetail.FILE);
            }
            case AdminOp.Diagnostics diagnostics -> {
                if (!read) {
                    return AdminResult.of(requestId, op.code(), AdminStatus.DENIED, 0);
                }
                AdminPayload payload = diagnostics.kind() == AdminOp.Diagnostics.CHECKS
                        ? new AdminPayload.Checks(backend.checks()) : new AdminPayload.Counters(counters.get());
                return new AdminResult(requestId, op.code(), AdminStatus.OK, revision, null, payload);
            }
            case AdminOp.Unknown unknown -> {
                return AdminResult.of(requestId, op.code(), AdminStatus.UNSUPPORTED_OPERATION, revision);
            }
        }
    }

    private static LiveConfig.Actor actor(String name, UUID id) {
        return new LiveConfig.Actor(name, id, "protocol");
    }

    private static AdminResult written(int requestId, AdminOp op, LiveConfig.Outcome outcome, AdminDetail invalid) {
        return switch (outcome.status()) {
            case OK, UNCHANGED -> new AdminResult(requestId, op.code(), AdminStatus.OK, outcome.revision(), null,
                    new AdminPayload.None());
            case UNKNOWN_KEY -> AdminResult.of(requestId, op.code(), AdminStatus.UNKNOWN_KEY, outcome.revision());
            case INVALID -> new AdminResult(requestId, op.code(), AdminStatus.INVALID, outcome.revision(), invalid,
                    null);
            case FAILED -> AdminResult.of(requestId, op.code(), AdminStatus.FAILED, outcome.revision());
        };
    }

    /** Type and range against the registry; nothing is clamped (AC-SC9-2). */
    static AdminDetail validate(ConfigKey key, AdminValue value) {
        if (key.integer()) {
            if (!(value instanceof AdminValue.Int number)) {
                return AdminDetail.TYPE;
            }
            return number.value() < key.min() || number.value() > key.max() ? AdminDetail.RANGE : null;
        }
        return value instanceof AdminValue.Bool ? null : AdminDetail.TYPE;
    }

    /** One page of the schema, or {@code null} past the last page. */
    static AdminPayload.SchemaPage page(CompanionConfig config, int page, boolean writable) {
        ConfigKey[] keys = ConfigKey.values();
        int pages = Math.max(1, (keys.length + PAGE_SIZE - 1) / PAGE_SIZE);
        if (page >= pages) {
            return null;
        }
        List<AdminPayload.Entry> entries = new ArrayList<>();
        for (int i = page * PAGE_SIZE; i < Math.min(keys.length, (page + 1) * PAGE_SIZE); i++) {
            ConfigKey key = keys[i];
            int flags = AdminPayload.LIVE | (writable ? AdminPayload.WRITABLE : 0)
                    | (key.sensitive() ? AdminPayload.SENSITIVE : 0);
            entries.add(new AdminPayload.Entry(key.key(), key.category(), flags, AdminValue.of(key.get(config)),
                    key.min(), key.max(), List.of()));
        }
        return new AdminPayload.SchemaPage(page, pages, entries);
    }

    /** The endpoint's counters with stable ids (never per-player data). */
    static List<AdminPayload.Counter> counters(CompanionEndpoint.Stats stats, int sessions) {
        return List.of(counter("sessions", sessions), counter("queries", stats.queries()),
                counter("answered", stats.answered()), counter("busy", stats.busy()),
                counter("ignored", stats.ignored()), counter("dropped", stats.dropped()),
                counter("malformed", stats.malformed()), counter("provider_failures", stats.providerFailures()));
    }

    private static AdminPayload.Counter counter(String name, long value) {
        return new AdminPayload.Counter(NamespacedId.of("unified", name), value);
    }
}
