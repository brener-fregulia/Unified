package unified.serversettings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import unified.protocol.Capabilities;
import unified.protocol.MonotonicClock;
import unified.protocol.NamespacedId;
import unified.protocol.admin.AdminDetail;
import unified.protocol.admin.AdminOp;
import unified.protocol.admin.AdminPayload;
import unified.protocol.admin.AdminStatus;
import unified.protocol.admin.AdminValue;
import unified.protocol.message.Message.AdminResult;
import unified.protocol.message.ServerLimits;
import unified.protocol.server.TokenBucket;

/**
 * What the Unified Server Settings module knows and does (administration specification §7, SC9.3), without Minecraft
 * types so it is unit-tested directly. It reads the connection through a {@link Channel}, sends typed
 * {@code ADMIN_REQUEST}s and takes {@code ADMIN_RESULT}s. Client thread only.
 *
 * <p>Rules it keeps:
 * <ul>
 *   <li>Every value shown comes from a typed result and is shown as client-translated or literal text; the server
 *       never sends markup, links or commands.</li>
 *   <li>The client never decides authorization: a control is editable only when the schema entry says
 *       {@code WRITABLE}, and the server checks every request anyway.</li>
 *   <li>Edits are local drafts until applied. Apply sends one {@code SET} at a time, each with the revision the last
 *       confirmed write returned, paced to the server's one write per second; it stops at the first refusal, so the
 *       player sees which values were saved and which were not. A multi-key apply is never presented as atomic.</li>
 *   <li>Undo only drops unsaved drafts; a confirmed remote change is never reverted silently.</li>
 *   <li>A write whose answer never came (session lost, timeout) is reported as unknown, never as a success; a late
 *       result with its request id is accepted as evidence.</li>
 * </ul>
 */
public final class ServerAdminModel {
    /** Answers wait this long; a write without an answer is then reported as unknown. */
    static final long ANSWER_TIMEOUT_MILLIS = 5_000;
    /** The server allows one write per second per session (§5.6); a small margin avoids a needless BUSY. */
    static final long WRITE_SPACING_MILLIS = 1_100;
    /** After BUSY, wait this long before the model asks again on its own. */
    static final long BUSY_RETRY_MILLIS = 1_500;
    private static final String RELOAD_RETRY = "";

    /** The connection as the model needs it. */
    public interface Channel {
        Link link();

        /** Sends one request; its id, or 0 when it was not sent. */
        int send(AdminOp op);
    }

    /** Where the connection's companion stands. */
    public enum State {
        /** Not in a world or on a server. */
        NO_WORLD,
        /** Connected, but the server announced no Unified Server channel (vanilla, or a server without it). */
        NO_COMPANION,
        /** HELLO sent or about to be sent. */
        NEGOTIATING,
        /** The companion did not complete the handshake in time. */
        NO_ANSWER,
        /** The companion speaks another protocol range. */
        MISMATCH,
        /** The companion ended the session (turned off or stopping). */
        ENDED,
        /** A session exists. */
        READY
    }

    /** One snapshot of the connection. {@code grants} and {@code limits} only when READY. */
    public record Link(State state, boolean integratedWorld, long sessionId, int protocol, List<NamespacedId> grants,
            @Nullable ServerLimits limits, int mismatchMin, int mismatchMax) {
        public Link {
            grants = List.copyOf(grants);
        }

        public static Link of(State state) {
            return new Link(state, false, 0, 0, List.of(), null, 0, 0);
        }

        boolean admin() {
            return state == State.READY && grants.contains(Capabilities.ADMIN);
        }
    }

    /** How far this player may see the configuration. */
    public enum Access {
        /** Not known yet (loading, or no session). */
        UNKNOWN,
        /** The companion has no {@code unified:admin}: an older companion. */
        NOT_OFFERED,
        /** The companion has nothing to administer (the integrated host). */
        NOTHING_TO_ADMINISTER,
        /** No configuration permission: version information only. */
        GUEST,
        /** Read permission: values, read-only. */
        READ,
        /** Read and write: editable values (per entry {@code WRITABLE}). */
        WRITE
    }

