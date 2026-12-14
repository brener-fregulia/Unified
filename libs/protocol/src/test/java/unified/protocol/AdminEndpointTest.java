package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.protocol.admin.AdminDetail;
import unified.protocol.admin.AdminOp;
import unified.protocol.admin.AdminPayload;
import unified.protocol.admin.AdminStatus;
import unified.protocol.admin.AdminValue;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.FailureCode;
import unified.protocol.message.Grant;
import unified.protocol.message.Message;
import unified.protocol.server.AdminDesk;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.ConfigFile;
import unified.protocol.server.LiveConfig;
import unified.protocol.server.RateLimitedLog;
import unified.protocol.server.TargetChecks;

/**
 * SC9.2 (administration specification §5): extension negotiation, OFFER_CHANGED pacing, typed administration with
 * permissions on every request, revisions, duplicates, replay, rate limits and reconnects, against a real
 * {@link LiveConfig} and file.
 */
class AdminEndpointTest {
    @TempDir
    Path dir;

    private final FakeClock clock = new FakeClock();
    private final List<String> audit = new ArrayList<>();
    private long tick;
    private CompanionEndpoint<Player> endpoint;
    private LiveConfig live;

    static final class Player {
        final UUID id = UUID.randomUUID();
        final String name;
        boolean read;
        boolean change;
        boolean online = true;
        final List<Message> received = new ArrayList<>();

        Player(String name, boolean read, boolean change) {
            this.name = name;
            this.read = read;
            this.change = change;
        }

        Message last() {
            return received.getLast();
        }

        <T> List<T> all(Class<T> type) {
            return received.stream().filter(type::isInstance).map(type::cast).toList();
        }
    }

    private final List<Player> players = new ArrayList<>();

    private final CompanionEndpoint.Platform<Player> platform = new CompanionEndpoint.Platform<>() {
        @Override
        public UUID id(Player p) {
            return p.id;
        }

        @Override
        public String name(Player p) {
            return p.name;
        }

        @Override
        public TargetChecks checks(Player p) {
            return new PipelineTest.Checks();
        }

        @Override
        public void send(Player p, byte[] frame) {
            p.received.add(Codec.decode(frame, Direction.CLIENTBOUND));
        }

        @Override
        public Player online(UUID id) {
            return players.stream().filter(p -> p.id.equals(id) && p.online).findFirst().orElse(null);
        }
    };

    private final AdminDesk.Backend<Player> backend = new AdminDesk.Backend<>() {
        @Override
        public AdminPayload.Info info() {
            return new AdminPayload.Info("26.3.0", NamespacedId.of("unified", "test"), "26.3", 1, 1);
        }

        @Override
        public boolean mayRead(Player p) {
            return p.read;
        }

        @Override
        public boolean mayChange(Player p) {
            return p.change;
        }

        @Override
        public LiveConfig live() {
            return live;
        }

        @Override
        public List<AdminPayload.Check> checks() {
            return List.of(new AdminPayload.Check(NamespacedId.of("unified", "configuration"), 0));
        }
    };

    @BeforeEach
    void setUp() throws IOException {
        Path file = dir.resolve("unified-server.json");
        Files.writeString(file, "{\"enabled\": true, \"limits\": {\"burst\": 8}}\n");
        CompanionConfig.Loaded loaded = CompanionConfig.loadReport(file, LiveConfigTest.TestJson::parse);
        endpoint = new CompanionEndpoint<>(loaded.config(), clock,
                new RateLimitedLog(new RateLimitedLog.Sink() {
                    @Override
                    public void warn(String line) {
                    }

                    @Override
                    public void info(String line) {
                    }
                }, false, clock), platform);
        live = new LiveConfig(loaded, new ConfigFile(file, LiveConfigTest.TestJson::parse, ConfigFile.FILES),
                (previous, next) -> endpoint.reconfigure(next), new LiveConfig.Log() {
                    @Override
                    public void info(String line) {
                        audit.add(line);
                    }

                    @Override
                    public void warn(String line) {
                        audit.add(line);
                    }
                });
        endpoint.attachAdmin(backend);
    }

    private Player player(String name, boolean read, boolean change) {
        Player p = new Player(name, read, change);
        players.add(p);
        return p;
    }

    private void send(Player p, Message m) {
        endpoint.receive(p, Codec.encode(m, Direction.SERVERBOUND), ++tick);
    }

