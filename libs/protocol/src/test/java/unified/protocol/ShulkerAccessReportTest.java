package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import unified.protocol.message.Codec;
import unified.protocol.message.Direction;
import unified.protocol.message.Message;
import unified.protocol.message.Message.SaAction;
import unified.protocol.message.Message.SaStateRequest;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.server.CompanionDiagnostics.Check;
import unified.protocol.server.CompanionDiagnostics.OnlinePlayer;
import unified.protocol.server.CompanionEndpoint;
import unified.protocol.server.RateLimitedLog;
import unified.protocol.server.ShulkerDesk;
import unified.protocol.server.TargetChecks;
import unified.protocol.shulker.ShulkerStatus;

/**
 * SA4.1 (PO brief 2026-12-19, §5): {@code /unified player} reports the player's effective Shulker Access now, from live
 * state, and keeps the connection-time grant, the provider, the runtime, the current permission and the session apart.
 */
class ShulkerAccessReportTest {
    private final FakeClock clock = new FakeClock();
    private final UUID alex = UUID.randomUUID();
    private final Set<UUID> permitted = new HashSet<>();
    private final Set<UUID> online = new HashSet<>();
    private long tick;
    private CompanionEndpoint<UUID> endpoint;
    private String problem;
    private boolean remote;

    /** A backend whose permission is the live {@link #permitted} set, as the platforms check it on every frame. */
    private final ShulkerDesk.Backend<UUID> backend = new ShulkerDesk.Backend<>() {
        @Override
        public boolean allowed(UUID p) {
            return endpointConfig().shulkerAccess() && permitted.contains(p);
        }

        @Override
        public boolean observations() {
            return remote;
        }

        @Override
        public ShulkerDesk.Issue issue(UUID p, SaStateRequest r) {
            return new ShulkerDesk.Issue(ShulkerStatus.OK, 0, r.stateId(), "binding");
        }

        @Override
        public ShulkerDesk.Outcome apply(UUID p, Object binding, SaAction a) {
            return ShulkerDesk.Outcome.refuse(ShulkerStatus.FAULT, 0, a.stateId());
        }
    };

    private CompanionConfig config;

    private CompanionConfig endpointConfig() {
        return config;
    }

    private static CompanionConfig withShulkerAccess(boolean on) {
        return CompanionConfig.parse(Map.of("providers", Map.of("shulker_access", on)), new ArrayList<>());
    }

    private final CompanionEndpoint.Platform<UUID> platform = new CompanionEndpoint.Platform<>() {
        @Override
        public UUID id(UUID p) {
            return p;
        }

        @Override
        public String name(UUID p) {
            return "Alex";
        }

        @Override
        public TargetChecks checks(UUID p) {
            return new PipelineTest.Checks();
        }

        @Override
        public void send(UUID p, byte[] frame) {
        }

        @Override
        public UUID online(UUID id) {
            return online.contains(id) ? id : null;
        }
    };

    private final CompanionDiagnostics.Source source = new CompanionDiagnostics.Source() {
        @Override public String companionName() { return "Unified Server Test"; }
        @Override public String companionVersion() { return "test"; }
        @Override public String platform() { return "Test server"; }
        @Override public String minecraftVersion() { return "26.3"; }
        @Override public CompanionConfig.Loaded config() {
            return new CompanionConfig.Loaded(java.nio.file.Path.of("unified-server.json"), config,
                    CompanionConfig.Origin.FILE, List.of());
        }
        @Override public CompanionEndpoint<?> endpoint() { return endpoint; }
        @Override public boolean incomingChannelRegistered() { return true; }
        @Override public boolean outgoingChannelRegistered() { return true; }
        @Override public List<Check> platformChecks() { return List.of(); }
        @Override public OnlinePlayer player(String name) {
            return online.contains(alex) ? new OnlinePlayer("Alex", alex, true) : null;
        }
        @Override public Boolean shulkerAccessPermission(UUID player) {
            return online.contains(player) ? permitted.contains(player) : null;
        }
        @Override public String shulkerAccessProblem() { return problem; }
    };

    @BeforeEach
    void setUp() {
        config = withShulkerAccess(true);
        endpoint = new CompanionEndpoint<>(config, clock, new RateLimitedLog(new RateLimitedLog.Sink() {
            @Override
            public void warn(String line) {
            }

            @Override
            public void info(String line) {
            }
        }, false, clock), platform);
        online.add(alex);
    }

