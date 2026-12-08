package unified.optimizations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class StartupReportTest {
    @Test
    void reportsTheModuleConfigurationDirectory() {
        assertEquals("Unified: Optimizations initialized (no optimizations active). Configuration directory: "
                + Path.of("config", "unified_optimizations"), StartupReport.message(Path.of("config")));
        assertTrue(StartupReport.message(Path.of("config"), 2).contains("(2 optimizations active)"));
    }
}