    private Message.Welcome hello(Player p) {
        send(p, new Message.Hello(1, 1));
        return assertInstanceOf(Message.Welcome.class, p.last());
    }

    private static int index(Message.Welcome welcome, NamespacedId id) {
        for (int i = 0; i < welcome.grants().size(); i++) {
            if (welcome.grants().get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    /** A new client: HELLO, then SCHEMAS declaring offer_changed and admin. */
    private Message.Welcome join(Player p) {
        Message.Welcome first = hello(p);
        send(p, new Message.Schemas(List.of(
                new Message.SchemaSet(index(first, Capabilities.OFFER_CHANGED), List.of(1)),
                new Message.SchemaSet(index(first, Capabilities.ADMIN), List.of(1)))));
        Message.Welcome again = assertInstanceOf(Message.Welcome.class, p.last());
        assertEquals(first.sessionId(), again.sessionId(), "the same session, regranted");
        return again;
    }

    private Message.AdminResult admin(Player p, int id, AdminOp op) {
        send(p, new Message.AdminRequest(id, op));
        return assertInstanceOf(Message.AdminResult.class, p.last());
    }

    @Test
    void offersTheExtensionsAndAnOldClientGetsNoExtensionFrame() throws IOException {
        Player old = player("Old", true, true);
        Message.Welcome welcome = hello(old);
        assertTrue(index(welcome, Capabilities.OFFER_CHANGED) >= 0);
        assertTrue(index(welcome, Capabilities.ADMIN) >= 0);
        int before = old.received.size();
        assertEquals(LiveConfig.Status.OK, live.set(LiveConfig.Actor.console(), "providers.entity_timers", "false")
                .status());
        clock.advanceMillis(2_000);
        endpoint.tick();
        assertEquals(before, old.received.size(), "never told: it did not declare unified:offer_changed");
    }

    @Test
    void schemasIsAnsweredOncePerWelcome() {
        Player p = player("Alex", false, false);
        join(p);
        int before = p.received.size();
        send(p, new Message.Schemas(List.of(new Message.SchemaSet(0, List.of(1)))));
        assertEquals(before, p.received.size(), "a second SCHEMAS is ignored");
    }

    @Test
    void aGrantWithNoCommonSchemaIsOmitted() {
        Player p = player("Alex", false, false);
        Message.Welcome first = hello(p);
        int admin = index(first, Capabilities.ADMIN);
        send(p, new Message.Schemas(List.of(new Message.SchemaSet(admin, List.of(2)))));
        Message.Welcome again = assertInstanceOf(Message.Welcome.class, p.last());
        assertEquals(-1, index(again, Capabilities.ADMIN));
        send(p, new Message.AdminRequest(1, new AdminOp.Info()));
        Message.Failure failure = assertInstanceOf(Message.Failure.class, p.last(), "admin no longer granted");
        assertEquals(FailureCode.MALFORMED, failure.code());
    }

    @Test
    void liveChangesArePacedToOnePerSecondPerSession() {
        Player p = player("Alex", false, false);
        join(p);
        live.set(LiveConfig.Actor.console(), "providers.entity_timers", "false");
        assertEquals(1, p.all(Message.OfferChanged.class).size(), "sent at once");
        live.set(LiveConfig.Actor.console(), "providers.entity_timers", "true");
        endpoint.tick();
        assertEquals(1, p.all(Message.OfferChanged.class).size(), "the second waits");
        clock.advanceMillis(1_000);
        endpoint.tick();
        assertEquals(2, p.all(Message.OfferChanged.class).size(), "flushed by the tick");
        endpoint.tick();
        assertEquals(2, p.all(Message.OfferChanged.class).size());
        clock.advanceMillis(5_000);
        live.set(LiveConfig.Actor.console(), "limits.burst", "9");
        assertEquals(3, p.all(Message.OfferChanged.class).size(),
                "SC9.2-D12 (corrected 2026-12-14): advertised WELCOME limits changed, so renegotiate");
        live.set(LiveConfig.Actor.console(), "limits.burst", "10");
        live.set(LiveConfig.Actor.console(), "limits.requests_per_second", "7");
        endpoint.tick();
        assertEquals(3, p.all(Message.OfferChanged.class).size(), "paced");
        clock.advanceMillis(1_000);
        endpoint.tick();
        assertEquals(4, p.all(Message.OfferChanged.class).size(), "coalesced into one");
        Message.Welcome again = hello(p);
        assertEquals(10, again.limits().burst());
        assertEquals(7, again.limits().requestsPerSecond());
        clock.advanceMillis(5_000);
        live.set(LiveConfig.Actor.console(), "limits.requests_per_tick", "33");
        assertEquals(4, p.all(Message.OfferChanged.class).size(), "a server-only budget is not in the WELCOME");
    }

    @Test
    void aQueryOnAnExtensionGrantIsUnsupported() {
        Player p = player("Alex", false, false);
        Message.Welcome welcome = join(p);
        send(p, new Message.Query(1, PipelineTest.OVERWORLD, PipelineTest.SPAWNER,
                List.of(new CapabilityQuery(index(welcome, Capabilities.ADMIN), Revision.NONE))));
        Message.Result result = assertInstanceOf(Message.Result.class, p.last());
        assertEquals(unified.protocol.message.Status.UNSUPPORTED, result.answers().getFirst().status());
    }

    @Test
    void infoIsOpenAndEverythingElseNeedsPermissionChecks() {
        Player p = player("Guest", false, false);
        join(p);
        Message.AdminResult info = admin(p, 1, new AdminOp.Info());
        assertEquals(AdminStatus.OK, info.status());
        assertEquals(0, info.revision(), "no revision for a player who may not read");
        assertEquals(AdminStatus.DENIED, admin(p, 2, new AdminOp.Schema(0)).status());
        assertEquals(AdminStatus.DENIED, admin(p, 3, new AdminOp.Diagnostics(1)).status());
        assertEquals(AdminStatus.DENIED, admin(p, 4, new AdminOp.Set(0, "enabled", new AdminValue.Bool(false)))
                .status());
        clock.advanceMillis(1_000);
        assertEquals(AdminStatus.DENIED, admin(p, 5, new AdminOp.Reload(0)).status());
        assertTrue(live.config().enabled(), "nothing changed");
    }

    @Test
    void schemaAndDiagnosticsForAReader() {
        Player p = player("Reader", true, false);
        join(p);
        AdminPayload.SchemaPage page = assertInstanceOf(AdminPayload.SchemaPage.class,
                admin(p, 1, new AdminOp.Schema(0)).payload());
        assertTrue(page.entries().stream().noneMatch(e -> (e.flags() & AdminPayload.WRITABLE) != 0),
                "read-only for a player without the config permission");
        assertTrue(page.entries().stream().anyMatch(e -> e.key().equals("limits.burst")));
        assertInstanceOf(AdminPayload.Checks.class, admin(p, 2, new AdminOp.Diagnostics(1)).payload());
        AdminPayload.Counters counters = assertInstanceOf(AdminPayload.Counters.class,
                admin(p, 3, new AdminOp.Diagnostics(2)).payload());
        assertTrue(counters.counters().stream().anyMatch(c -> c.id().equals(NamespacedId.of("unified", "sessions"))));
        assertEquals(AdminStatus.INVALID, admin(p, 4, new AdminOp.Schema(9)).status());
    }

    @Test
    void setValidatesRevisionsAndAudits() throws IOException {
        Player p = player("Admin", true, true);
        join(p);
        long revision = admin(p, 1, new AdminOp.Info()).revision();
        Message.AdminResult wrongType = admin(p, 2, new AdminOp.Set(revision, "limits.burst", new AdminValue.Bool(true)));
        assertEquals(AdminDetail.TYPE, wrongType.detail());
        Message.AdminResult range = admin(p, 3, new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(100_000)));
        assertEquals(AdminDetail.RANGE, range.detail(), range.toString());
        assertEquals(AdminStatus.UNKNOWN_KEY, admin(p, 4, new AdminOp.Set(revision, "limits.nothing",
                new AdminValue.Int(1))).status());
        clock.advanceMillis(2_000); // the request bucket (2/s, burst 4)
        assertEquals(AdminStatus.CONFLICT, admin(p, 5, new AdminOp.Set(revision + 1, "limits.burst",
                new AdminValue.Int(16))).status());
        Message.AdminResult ok = admin(p, 6, new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(16)));
        assertEquals(AdminStatus.OK, ok.status());
        assertEquals(revision + 1, ok.revision());
        assertEquals(16, live.config().burst());
        assertTrue(Files.readString(dir.resolve("unified-server.json")).contains("16"), "persisted");
        assertTrue(audit.stream().anyMatch(l -> l.contains("Admin") && l.contains("limits.burst")), audit.toString());
        // A stale revision after another administrator's change.
        clock.advanceMillis(1_000);
        assertEquals(AdminStatus.CONFLICT, admin(p, 7, new AdminOp.Set(revision, "limits.burst",
                new AdminValue.Int(12))).status());
        assertEquals(16, live.config().burst());
    }

    @Test
    void duplicatesReplayTheirResultAndOlderIdsAreRefused() {
        Player p = player("Admin", true, true);
        join(p);
        long revision = admin(p, 1, new AdminOp.Info()).revision();
        Message.AdminResult first = admin(p, 2, new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(16)));
        int audited = audit.size();
        clock.advanceMillis(1_000);
        Message.AdminResult again = admin(p, 2, new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(16)));
        assertEquals(first, again, "the remembered result, not applied twice");
        assertEquals(audited, audit.size());
        assertEquals(AdminStatus.OK, admin(p, 1, new AdminOp.Info()).status(), "id 1 is remembered too");
        // Ids must increase: once 2 is no longer among the last 16 results, it is refused, never reapplied.
        for (int i = 3; i <= 20; i++) {
            clock.advanceMillis(1_000);
            admin(p, i, new AdminOp.Info());
        }
        clock.advanceMillis(1_000);
        Message.AdminResult forgotten = admin(p, 2, new AdminOp.Info());
        assertEquals(AdminStatus.INVALID, forgotten.status());
        assertEquals(AdminDetail.REQUEST_ID, forgotten.detail());
    }

    @Test
    void requestsAndWritesAreRateLimited() {
        Player p = player("Admin", true, true);
        join(p);
        int busy = 0;
        for (int i = 1; i <= 6; i++) {
            if (admin(p, i, new AdminOp.Info()).status() == AdminStatus.BUSY) {
                busy++;
            }
        }
        assertEquals(2, busy, "burst 4");
        clock.advanceMillis(5_000);
        long revision = live.revision();
        assertEquals(AdminStatus.OK, admin(p, 10, new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(16)))
                .status());
        Message.AdminResult second = admin(p, 11, new AdminOp.Set(revision + 1, "limits.burst",
                new AdminValue.Int(17)));
        assertEquals(AdminStatus.BUSY, second.status(), "one write per second");
        clock.advanceMillis(1_000);
        assertEquals(AdminStatus.OK, admin(p, 11, new AdminOp.Set(revision + 1, "limits.burst",
                new AdminValue.Int(17))).status(), "BUSY is not remembered: the same id may be retried");
    }

    @Test
    void aRevokedPermissionAppliesToTheNextRequest() {
        Player p = player("Admin", true, true);
        join(p);
        assertNotEquals(0, admin(p, 1, new AdminOp.Info()).revision());
        p.read = false;
        p.change = false;
        assertEquals(AdminStatus.DENIED, admin(p, 2, new AdminOp.Schema(0)).status());
        assertEquals(0, admin(p, 3, new AdminOp.Info()).revision());
    }

    @Test
    void writeNeedsReadAndTheConfigPermissionAloneGrantsNothing() {
        // SC9.2-D6 (corrected 2026-12-14): admin.config without admin is not a usable write-only state.
        Player p = player("WriteOnly", false, true);
        join(p);
        long before = live.revision();
        assertEquals(AdminStatus.DENIED, admin(p, 1, new AdminOp.Set(0, "limits.burst", new AdminValue.Int(16)))
                .status());
        clock.advanceMillis(1_000);
        assertEquals(AdminStatus.DENIED, admin(p, 2, new AdminOp.Reload(0)).status());
        assertEquals(AdminStatus.DENIED, admin(p, 3, new AdminOp.Schema(0)).status(), "no read granted either");
        assertEquals(AdminStatus.DENIED, admin(p, 4, new AdminOp.Diagnostics(1)).status());
        assertEquals(before, live.revision());
        // Both tiers: writable entries; read alone: read-only entries.
        Player both = player("Both", true, true);
        join(both);
        AdminPayload.SchemaPage page = assertInstanceOf(AdminPayload.SchemaPage.class,
                admin(both, 1, new AdminOp.Schema(0)).payload());
        assertTrue(page.entries().stream().allMatch(e -> (e.flags() & AdminPayload.WRITABLE) != 0));
    }

    @Test
    void aReplayIsReauthorizedAndNeverReapplied() {
        // SC9.2-D7 (corrected 2026-12-14): a cached result is re-checked against current permissions.
        Player p = player("Admin", true, true);
        join(p);
        long revision = admin(p, 1, new AdminOp.Info()).revision();
        Message.AdminResult schema = admin(p, 2, new AdminOp.Schema(0));
        assertEquals(AdminStatus.OK, schema.status());
        Message.AdminResult checks = admin(p, 3, new AdminOp.Diagnostics(1));
        Message.AdminResult set = admin(p, 4, new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(16)));
        assertEquals(AdminStatus.OK, set.status());
        int audited = audit.size();
        clock.advanceMillis(5_000);
        assertEquals(schema, admin(p, 2, new AdminOp.Schema(0)), "still authorized: the same result");
        p.change = false;
        Message.AdminResult deniedSet = admin(p, 4, new AdminOp.Set(revision, "limits.burst", new AdminValue.Int(16)));
        assertEquals(AdminStatus.DENIED, deniedSet.status(), "write revoked");
        assertEquals(audited, audit.size(), "never applied again");
        assertEquals(16, live.config().burst());
        p.read = false;
        Message.AdminResult deniedSchema = admin(p, 2, new AdminOp.Schema(0));
        assertEquals(AdminStatus.DENIED, deniedSchema.status());
        assertEquals(null, deniedSchema.payload(), "the remembered values are not exposed");
        assertEquals(0, deniedSchema.revision());
        assertEquals(AdminStatus.DENIED, admin(p, 3, new AdminOp.Diagnostics(1)).status());
        Message.AdminResult info = admin(p, 1, new AdminOp.Info());
        assertEquals(AdminStatus.OK, info.status(), "version information stays public");
        assertEquals(0, info.revision(), "the revision is hidden after revocation");
        p.read = true;
        p.change = true;
        assertEquals(checks, admin(p, 3, new AdminOp.Diagnostics(1)), "restored: replayed, still not recomputed");
    }

    @Test
    void unknownOperationsAndMissingAdministration() {
        Player p = player("Admin", true, true);
        join(p);
        assertEquals(AdminStatus.UNSUPPORTED_OPERATION, admin(p, 1, new AdminOp.Unknown(9)).status());
        endpoint.attachAdmin(null);
        Player late = player("Late", true, true);
        Message.Welcome welcome = hello(late);
        assertEquals(-1, index(welcome, Capabilities.ADMIN), "not offered without a backend");
        send(late, new Message.AdminRequest(1, new AdminOp.Info()));
        assertEquals(FailureCode.MALFORMED, assertInstanceOf(Message.Failure.class, late.last()).code());
        assertTrue(p.all(Message.OfferChanged.class).size() == 1, "the declared session heard admin go");
    }

    @Test
    void aReconnectStartsAFreshSession() {
        Player p = player("Admin", true, true);
        Message.Welcome first = join(p);
        admin(p, 5, new AdminOp.Info());
        endpoint.disconnect(p.id);
        tick += 100;
        Message.Welcome second = join(p);
        assertNotEquals(first.sessionId(), second.sessionId());
        assertEquals(AdminStatus.OK, admin(p, 1, new AdminOp.Info()).status(), "request ids start again");
    }

    @Test
    void anExtensionFrameWithoutTheGrantIsMalformed() {
        Player p = player("Old", true, true);
        send(p, new Message.Schemas(List.of(new Message.SchemaSet(0, List.of(1)))));
        assertTrue(p.received.isEmpty(), "no session: ignored, no reply");
    }

    @Test
    void theInvitedHelloPassesTheThrottle() {
        Player p = player("Alex", false, false);
        long sessionBefore = join(p).sessionId();
        live.set(LiveConfig.Actor.console(), "providers.entity_timers", "false");
        assertInstanceOf(Message.OfferChanged.class, p.last());
        Message.Welcome again = hello(p); // the same tick window as the first HELLO
        assertNotEquals(sessionBefore, again.sessionId());
        assertEquals(-1, index(again, Capabilities.ENTITY_TIMERS), "the new offer");
    }
}