    private void hello() {
        tick += CompanionEndpoint.HELLO_INTERVAL_TICKS;
        endpoint.receive(alex, Codec.encode(new Message.Hello(1, 1), Direction.SERVERBOUND), tick++);
    }

    private List<String> report() {
        return CompanionDiagnostics.player(source, "Alex");
    }

    private String line(String prefix) {
        return report().stream().filter(l -> l.strip().startsWith(prefix)).findFirst().orElse("<none>").strip();
    }

    @Test
    void permittedBeforeConnecting() {
        endpoint.attachShulkerAccess(backend);
        permitted.add(alex);
        hello();
        assertEquals("Shulker Access now: available", line("Shulker Access now"));
        assertEquals("Negotiated at connection: granted", line("Negotiated"));
        assertEquals("Provider: on", line("Provider"));
        assertEquals("Runtime: attached", line("Runtime"));
        assertEquals("Permission now: yes", line("Permission now"));
    }

    @Test
    void revokedDuringTheSessionIsReportedAtOnce() {
        endpoint.attachShulkerAccess(backend);
        permitted.add(alex);
        hello();
        permitted.remove(alex);
        assertEquals("Shulker Access now: unavailable, not permitted now", line("Shulker Access now"));
        assertEquals("Negotiated at connection: granted", line("Negotiated"), "the old grant stays a fact, not access");
        assertEquals("Permission now: no", line("Permission now"));
    }

    @Test
    void grantedDuringTheSessionNeedsANewNegotiation() {
        endpoint.attachShulkerAccess(backend);
        hello(); // not permitted at connection: not offered
        permitted.add(alex);
        assertEquals("Negotiated at connection: not granted", line("Negotiated"));
        assertEquals("Permission now: yes", line("Permission now"));
        assertTrue(line("Shulker Access now").startsWith("Shulker Access now: unavailable, not negotiated"),
                report().toString());
        hello(); // the existing lifecycle: a new negotiation, nothing restored implicitly
        assertEquals("Shulker Access now: available", line("Shulker Access now"));
    }

    @Test
    void providerDisabledAndEnabledDuringTheSession() {
        endpoint.attachShulkerAccess(backend);
        permitted.add(alex);
        hello();
        config = withShulkerAccess(false);
        endpoint.reconfigure(config);
        endpoint.attachShulkerAccess(null); // what the dedicated platforms do on a live disable
        assertEquals("Shulker Access now: unavailable, the provider is off (providers.shulker_access)",
                line("Shulker Access now"));
        assertEquals("Provider: off", line("Provider"));
        assertEquals("Runtime: not attached", line("Runtime"));
        config = withShulkerAccess(true);
        endpoint.reconfigure(config);
        endpoint.attachShulkerAccess(backend);
        assertEquals("Shulker Access now: available", line("Shulker Access now"));
        assertTrue(line("Session").contains("no requests"), "a new engine state: no token or counter carried over");
    }

    @Test
    void unsupportedRuntimeIsNamed() {
        problem = "Paper 26.3 build 277 is not qualified (qualified: [273])";
        permitted.add(alex);
        hello();
        assertEquals("Shulker Access now: unavailable, not attached on this server: " + problem,
                line("Shulker Access now"));
        assertEquals("Runtime: not attached, " + problem, line("Runtime"));
    }

    @Test
    void clientWithoutTheCapability() {
        remote = true; // schema 2 needs the client's declaration
        endpoint.attachShulkerAccess(backend);
        permitted.add(alex);
        hello(); // a HELLO without SCHEMAS: an older client that never declares Shulker Access
        assertTrue(line("Shulker Access now").startsWith("Shulker Access now: unavailable, not negotiated"),
                report().toString());
        assertEquals("Negotiated at connection: granted, but the client did not declare it (older client)",
                line("Negotiated"));
    }

    @Test
    void providerOffAndNeverNegotiatedIsOneLine() {
        config = withShulkerAccess(false);
        endpoint.reconfigure(config);
        hello();
        assertEquals(List.of("Shulker Access now: unavailable, the provider is off (providers.shulker_access)"),
                report().stream().filter(l -> l.contains("Shulker Access") || l.startsWith("  ")).toList());
    }
}
