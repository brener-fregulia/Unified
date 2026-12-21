package unified.qol.core.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class MetricModeAndRegistryTest {
    @Test
    void modesFollowVanillaSemantics() {
        assertFalse(MetricMode.OFF.shows(false));
        assertFalse(MetricMode.OFF.shows(true));
        assertFalse(MetricMode.OVERLAY.shows(false));
        assertTrue(MetricMode.OVERLAY.shows(true));
        assertTrue(MetricMode.ALWAYS.shows(false));
        assertTrue(MetricMode.ALWAYS.shows(true));
    }

    @Test
    void idsRoundTripAndUnknownIsOff() {
        for (MetricMode mode : MetricMode.values()) {
            assertEquals(mode, MetricMode.of(mode.id()));
        }
        assertEquals(List.of("off", "overlay", "always"), MetricMode.IDS);
        assertEquals(MetricMode.OFF, MetricMode.of("sometimes"));
        assertEquals(MetricMode.OFF, MetricMode.of(null));
    }

    @Test
    void registryRejectsInvalidAndDuplicateIds() {
        assertThrows(IllegalArgumentException.class, () -> DebugMetrics.register(metric("Bad Id")));
        DebugMetrics.register(metric("test_metric_registry"));
        assertTrue(DebugMetrics.find("test_metric_registry").isPresent());
        assertThrows(IllegalArgumentException.class, () -> DebugMetrics.register(metric("test_metric_registry")));
    }

    private static DebugMetric metric(String id) {
        return new DebugMetric() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public String nameKey() {
                return "test." + id;
            }

            @Override
            public int defaultRgb() {
                return 0xFFFFFF;
            }

            @Override
            public List<String> lines() {
                return List.of();
            }
        };
    }
}