    /** The result of the last Apply or Reload. */
    public enum Outcome {
        /** Every submitted value was saved (or the reload applied). */
        SAVED,
        /** Some values were saved, then one was refused or unanswered; the rest are still unsaved. */
        PARTIAL,
        /** Nothing was saved. */
        NOT_SAVED,
        /** The answer never came: the change may or may not have been applied. */
        UNKNOWN
    }

    /**
     * The report of one Apply (or Reload): saved keys in order, the key that stopped it with its status and detail,
     * and the keys that were never sent.
     */
    public record Report(boolean reload, Outcome outcome, List<String> saved, @Nullable String failedKey,
            @Nullable AdminStatus status, @Nullable AdminDetail detail, List<String> unsent, boolean sessionLost) {
        public Report {
            saved = List.copyOf(saved);
            unsent = List.copyOf(unsent);
        }
    }

    private enum Kind { INFO, SCHEMA, CHECKS, COUNTERS, SET, RELOAD }

    private record Pending(Kind kind, @Nullable String key, @Nullable AdminValue value, long sentAt, int page) {
    }

    private final Channel channel;
    private final MonotonicClock clock;
    private final Runnable changed;
    private TokenBucket bucket;

    private Link link = Link.of(State.NO_WORLD);
    private final Map<Integer, Pending> pending = new LinkedHashMap<>();
    /** Writes reported as unknown after the timeout; a late result for one of them is still evidence. Bounded. */
    private final Map<Integer, Pending> unanswered = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, Pending> eldest) {
            return size() > 16;
        }
    };

    private AdminPayload.@Nullable Info info;
    private Access access = Access.UNKNOWN;
    private long revision;
    private final Map<String, AdminPayload.Entry> entries = new LinkedHashMap<>();
    private final List<AdminPayload.Entry> loading = new ArrayList<>();
    private boolean schemaComplete;
    private @Nullable List<AdminPayload.Check> checks;
    private @Nullable List<AdminPayload.Counter> counters;

    private boolean wantInfo;
    private boolean wantSchema;
    private boolean wantDiagnostics;
    private boolean wantCounters;
    private long notBefore;

    /** Unsaved values by key: typed (valid) drafts. */
    private final Map<String, AdminValue> drafts = new LinkedHashMap<>();
    /** INT text that does not parse or is out of range, by key; never submitted. */
    private final Map<String, String> invalidText = new LinkedHashMap<>();

    private final List<String> queue = new ArrayList<>();
    private final List<String> saved = new ArrayList<>();
    private boolean applying;
    /**
     * The revision the running Apply writes against: the one the player saw when pressing Apply, then the one each
     * confirmed write of this batch returned. A schema refresh during the batch never moves it, so a change made by
     * someone else in between is a CONFLICT, not silently overwritten.
     */
    private long batchRevision;
    /** SC9.3.1: the write sent again after a BUSY ({@link #RELOAD_RETRY} for Reload); a second BUSY is reported. */
    private @Nullable String busyRetried;
    private boolean reloadRequested;
    private long nextWriteAt;
    private @Nullable Report report;
    private boolean companionDisabledByThisClient;
    /** The server confirmed this client's {@code enabled = false}. */
    private boolean disableConfirmed;
    /** The session ended while this client's disable request was unanswered. */
    private boolean disableUnanswered;

    public ServerAdminModel(Channel channel, MonotonicClock clock, Runnable changed) {
        this.channel = channel;
        this.clock = clock;
        this.changed = changed;
        this.bucket = new TokenBucket(2, 4, clock);
    }

    // ---- Reading ----

    public Link link() {
        return link;
    }

    public AdminPayload.@Nullable Info info() {
        return info;
    }

    public Access access() {
        return access;
    }

    /** The configuration revision; 0 when this player may not read it. */
    public long revision() {
        return revision;
    }

    /** The schema entries in the server's order (complete pages only). */
    public List<AdminPayload.Entry> entries() {
        return List.copyOf(entries.values());
    }

    public AdminPayload.@Nullable Entry entry(String key) {
        return entries.get(key);
    }

    public @Nullable List<AdminPayload.Check> checks() {
        return checks;
    }

    public @Nullable List<AdminPayload.Counter> counters() {
        return counters;
    }

    public Map<String, AdminValue> drafts() {
        return java.util.Collections.unmodifiableMap(drafts);
    }

    public Map<String, String> invalidText() {
        return java.util.Collections.unmodifiableMap(invalidText);
    }

    public @Nullable Report report() {
        return report;
    }

    /** Whether an Apply or Reload is running. */
    public boolean busy() {
        return applying || reloadRequested || pending.values().stream().anyMatch(p -> p.kind == Kind.RELOAD);
    }

    /** Whether anything is still loading (requests in flight or wanted). */
    public boolean loading() {
        return wantInfo || wantSchema || wantDiagnostics || wantCounters
                || pending.values().stream().anyMatch(p -> p.kind != Kind.SET && p.kind != Kind.RELOAD);
    }

    /** Whether {@code key} can be edited now: known, {@code WRITABLE} for this player, and no write running. */
    public boolean editable(String key) {
        AdminPayload.Entry entry = entries.get(key);
        return entry != null && entry.has(AdminPayload.WRITABLE) && access == Access.WRITE && link.admin();
    }

    /** Whether Apply may run: valid drafts, nothing invalid, the session can write, and nothing is running. */
    public boolean canApply() {
        return !drafts.isEmpty() && invalidText.isEmpty() && !busy() && link.admin() && schemaComplete
                && drafts.keySet().stream().allMatch(this::editable);
    }

    /** The value to show for {@code key}: the draft if any, else the server's. */
    public @Nullable AdminValue shown(String key) {
        AdminValue draft = drafts.get(key);
        if (draft != null) {
            return draft;
        }
        AdminPayload.Entry entry = entries.get(key);
        return entry == null ? null : entry.value();
    }

    /**
     * Whether this client's {@code SET enabled = false} was answered {@code OK} (in its session, or as a late,
     * correlated answer) and the session then ended (§7.3, SC9.3.1). A pending request followed by the end of the
     * session is never this: see {@link #disableOutcomeUnknown()}.
     */
    public boolean companionDisabledByThisClient() {
        return companionDisabledByThisClient;
    }

    /**
     * Whether this client's {@code SET enabled = false} was still unanswered when the session ended: the outcome is
     * unknown until a correlated answer arrives (SC9.3.1).
     */
    public boolean disableOutcomeUnknown() {
        return disableUnanswered && !companionDisabledByThisClient;
    }

    // ---- Editing ----

    /** A typed edit (BOOL or ENUM, or a parsed INT); a value equal to the server's drops the draft. */
    public void edit(String key, AdminValue value) {
        AdminPayload.Entry entry = entries.get(key);
        if (entry == null || !editable(key) || value.type() != entry.value().type()) {
            return;
        }
        invalidText.remove(key);
        if (value.equals(entry.value())) {
            drafts.remove(key);
        } else {
            drafts.put(key, value);
        }
        report = null;
        changed.run();
    }

    /**
     * Text typed for an INT entry: a decimal integer inside the entry's range becomes a draft; anything else is kept
     * as invalid text, flagged and never submitted (validated before submitting, AC-SC9-2's client half).
     */
    public void editText(String key, String text) {
        AdminPayload.Entry entry = entries.get(key);
        if (entry == null || !editable(key) || entry.value().type() != AdminValue.INT) {
            return;
        }
        Integer parsed = parseInt(text);
        if (parsed == null || parsed < entry.min() || parsed > entry.max()) {
            drafts.remove(key);
            invalidText.put(key, text);
        } else {
            invalidText.remove(key);
            AdminValue value = new AdminValue.Int(parsed);
            if (value.equals(entry.value())) {
                drafts.remove(key);
            } else {
                drafts.put(key, value);
            }
        }
        report = null;
    }

    /** A decimal integer without sign, fraction or exponent, as the server command accepts; else null. */
    static @Nullable Integer parseInt(String text) {
        String t = text.trim();
        if (t.isEmpty() || t.length() > 10) {
            return null;
        }
        for (int i = 0; i < t.length(); i++) {
            if (t.charAt(i) < '0' || t.charAt(i) > '9') {
                return null;
            }
        }
        long value = Long.parseLong(t);
        return value > Integer.MAX_VALUE ? null : (int) value;
    }

    /** Undo: drops every unsaved draft and invalid text. Confirmed changes stay as they are. */
    public void discard() {
        if (applying) {
            return;
        }
        drafts.clear();
        invalidText.clear();
        report = null;
        changed.run();
    }

    /** Starts applying the drafts, one SET at a time in schema order. */
    public void apply() {
        if (!canApply()) {
            return;
        }
        queue.clear();
        saved.clear();
        for (String key : entries.keySet()) {
            if (drafts.containsKey(key)) {
                queue.add(key);
            }
        }
        applying = true;
        busyRetried = null;
        batchRevision = revision;
        report = null;
        changed.run();
    }

    /** Reloads the server's file (§2.2); refused while drafts or a write are pending is the UI's choice. */
    public void reload() {
        if (busy() || !link.admin() || access != Access.WRITE) {
            return;
        }
        reloadRequested = true;
        busyRetried = null;
        report = null;
        changed.run();
    }

    /** Asks for everything again (Overview "Refresh", or after a change). */
    public void refresh() {
        if (link.admin()) {
            wantInfo = true;
            if (access != Access.NOTHING_TO_ADMINISTER) {
                wantSchema = true;
            }
            wantDiagnostics = access == Access.READ || access == Access.WRITE;
        }
    }

    // ---- Driving ----

    /** Once per client tick while the module is in use. */
    public void tick() {
        Link next = channel.link();
        if (!next.equals(link)) {
            linkChanged(next);
        }
        long now = clock.nanos();
        expire(now);
        if (!link.admin() || now < notBefore) {
            return;
        }
        if (!pending.isEmpty() && pending.values().stream().anyMatch(p -> p.kind != Kind.SET)) {
            // One read or reload at a time keeps the order of results simple; writes are sequential anyway.
            return;
        }
        if (pending.values().stream().anyMatch(p -> p.kind == Kind.SET)) {
            return;
        }
        if (applying && schemaComplete) {
            nextWrite(now);
            return;
        }
        if (reloadRequested) {
            if (now >= nextWriteAt && bucket.tryAcquire()) {
                send(new AdminOp.Reload(revision), new Pending(Kind.RELOAD, null, null, now, 0));
                reloadRequested = false;
            }
            return;
        }
        if (wantInfo) {
            if (bucket.tryAcquire()) {
                wantInfo = false;
                send(new AdminOp.Info(), new Pending(Kind.INFO, null, null, now, 0));
            }
            return;
        }
        if (wantSchema) {
            if (bucket.tryAcquire()) {
                wantSchema = false;
                loading.clear();
                send(new AdminOp.Schema(0), new Pending(Kind.SCHEMA, null, null, now, 0));
            }
            return;
        }
        if (wantDiagnostics) {
            if (bucket.tryAcquire()) {
                wantDiagnostics = false;
                send(new AdminOp.Diagnostics(AdminOp.Diagnostics.CHECKS), new Pending(Kind.CHECKS, null, null, now, 0));
            }
            return;
        }
        if (wantCounters && bucket.tryAcquire()) {
            wantCounters = false;
            send(new AdminOp.Diagnostics(AdminOp.Diagnostics.COUNTERS), new Pending(Kind.COUNTERS, null, null, now, 0));
        }
    }

    private void nextWrite(long now) {
        if (queue.isEmpty()) {
            finishApply(Outcome.SAVED, null, null, null, false);
            return;
        }
        if (now < nextWriteAt || !bucket.tryAcquire()) {
            return;
        }
        String key = queue.getFirst();
        AdminValue value = drafts.get(key);
        AdminPayload.Entry entry = entries.get(key);
        if (value == null) {
            // The refreshed schema already holds this value (nothing to change): skip it.
            queue.removeFirst();
            return;
        }
        if (entry == null || !editable(key)) {
            // The draft was dropped, or the entry is no longer writable (permission, schema change): stop here.
            finishApply(saved.isEmpty() ? Outcome.NOT_SAVED : Outcome.PARTIAL, key, AdminStatus.DENIED, null, false);
            return;
        }
        queue.removeFirst();
        if (!send(new AdminOp.Set(batchRevision, key, value), new Pending(Kind.SET, key, value, now, 0))) {
            queue.addFirst(key);
        }
    }

    private boolean send(AdminOp op, Pending what) {
        int id = channel.send(op);
        if (id == 0) {
            return false;
        }
        pending.put(id, what);
        return true;
    }

    private void linkChanged(Link next) {
        boolean newSession = next.state() != State.READY || next.sessionId() != link.sessionId();
        Link before = link;
        link = next;
        // SC9.3.1: only an OK proves the disable; an unanswered request followed by the end is unknown, and an end
        // with neither is the server's (or an administrator's) own doing.
        if (before.state() == State.READY && next.state() != State.READY && next.state() != State.NEGOTIATING) {
            if (disableConfirmed) {
                companionDisabledByThisClient = true;
            } else if (disableRequestPending()) {
                disableUnanswered = true;
            }
        }
        if (next.state() == State.READY) {
            disableConfirmed = false;
            disableUnanswered = false;
            companionDisabledByThisClient = false;
        }
        if (newSession) {
            // Reads of the old session are void; writes keep waiting for their (possibly late) result or timeout.
            pending.values().removeIf(p -> p.kind != Kind.SET && p.kind != Kind.RELOAD);
            info = null;
            checks = null;
            counters = null;
            access = Access.UNKNOWN;
            schemaComplete = false;
            entries.clear();
            loading.clear();
            bucket = new TokenBucket(2, 4, clock);
            if (next.state() == State.READY && !next.admin()) {
                access = Access.NOT_OFFERED;
            }
            if (next.admin()) {
                wantInfo = true;
                wantSchema = true;
                wantDiagnostics = false;
            } else {
                wantInfo = wantSchema = wantDiagnostics = wantCounters = false;
                // A renegotiation (OFFER_CHANGED: providers or limits changed, often by this Apply) passes through
                // NEGOTIATING: the batch waits for the new session. Any other state ends it.
                boolean transient_ = next.state() == State.NEGOTIATING;
                if (!transient_ && applying && pending.isEmpty()) {
                    // Nothing was in flight: the remaining drafts were simply never sent.
                    finishApply(saved.isEmpty() ? Outcome.NOT_SAVED : Outcome.PARTIAL, null, null, null, true);
                }
                if (!transient_) {
                    reloadRequested = false;
                }
            }
        }
        changed.run();
    }

    /** Whether a SET {@code enabled = false} from this client is still unanswered. */
    private boolean disableRequestPending() {
        for (Pending p : pending.values()) {
            if (p.kind == Kind.SET && "enabled".equals(p.key) && p.value instanceof AdminValue.Bool b && !b.value()) {
                return true;
            }
        }
        return false;
    }

    private void expire(long now) {
        long limit = ANSWER_TIMEOUT_MILLIS * 1_000_000L;
        List<Integer> expired = new ArrayList<>();
        for (Map.Entry<Integer, Pending> e : pending.entrySet()) {
            if (now - e.getValue().sentAt >= limit) {
                expired.add(e.getKey());
            }
        }
        for (int id : expired) {
            Pending p = pending.remove(id);
            switch (p.kind) {
                case SET -> {
                    unanswered.put(id, p);
                    finishApply(Outcome.UNKNOWN, p.key, null, null, link.state() != State.READY);
                }
                case RELOAD -> report = new Report(true, Outcome.UNKNOWN, List.of(), null, null, null, List.of(),
                        link.state() != State.READY);
                default -> {
                    if (link.admin()) {
                        // A lost read: ask again later.
                        switch (p.kind) {
                            case INFO -> wantInfo = true;
                            case SCHEMA -> wantSchema = true;
                            case COUNTERS -> wantCounters = true;
                            default -> wantDiagnostics = true;
                        }
                    }
                }
            }
            changed.run();
        }
    }

    /** An ADMIN_RESULT of this connection. Results for ids this model did not send are ignored. */
    public void onResult(AdminResult result) {
        Pending p = pending.remove(result.requestId());
        if (p == null) {
            p = unanswered.remove(result.requestId());
            if (p == null) {
                return;
            }
        }
        long now = clock.nanos();
        AdminStatus status = result.status();
        if (status == AdminStatus.BUSY && p.kind != Kind.SET && p.kind != Kind.RELOAD) {
            notBefore = now + BUSY_RETRY_MILLIS * 1_000_000L;
            switch (p.kind) {
                case INFO -> wantInfo = true;
                case SCHEMA -> wantSchema = true;
                case COUNTERS -> wantCounters = true;
                default -> wantDiagnostics = true;
            }
            changed.run();
            return;
        }
        switch (p.kind) {
            case INFO -> {
                if (status == AdminStatus.OK && result.payload() instanceof AdminPayload.Info i) {
                    info = i;
                    if (i.platform().equals(NamespacedId.of("unified", "integrated"))) {
                        access = Access.NOTHING_TO_ADMINISTER;
                        wantSchema = false;
                    }
                    if (result.revision() > 0) {
                        revision = Math.max(revision, result.revision());
                    }
                }
            }
            case SCHEMA -> schemaResult(result, p, now);
            case CHECKS -> {
                if (status == AdminStatus.OK && result.payload() instanceof AdminPayload.Checks c) {
                    checks = c.checks();
                    wantCounters = true; // on a later tick, within the request budget
                } else if (status == AdminStatus.DENIED) {
                    checks = null;
                    counters = null;
                }
            }
            case COUNTERS -> {
                if (status == AdminStatus.OK && result.payload() instanceof AdminPayload.Counters c) {
                    counters = c.counters();
                } else if (status == AdminStatus.DENIED) {
                    counters = null;
                }
            }
            case SET -> setResult(result, p, now);
            case RELOAD -> {
                if (status == AdminStatus.BUSY && retryOnce(RELOAD_RETRY, now)) {
                    reloadRequested = true;
                    return;
                }
                nextWriteAt = now + WRITE_SPACING_MILLIS * 1_000_000L;
                if (status == AdminStatus.OK) {
                    revision = result.revision();
                    report = new Report(true, Outcome.SAVED, List.of(), null, status, null, List.of(), false);
                } else {
                    if (status == AdminStatus.CONFLICT && result.revision() > 0) {
                        revision = result.revision();
                    }
                    report = new Report(true, Outcome.NOT_SAVED, List.of(), null, status, result.detail(), List.of(),
                            false);
                }
                refresh();
            }
        }
        changed.run();
    }

    private void schemaResult(AdminResult result, Pending p, long now) {
        AdminStatus status = result.status();
        if (status == AdminStatus.OK && result.payload() instanceof AdminPayload.SchemaPage page) {
            loading.addAll(page.entries());
            if (page.page() + 1 < page.pageCount()) {
                if (bucket.tryAcquire()) {
                    send(new AdminOp.Schema(page.page() + 1), new Pending(Kind.SCHEMA, null, null, now, page.page() + 1));
                } else {
                    // Rare (more than 16 keys): start over on a later tick rather than mix revisions.
                    wantSchema = true;
                }
                return;
            }
            entries.clear();
            boolean writable = false;
            for (AdminPayload.Entry entry : loading) {
                entries.put(entry.key(), entry);
                writable |= entry.has(AdminPayload.WRITABLE);
            }
            loading.clear();
            revision = result.revision();
            schemaComplete = true;
            access = writable ? Access.WRITE : Access.READ;
            // Drafts equal to the confirmed value are no longer changes; other drafts stay, even when no longer
            // writable (the player decides with Undo; Apply stays off).
            drafts.entrySet().removeIf(d -> entries.get(d.getKey()) == null
                    || d.getValue().equals(entries.get(d.getKey()).value()));
            invalidText.keySet().removeIf(k -> entries.get(k) == null);
            if (!applying) {
                wantDiagnostics = true;
            }
        } else if (status == AdminStatus.DENIED) {
            entries.clear();
            loading.clear();
            schemaComplete = false;
            revision = 0;
            checks = null;
            counters = null;
            access = Access.GUEST;
        } else if (status == AdminStatus.UNSUPPORTED_OPERATION) {
            entries.clear();
            access = Access.NOTHING_TO_ADMINISTER;
        }
    }

    private void setResult(AdminResult result, Pending p, long now) {
        AdminStatus status = result.status();
        String key = p.key;
        nextWriteAt = now + WRITE_SPACING_MILLIS * 1_000_000L;
        if (status == AdminStatus.OK) {
            revision = result.revision();
            batchRevision = result.revision();
            saved.add(key);
            if ("enabled".equals(key) && p.value instanceof AdminValue.Bool b) {
                disableConfirmed = !b.value();
                if (!b.value() && link.state() != State.READY && link.state() != State.NEGOTIATING) {
                    // A late, correlated OK after the session ended: now it is proven.
                    companionDisabledByThisClient = true;
                    disableUnanswered = false;
                }
            }
            AdminPayload.Entry entry = entries.get(key);
            if (entry != null) {
                entries.put(key, new AdminPayload.Entry(entry.key(), entry.category(), entry.flags(), p.value,
                        entry.min(), entry.max(), entry.choices()));
            }
            if (p.value.equals(drafts.get(key))) {
                drafts.remove(key);
            }
            if (report != null && report.outcome() == Outcome.UNKNOWN && key.equals(report.failedKey())) {
                // A late answer: the server's evidence that the change was applied after all.
                List<String> confirmed = new ArrayList<>(report.saved());
                confirmed.add(key);
                report = new Report(false, report.unsent().isEmpty() ? Outcome.SAVED : Outcome.PARTIAL, confirmed,
                        null, status, null, report.unsent(), report.sessionLost());
                return;
            }
            if (!applying) {
                return;
            }
            if (queue.isEmpty()) {
                finishApply(Outcome.SAVED, null, null, null, false);
            }
            return;
        }
        if (status == AdminStatus.CONFLICT && result.revision() > 0) {
            revision = result.revision();
        }
        if (!applying) {
            return;
        }
        if (status == AdminStatus.BUSY && retryOnce(key, now)) {
            queue.addFirst(key);
            return;
        }
        finishApply(saved.isEmpty() ? Outcome.NOT_SAVED : Outcome.PARTIAL, key, status, result.detail(), false);
        if (status == AdminStatus.BUSY) {
            nextWriteAt = now + BUSY_RETRY_MILLIS * 1_000_000L;
        }
    }

    /** Whether a write refused with BUSY (nothing was applied) is sent once more, after the wait of §20. */
    private boolean retryOnce(String write, long now) {
        if (write.equals(busyRetried) || link.state() != State.READY && link.state() != State.NEGOTIATING) {
            return false;
        }
        busyRetried = write;
        nextWriteAt = now + BUSY_RETRY_MILLIS * 1_000_000L;
        changed.run();
        return true;
    }

    private void finishApply(Outcome outcome, @Nullable String failedKey, @Nullable AdminStatus status,
            @Nullable AdminDetail detail, boolean sessionLost) {
        if (!applying && outcome != Outcome.UNKNOWN) {
            return;
        }
        Set<String> unsent = new LinkedHashSet<>(queue);
        if (failedKey != null) {
            unsent.remove(failedKey);
        }
        report = new Report(false, outcome, saved, failedKey, status, detail, List.copyOf(unsent), sessionLost);
        applying = false;
        queue.clear();
        saved.clear();
        // Refresh what the server holds now (values, revision, writability); drafts that were not saved stay.
        if (link.admin()) {
            wantSchema = true;
            wantInfo = status == AdminStatus.DENIED;
        }
        changed.run();
    }

    /** The module was closed: drop unsaved drafts (§20 workspace contract). Confirmed values stay. */
    public void closed() {
        if (!applying) {
            drafts.clear();
            invalidText.clear();
            report = null;
        }
    }

    /** A one-line summary of the model's state, for logs and acceptance evidence (no player data). */
    public String debugState() {
        return "link=" + link.state() + "/" + link.sessionId() + " access=" + access + " revision=" + revision
                + " entries=" + entries.size() + " schemaComplete=" + schemaComplete + " drafts=" + drafts.keySet()
                + " invalid=" + invalidText.keySet() + " applying=" + applying + " queue=" + queue + " pending="
                + pending.values().stream().map(p -> p.kind + (p.key == null ? "" : ":" + p.key)).toList()
                + " want=" + (wantInfo ? "I" : "") + (wantSchema ? "S" : "") + (wantDiagnostics ? "D" : "") + (wantCounters ? "C" : "")
                + " report=" + report;
    }

    /** Leaves the reported state of a finished Apply (for Retry, the remaining drafts are applied again). */
    public boolean retryable() {
        return report != null && !report.reload() && report.outcome() != Outcome.SAVED && !drafts.isEmpty();
    }
}
