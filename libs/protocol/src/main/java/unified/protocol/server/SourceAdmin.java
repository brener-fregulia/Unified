package unified.protocol.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.Supplier;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolLimits;
import unified.protocol.admin.AdminPayload;

/**
 * The {@link AdminDesk.Backend} of a dedicated companion (Fabric, Paper): version and checks from the same
 * {@link CompanionDiagnostics.Source} as {@code /unified}, the running {@link LiveConfig}, and the platform's own two
 * permission checks, evaluated on every request.
 */
public final class SourceAdmin<P> implements AdminDesk.Backend<P> {
    private final Supplier<CompanionDiagnostics.Source> source;
    private final NamespacedId platform;
    private final Predicate<P> read;
    private final Predicate<P> change;

    public SourceAdmin(Supplier<CompanionDiagnostics.Source> source, NamespacedId platform, Predicate<P> read,
            Predicate<P> change) {
        this.source = source;
        this.platform = platform;
        this.read = read;
        this.change = change;
    }

    @Override
    public AdminPayload.Info info() {
        CompanionDiagnostics.Source s = source.get();
        return info(s.companionVersion(), platform, s.minecraftVersion());
    }

    /** Version fields as {@code ascii} tokens: anything outside {@code [0-9A-Za-z.+_-]} becomes {@code _}. */
    public static AdminPayload.Info info(String version, NamespacedId platform, String minecraft) {
        return new AdminPayload.Info(token(version, AdminPayload.MAX_VERSION_BYTES), platform,
                token(minecraft, AdminPayload.MAX_MINECRAFT_BYTES), ProtocolLimits.PROTOCOL_VERSION,
                ProtocolLimits.PROTOCOL_VERSION);
    }

    static String token(String text, int max) {
        StringBuilder b = new StringBuilder();
        for (char c : (text == null || text.isEmpty() ? "unknown" : text).toCharArray()) {
            if (b.length() == max) {
                break;
            }
            boolean ok = c >= '0' && c <= '9' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c == '.' || c == '+'
                    || c == '_' || c == '-';
            b.append(ok ? c : '_');
        }
        return b.toString();
    }

    @Override
    public boolean mayRead(P player) {
        return read.test(player);
    }

    @Override
    public boolean mayChange(P player) {
        return change.test(player);
    }

    @Override
    public LiveConfig live() {
        return source.get().liveConfig();
    }

    @Override
    public List<AdminPayload.Check> checks() {
        return checks(CompanionDiagnostics.checks(source.get()));
    }

    /** {@code /unified validate} checks as ids the client translates ({@code unified:companion_endpoint}, …). */
    static List<AdminPayload.Check> checks(List<CompanionDiagnostics.Check> checks) {
        List<AdminPayload.Check> out = new ArrayList<>();
        for (CompanionDiagnostics.Check check : checks) {
            if (out.size() == AdminPayload.MAX_DIAGNOSTICS) {
                break;
            }
            String id = check.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
            out.add(new AdminPayload.Check(NamespacedId.of("unified", id), switch (check.result()) {
                case PASS -> 0;
                case WARN -> 1;
                case FAIL -> 2;
            }));
        }
        return out;
    }
}
