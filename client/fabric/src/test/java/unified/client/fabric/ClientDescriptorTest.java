package unified.client.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The one Fabric descriptor of Unified Client (R1): identity, entry point, Mixins, dependencies, legacy guard. */
class ClientDescriptorTest {
    private static JsonObject json(String resource) throws Exception {
        try (InputStream in = ClientDescriptorTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, resource);
            return new Gson().fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8), JsonObject.class);
        }
    }

    @Test
    void oneClientIdentity() throws Exception {
        JsonObject mod = json("/fabric.mod.json");
        assertEquals("unified_client", mod.get("id").getAsString());
        assertEquals("Unified", mod.get("name").getAsString());
        assertEquals("client", mod.get("environment").getAsString());
        assertFalse(mod.get("version").getAsString().contains("$"), "the build expands the client version");
    }

    @Test
    void oneEntryPointAndNoProviderDiscovery() throws Exception {
        JsonObject mod = json("/fabric.mod.json");
        JsonObject entrypoints = mod.getAsJsonObject("entrypoints");
        // FR1.1: plus the optional modmenu entry point, which only Mod Menu reads; still no unified-settings one.
        // RV3: plus the optional recipe viewer entry points, which only JEI and REI read.
        // MV2.3: 26.1 and 26.1.1 have no JEI with the search API the plugin implements, so it is not registered there.
        // Neither has any release from 1.21.2 to 1.21.10 with the search API that Unified Search uses, nor one that loads on 1.21.
        boolean jei = !List.of("26.1", "26.1.1", "1.21", "1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10")
                .contains(mod.getAsJsonObject("depends").get("minecraft").getAsString());
        // RV4: the last releases with an official EMI.
        boolean emi = List.of("1.21", "1.21.1").contains(mod.getAsJsonObject("depends").get("minecraft").getAsString());
        var expected = new java.util.ArrayList<>(List.of("client", "modmenu"));
        if (jei) expected.add("jei_mod_plugin");
        if (emi) expected.add("emi");
        expected.add("rei_client");
        assertEquals(expected, List.copyOf(entrypoints.keySet()), "no unified-settings entry point");
        assertEquals(1, entrypoints.getAsJsonArray("client").size());
        assertEquals(UnifiedClientFabric.class.getName(), entrypoints.getAsJsonArray("client").get(0).getAsString());
        assertEquals(List.of("unified.client.fabric.UnifiedModMenu"), entrypoints.getAsJsonArray("modmenu").asList()
                .stream().map(e -> e.getAsString()).toList());
    }

    /** FR1.1, RV3: Mod Menu and the recipe viewers are optional; no relationship of any kind names them. */
    @Test
    void optionalModsAreNeverADependency() throws Exception {
        JsonObject mod = json("/fabric.mod.json");
        for (String relation : List.of("depends", "recommends", "suggests", "conflicts", "breaks")) {
            JsonObject entries = mod.getAsJsonObject(relation);
            for (String optional : List.of("modmenu", "jei", "roughlyenoughitems", "emi")) {
                assertFalse(entries != null && entries.has(optional), relation + " names " + optional);
            }
        }
    }

    @Test
    void bothComponentMixinConfigurationsOnce() throws Exception {
        List<String> mixins = json("/fabric.mod.json").getAsJsonArray("mixins").asList().stream()
                .map(e -> e.getAsString()).toList();
        assertEquals(List.of("qol_unified.mixins.json", "unified_optimizations.mixins.json"), mixins);
        for (String config : mixins) {
            assertTrue(json("/" + config).get("required").getAsBoolean(), config);
        }
    }

    @Test
    void dependenciesHaveNoNestedSettingsMod() throws Exception {
        JsonObject depends = json("/fabric.mod.json").getAsJsonObject("depends");
        // R2.4: Fabric Language Kotlin is no longer required (and never declared as a conflict); Fabric API still is.
        assertEquals(List.of("fabricloader", "minecraft", "java", "fabric-api"), List.copyOf(depends.keySet()));
        depends.keySet().forEach(id -> assertFalse(depends.get(id).getAsString().contains("$"), id));
        JsonObject descriptor = json("/fabric.mod.json");
        for (String section : List.of("recommends", "suggests", "conflicts", "breaks")) {
            assertFalse(descriptor.has(section) && descriptor.getAsJsonObject(section).has("fabric-language-kotlin"),
                    "fabric-language-kotlin in " + section);
        }
        assertFalse(json("/fabric.mod.json").has("jars"), "nothing nested in the sources; Loom adds the protocol");
    }

    @Test
    void legacyArtifactsBreakTheClient() throws Exception {
        JsonObject breaks = json("/fabric.mod.json").getAsJsonObject("breaks");
        assertEquals(List.of("qol_unified", "unified_optimizations", "unified_settings"), List.copyOf(breaks.keySet()));
        breaks.keySet().forEach(id -> assertEquals("*", breaks.get(id).getAsString(), id));
    }
}
