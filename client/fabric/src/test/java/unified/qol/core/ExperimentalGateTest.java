package unified.qol.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.qol.core.config.ConfigurationService;

/** The global experimental gate (unified-settings-integration.md §23) as the QoL Core applies it. */
class ExperimentalGateTest {
    @TempDir
    Path dir;

    private final AtomicBoolean gate = new AtomicBoolean();
    private final AtomicInteger gateReads = new AtomicInteger();

    private CoreRuntime start(TestFeature... features) {
        var builder = FeatureRegistry.builder();
        for (TestFeature f : features) {
            builder.register(f);
        }
        FeatureRegistry registry = builder.build();
        return CoreRuntime.start(registry, new ConfigurationService(dir.resolve("config.json"), registry),
                modId -> false, Thread.currentThread(), () -> {
                    gateReads.incrementAndGet();
                    return gate.get();
                });
    }

    @Test
    void gateOffKeepsAnExperimentalFeatureFromRunningAndKeepsItsChoice() throws Exception {
        Files.writeString(dir.resolve("config.json"), """
                {"schemaVersion":1,"features":{"exp":{"enabled":true}}}""");
        var exp = TestFeature.live("exp").experimental();
        var stable = TestFeature.live("stable");
        var core = start(exp, stable);
        assertEquals(FeatureState.INACTIVE, core.lifecycle().state("exp"), "never enabled");
        assertTrue(exp.calls.isEmpty(), "enable() not even called");
        assertEquals(FeatureState.ACTIVE, core.lifecycle().state("stable"));
        assertTrue(core.choices().get("exp").enabled(), "the stored ON choice is preserved");
        assertTrue(core.experimentalLocked("exp"));
        assertFalse(core.experimentalLocked("stable"));
        assertTrue(Files.readString(dir.resolve("config.json")).contains("\"enabled\":true"), "file not rewritten");
    }

    @Test
    void gateOnFollowsEachChoiceAndNeverBulkEnables() throws Exception {
        Files.writeString(dir.resolve("config.json"), """
                {"schemaVersion":1,"features":{"off":{"enabled":false}}}""");
        var on = TestFeature.live("on").experimental();
        var off = TestFeature.live("off").experimental();
        var core = start(on, off);
        gate.set(true);
        core.refreshExperimentalGate();
        assertEquals(FeatureState.ACTIVE, core.lifecycle().state("on"), "default ON follows its choice");
        assertEquals(FeatureState.INACTIVE, core.lifecycle().state("off"), "explicit OFF stays OFF");
        gate.set(false);
        core.refreshExperimentalGate();
        assertEquals(FeatureState.INACTIVE, core.lifecycle().state("on"), "gate OFF stops it at once");
        assertTrue(core.choices().get("on").enabled(), "and keeps its choice");
    }

    @Test
    void aSaveWhileTheGateIsOffNeverStartsTheFeature() {
        var exp = TestFeature.live("exp").experimental();
        var stable = TestFeature.live("stable");
        var core = start(exp, stable);
        core.saveAndApply(Map.of("stable", core.choices().get("stable").withEnabled(false)));
        assertEquals(FeatureState.INACTIVE, core.lifecycle().state("exp"));
        assertEquals(FeatureState.INACTIVE, core.lifecycle().state("stable"));
    }

    @Test
    void theGateIsNotReadWithoutExperimentalFeatures() {
        start(TestFeature.live("stable"));
        assertEquals(0, gateReads.get(), "no preferences file read at startup");
    }
}
