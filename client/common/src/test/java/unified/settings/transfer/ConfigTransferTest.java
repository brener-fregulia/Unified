package unified.settings.transfer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.settings.transfer.BundleException.Reason;
import unified.settings.transfer.ConfigTransfer.PartState;

/** Configuration bundles (unified-config-bundle-v1.md §6). */
class ConfigTransferTest {
    private static final ConfigPart SETTINGS = new ConfigPart("unified_settings", 1, "settings");
    private static final ConfigPart OPTIMIZATIONS = new ConfigPart("unified_optimizations", 1, "optimizations");
    private static final ConfigPart QOL = new ConfigPart("qol_unified", 2, "qol");
    private static final Set<String> ALL = Set.of("unified_settings", "unified_optimizations", "qol_unified");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-23T12:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path temp;

    private ConfigTransfer client(String name, String minecraft, String loader) {
        return new ConfigTransfer(temp.resolve(name), List.of(SETTINGS, OPTIMIZATIONS, QOL),
                new ConfigTransfer.Environment(minecraft + ".0", minecraft, loader), CLOCK);
    }

    private ConfigTransfer client(String name) {
        return client(name, "26.3", "fabric");
    }

    private void put(String client, ConfigPart part, String content) throws IOException {
        Path file = temp.resolve(client).resolve(part.entry());
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private String get(String client, ConfigPart part) throws IOException {
        return Files.readString(temp.resolve(client).resolve(part.entry()));
    }

    private List<String> tree(String client) throws IOException {
        Path root = temp.resolve(client);
        if (!Files.exists(root)) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).map(file -> root.relativize(file).toString()).sorted().toList();
        }
    }

    private static final String QOL_FILE = "{\"schemaVersion\": 2,  \"future\": [1, {\"a\": null}],\n \"features\": "
            + "{\"zoom\": {\"enabled\": true, \"settings\": {\"x\": 1.50}}, \"from_the_future\": {\"enabled\": true}}}";

    @Test
    void aRoundTripBetweenVersionsAndLoadersIsByteIdentical() throws IOException {
        ConfigTransfer from = client("a", "26.4", "neoforge");
        put("a", QOL, QOL_FILE);
        put("a", OPTIMIZATIONS, "{\"features\": {\"fast_quit\": {\"enabled\": true}}}"); // no schema: version 1
        put("a", SETTINGS, "{\"schemaVersion\": 1, \"opening_behavior\": \"last_feature\"}");
        Path bundle = from.export(Map.of("qol_unified.key.zoom", "key.keyboard.c")).file();
        assertEquals("unified-config-26.4-20261223-120000.unified.zip", bundle.getFileName().toString());
        assertEquals(List.of(bundle), from.bundles());

        ConfigTransfer to = client("b");
        ConfigTransfer.Preview preview = to.preview(bundle);
        assertEquals(new ConfigBundle.Origin("2026-12-23T12:00:00Z", "26.4.0", "26.4", "neoforge"),
                preview.bundle().origin());
        assertEquals(Set.of("zoom", "from_the_future"), preview.parts().get(2).features());
        assertEquals(List.of(), tree("b"), "a preview changes nothing");
        to.stage(preview, ALL, preview.bundle().keys(), Map.of());
        assertFalse(tree("b").contains("qol_unified/config.json"), "nothing is applied before the restart");

        ConfigTransfer.Applied applied = client("b").applyPending();
        assertTrue(applied.success());
        assertEquals(Map.of("qol_unified.key.zoom", "key.keyboard.c"), applied.keys());
        for (ConfigPart part : List.of(SETTINGS, OPTIMIZATIONS, QOL)) {
            assertEquals(get("a", part), get("b", part));
        }
        assertNull(client("b").applyPending(), "applied once");
        assertTrue(to.preview(bundle).parts().stream().allMatch(part -> part.state() == PartState.UNCHANGED));
    }

    @Test
    void aNewerSchemaIsExportedUnchangedAndRefusedForItsPartOnly() throws IOException {
        put("a", QOL, "{\"schemaVersion\": 3, \"features\": {}}");
        put("a", OPTIMIZATIONS, "{\"schemaVersion\": 1, \"features\": {\"fast_quit\": {\"enabled\": true}}}");
        Path bundle = client("a").export(Map.of()).file();
        put("b", QOL, QOL_FILE);
        ConfigTransfer to = client("b");
        ConfigTransfer.Preview preview = to.preview(bundle);
        assertArrayEquals(Files.readAllBytes(temp.resolve("a").resolve(QOL.entry())),
                preview.bundle().files().get(QOL.entry()));
        assertEquals(PartState.NEWER_SCHEMA, preview.parts().get(2).state());
        to.stage(preview, ALL, Map.of(), Map.of());
        assertTrue(client("b").applyPending().success());
        assertEquals(QOL_FILE, get("b", QOL));
        assertEquals(get("a", OPTIMIZATIONS), get("b", OPTIMIZATIONS));
    }

    @Test
    void anOlderSchemaIsLeftForItsOwnerToMigrate() throws IOException {
        String old = "{\"schemaVersion\": 1, \"features\": {\"food_hud\": {\"settings\": {\"debug_info\": false}}}}";
        put("a", QOL, old);
        ConfigTransfer to = client("b");
        ConfigTransfer.Preview preview = to.preview(client("a").export(Map.of()).file());
        assertTrue(preview.parts().get(2).olderSchema());
        to.stage(preview, Set.of("qol_unified"), Map.of(), Map.of());
        client("b").applyPending();
        assertEquals(old, get("b", QOL));
        assertEquals(List.of("qol_unified/config.json",
                "unified_settings/bundles/before-import-20261223-120000.unified.zip"), tree("b"), "only what was chosen");
    }

    @Test
    void theBackupRestoresTheEarlierSettings() throws IOException {
        put("a", QOL, "{\"schemaVersion\": 2, \"features\": {\"zoom\": {\"enabled\": false}}}");
        put("b", QOL, QOL_FILE);
        put("b", OPTIMIZATIONS, "not json");
        ConfigTransfer to = client("b");
        to.stage(to.preview(client("a").export(Map.of()).file()), ALL, Map.of(),
                Map.of("qol_unified.key.zoom", "key.keyboard.v"));
        ConfigTransfer.Applied applied = client("b").applyPending();
        assertEquals("before-import-20261223-120000.unified.zip", applied.backup());
        assertEquals("not json", Files.readString(
                to.folder().resolve("before-import-20261223-120000-unified_optimizations.json")));
        ConfigTransfer.Preview undo = to.preview(to.folder().resolve(applied.backup()));
        assertEquals(Map.of("qol_unified.key.zoom", "key.keyboard.v"), undo.bundle().keys());
        to.stage(undo, ALL, undo.bundle().keys(), Map.of());
        client("b").applyPending();
        assertEquals(QOL_FILE, get("b", QOL));
    }

    @Test
    void theUpdateSwitchIsNeverImported() throws IOException {
        put("a", SETTINGS, "{\"schemaVersion\": 1, \"update_checks\": true, \"update_channel\": \"alpha\","
                + " \"experimental_features_enabled\": true}");
        ConfigTransfer to = client("b");
        ConfigTransfer.Preview preview = to.preview(client("a").export(Map.of()).file());
        assertEquals(1, preview.parts().getFirst().values());
        assertTrue(preview.parts().getFirst().enablesExperimental());
        to.stage(preview, ALL, Map.of(), Map.of());
        client("b").applyPending();
        assertFalse(get("b", SETTINGS).contains("update_"));
        assertTrue(get("b", SETTINGS).contains("\"experimental_features_enabled\": true"));

        put("c", SETTINGS, "{\"schemaVersion\": 1, \"update_checks\": true}");
        put("d", SETTINGS, "{\"schemaVersion\": 1, \"opening_behavior\": \"home\"}");
        ConfigTransfer other = client("c");
        other.stage(other.preview(client("d").export(Map.of()).file()), ALL, Map.of(), Map.of());
        client("c").applyPending();
        assertTrue(get("c", SETTINGS).contains("\"update_checks\": true"), "nor turned off");
    }

    @Test
    void cancellingLeavesNoTrace() throws IOException {
        put("a", QOL, QOL_FILE);
        put("b", QOL, "{\"schemaVersion\": 2}");
        ConfigTransfer to = client("b");
        to.stage(to.preview(client("a").export(Map.of()).file()), ALL, Map.of(), Map.of());
        assertTrue(to.isPending());
        to.cancelPending();
        assertFalse(to.isPending());
        assertNull(client("b").applyPending());
        assertEquals(List.of("qol_unified/config.json"), tree("b"));
    }

    @Test
    void aFailureWhileApplyingRestoresEveryFile() throws IOException {
        put("a", SETTINGS, "{\"schemaVersion\": 1, \"opening_behavior\": \"last_feature\"}");
        put("a", QOL, QOL_FILE);
        String before = "{\"schemaVersion\": 1, \"opening_behavior\": \"home\"}";
        put("b", SETTINGS, before);
        ConfigTransfer to = client("b");
        to.stage(to.preview(client("a").export(Map.of()).file()), ALL, Map.of(), Map.of());
        Files.writeString(temp.resolve("b").resolve("qol_unified"), "a file where the folder belongs");
        ConfigTransfer.Applied applied = client("b").applyPending();
        assertFalse(applied.success());
        assertEquals(before, get("b", SETTINGS));
        assertFalse(Files.exists(temp.resolve("b").resolve(OPTIMIZATIONS.entry())), "the file it created is gone");
        assertFalse(to.isPending(), "it does not fail again at every start");
    }

    @Test
    void anInterruptedStartKeepsItsFirstBackup() throws IOException {
        put("a", QOL, QOL_FILE);
        put("b", QOL, "{\"schemaVersion\": 2}");
        ConfigTransfer to = client("b");
        to.stage(to.preview(client("a").export(Map.of()).file()), ALL, Map.of(), Map.of());
        // The game ended after the backup and the first replaced file.
        Files.writeString(temp.resolve("b/unified_settings/pending-import.json"), "{\"backup\": \"first.unified.zip\"}");
        put("b", QOL, QOL_FILE);
        ConfigTransfer.Applied applied = client("b").applyPending();
        assertTrue(applied.success());
        assertEquals("first.unified.zip", applied.backup(), "no backup of a half-imported configuration");
    }

    private record Item(String name, byte[] content) {
    }

    private byte[] validBundle() throws IOException {
        put("valid", QOL, QOL_FILE);
        return Files.readAllBytes(client("valid").export(Map.of("qol_unified.key.zoom", "key.keyboard.c")).file());
    }

    private static List<Item> items(byte[] zip) throws IOException {
        List<Item> items = new ArrayList<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                items.add(new Item(entry.getName(), in.readAllBytes()));
            }
        }
        return items;
    }

    private static byte[] zip(List<Item> items) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (Item item : items) {
                out.putNextEntry(new ZipEntry(item.name()));
                out.write(item.content());
            }
        }
        return bytes.toByteArray();
    }

    private void refused(Reason reason, byte[] bundle) throws IOException {
        Path file = temp.resolve("refused.unified.zip");
        Files.write(file, bundle);
        BundleException refusal = assertThrows(BundleException.class, () -> client("target").preview(file));
        assertEquals(reason, refusal.reason(), refusal.getMessage());
        assertEquals(List.of(), tree("target"));
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void malformedBundlesAreRefusedAsAWhole() throws IOException {
        byte[] valid = validBundle();
        List<Item> items = items(valid);
        String manifest = new String(items.getFirst().content(), StandardCharsets.UTF_8);
        refused(Reason.NOT_A_BUNDLE, new byte[0]);
        refused(Reason.NOT_A_BUNDLE, utf8("hello"));
        refused(Reason.NOT_A_BUNDLE, zip(items.subList(1, items.size())));
        refused(Reason.NOT_A_BUNDLE, zip(List.of(new Item("manifest.json", utf8("{}")))));
        for (String name : List.of("../options.txt", "/etc/passwd", "qol_unified/../../x", "qol_unified\\config.json",
                "unified_settings/config.json/", "servers.dat")) {
            List<Item> extra = new ArrayList<>(items);
            extra.add(new Item(name, utf8("{}")));
            refused(Reason.DAMAGED, zip(extra));
        }
        for (String change : List.of("\"formatVersion\": 1>\"formatVersion\": 0", "\"formatVersion\": 1>\"x\": 1",
                "\"schemaVersion\": 2>\"schemaVersion\": 1", "\"size\": >\"size\": 1",
                "\"sha256\": \">\"sha256\": \"0", "\"files\">\"none\"", "{>{{")) {
            String[] parts = change.split(">");
            List<Item> changed = new ArrayList<>(items);
            changed.set(0, new Item("manifest.json", utf8(manifest.replaceFirst(
                    java.util.regex.Pattern.quote(parts[0]), java.util.regex.Matcher.quoteReplacement(parts[1])))));
            refused(change.startsWith("{") ? Reason.NOT_A_BUNDLE : Reason.DAMAGED, zip(changed));
        }
        refused(Reason.NEWER_FORMAT, zip(replaceFirst(items, manifest.replace("\"formatVersion\": 1",
                "\"formatVersion\": 2"))));
        refused(Reason.DAMAGED, zip(items.subList(0, items.size() - 1))); // listed, but not there
        refused(Reason.DAMAGED, java.util.Arrays.copyOf(valid, valid.length / 2));
    }

    private static List<Item> replaceFirst(List<Item> items, String manifest) {
        List<Item> changed = new ArrayList<>(items);
        changed.set(0, new Item("manifest.json", utf8(manifest)));
        return changed;
    }

    @Test
    void duplicateEntriesAreRefused() throws IOException {
        List<Item> items = new ArrayList<>(items(validBundle()));
        items.add(new Item("qol_unifiex/config.json", utf8("{}")));
        String raw = new String(zip(items), StandardCharsets.ISO_8859_1);
        refused(Reason.DAMAGED, raw.replace("qol_unifiex", "qol_unified").getBytes(StandardCharsets.ISO_8859_1));
    }

    @Test
    void oversizedBundlesAreRefusedWhileDecompressing() throws IOException {
        refused(Reason.TOO_LARGE, new byte[ConfigBundle.MAX_ARCHIVE + 1]);
        List<Item> items = new ArrayList<>(items(validBundle()));
        items.set(1, new Item(items.get(1).name(), new byte[64 * 1024 * 1024]));
        refused(Reason.TOO_LARGE, zip(items));
    }

    @Test
    void aLinkIsNotABundle() throws IOException {
        Path real = temp.resolve("real.zip");
        Files.write(real, validBundle());
        Path link = Files.createSymbolicLink(temp.resolve("link.unified.zip"), real);
        assertThrows(BundleException.class, () -> client("target").preview(link));
    }

    @Test
    void anExportNeverReplacesAFileAndNamesAnUnreadablePart() throws IOException {
        put("a", QOL, "{broken");
        ConfigTransfer from = client("a");
        ConfigTransfer.Export first = from.export(Map.of());
        assertEquals(List.of(QOL), first.unreadable());
        assertEquals(PartState.NOT_INCLUDED, client("b").preview(first.file()).parts().get(2).state());
        assertEquals("unified-config-26.3-20261223-120000-2.unified.zip",
                from.export(Map.of()).file().getFileName().toString());
    }
}
