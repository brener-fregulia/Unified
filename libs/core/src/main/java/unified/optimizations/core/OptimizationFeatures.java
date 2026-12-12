package unified.optimizations.core;

import java.util.List;

/** The implemented optimizations (docs/optimizations/README.md, catalog). */
public final class OptimizationFeatures {
    /** Fast IP Ping: no reverse DNS for server-list pings of non-public literal IPs (fast-ip-ping-v1.md). */
    public static final OptimizationFeature FAST_IP_PING = new OptimizationFeature("fast_ip_ping",
            OptimizationFeature.Category.NETWORK, true, List.of("fastipping", "fastserverpings"));

    /**
     * FastQuit: return to the menu while the world finishes saving (fastquit-v1.md). On by default since manual QA
     * (Q-FQ1, PO 2026-11-30); an explicit choice in the configuration, including off, always wins.
     */
    public static final OptimizationFeature FAST_QUIT = new OptimizationFeature("fast_quit",
            OptimizationFeature.Category.PERFORMANCE, true, List.of("fastquit"));

    public static final List<OptimizationFeature> ALL = List.of(FAST_IP_PING, FAST_QUIT);

    private OptimizationFeatures() {
    }

    /** The feature with {@code id}, or null when none is implemented under that id. */
    public static OptimizationFeature byId(String id) {
        for (OptimizationFeature feature : ALL) {
            if (feature.id().equals(id)) {
                return feature;
            }
        }
        return null;
    }
}
