package unified.settings.ui;

import com.mojang.blaze3d.Blaze3D;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.era.ClientEra;
import unified.qol.core.era.EraControls;
import unified.settings.transfer.BundleException;
import unified.settings.transfer.ConfigBundle;
import unified.settings.transfer.ConfigPart;
import unified.settings.transfer.ConfigTransfer;
import unified.settings.transfer.ConfigTransfer.PartPreview;
import unified.settings.transfer.ConfigTransfer.PartState;
import unified.settings.transfer.ConfigTransfers;

/**
 * Import and export of Unified's settings, opened from Home (docs/specifications/unified-config-bundle-v1.md): the
 * bundles in Unified's folder, then a preview of the chosen one. A confirmed import waits for the next start; nothing
 * on this screen changes a running component.
 */
public final class ConfigTransferScreen extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_settings");
    private static final String KEYS = "keys";
    private static final int TOP = 30;
    private static final int FOOTER = 34;
    private static final int LIST_MAX = 420;
    private static final int BUTTON = 100;
    private static final int GREEN = 0xFF7FE07F;
    private static final int WARNING = 0xFFFFB84D;
    private static final int ERROR = 0xFFFF6B6B;

    private final Screen parent;
    private final List<HomeList.Part> notes = new ArrayList<>();
    private @Nullable Path chosen;
    private ConfigTransfer.@Nullable Preview preview;
    private final Set<String> selected = new HashSet<>();
    private @Nullable HomeList list;
    private double scroll;
    private boolean rebuildRequested;

    public ConfigTransferScreen(Screen parent) {
        super(Component.translatable(WorkspaceKeys.TRANSFER));
        this.parent = parent;
    }

    /** The rows on display; for development game tests. */
    public @Nullable HomeList list() {
        return list;
    }

    @Override
    protected void init() {
        HomeList old = list;
        if (old != null) {
            scroll = old.scrollAmount();
        }
        StringWidget heading = new StringWidget(title, font);
        heading.setPosition((width - heading.getWidth()) / 2, 11);
        addRenderableWidget(heading);
        int listWidth = Math.min(LIST_MAX, width - 12);
        int rowWidth = listWidth - 20;
        List<HomeList.Row> rows = new ArrayList<>();
        if (!notes.isEmpty()) {
            rows.add(HomeList.row(font, rowWidth, notes, List.of(), 0));
        }
        ConfigTransfer.Preview shown = preview;
        if (shown == null) {
            overview(rows, rowWidth);
        } else {
            preview(rows, rowWidth, shown);
        }
        HomeList next = new HomeList(minecraft, listWidth, height - TOP - FOOTER, TOP, rowWidth);
        next.setX((width - listWidth) / 2);
        next.setRows(rows);
        next.setScrollAmount(scroll);
        addRenderableWidget(next);
        list = next;
        int y = height - 27;
        if (shown == null) {
            addRenderableWidget(button(WorkspaceKeys.TRANSFER_DONE, 150, this::onClose, (width - 150) / 2, y));
        } else {
            Button apply = button(WorkspaceKeys.TRANSFER_IMPORT, 150, () -> stage(shown), width / 2 - 154, y);
            apply.active = !selected.isEmpty();
            addRenderableWidget(apply);
            addRenderableWidget(button(WorkspaceKeys.TRANSFER_BACK, 150, () -> show(null, null), width / 2 + 4, y));
        }
    }

    private static Button button(String key, int width, Runnable action, int x, int y) {
        return Button.builder(Component.translatable(key), button -> action.run()).bounds(x, y, width, 20).build();
    }

    private static Button rowButton(String key, Runnable action) {
        return button(key, BUTTON, action, 0, 0);
    }

    private static HomeList.Part part(int color, String key, Object... args) {
        return new HomeList.Part(Component.translatable(key, args), color);
    }

    private void heading(List<HomeList.Row> rows, int rowWidth, String key) {
        rows.add(HomeList.row(font, rowWidth, List.of(part(HomeList.HEADING, key)), List.of(), 4));
    }

    private void overview(List<HomeList.Row> rows, int rowWidth) {
        ConfigTransfer transfer = ConfigTransfers.transfer();
        if (transfer.isPending()) {
            rows.add(HomeList.row(font, rowWidth, List.of(
                    part(HomeList.HEADING, WorkspaceKeys.TRANSFER_PENDING),
                    part(HomeList.MUTED, WorkspaceKeys.TRANSFER_PENDING_HINT)),
                    List.of(rowButton(WorkspaceKeys.TRANSFER_CANCEL, this::cancel)), 0));
        }
        ConfigTransfer.Applied applied = ConfigTransfers.applied();
        if (applied != null) {
            rows.add(HomeList.row(font, rowWidth, applied.success()
                    ? List.of(part(GREEN, WorkspaceKeys.TRANSFER_APPLIED),
                            part(HomeList.MUTED, WorkspaceKeys.TRANSFER_UNDO, applied.backup()))
                    : List.of(part(ERROR, WorkspaceKeys.TRANSFER_FAILED)), List.of(), 0));
        }
        heading(rows, rowWidth, WorkspaceKeys.TRANSFER_EXPORT);
        rows.add(HomeList.row(font, rowWidth, List.of(part(HomeList.TEXT, WorkspaceKeys.TRANSFER_EXPORT_HINT)),
                List.of(rowButton(WorkspaceKeys.TRANSFER_EXPORT_NOW, this::export)), 0));
        heading(rows, rowWidth, WorkspaceKeys.TRANSFER_IMPORT_FROM);
        rows.add(HomeList.row(font, rowWidth, List.of(part(HomeList.MUTED, WorkspaceKeys.TRANSFER_IMPORT_HINT)),
                List.of(rowButton(WorkspaceKeys.TRANSFER_FOLDER, this::openFolder)), 0));
        List<Path> bundles = transfer.bundles();
        for (Path file : bundles) {
            Button open = rowButton(WorkspaceKeys.TRANSFER_PREVIEW, () -> open(file));
            String name = file.getFileName().toString();
            rows.add(HomeList.row(font, rowWidth, List.of(new HomeList.Part(Component.literal(
                    name.substring(0, name.length() - ConfigTransfer.SUFFIX.length())), HomeList.TEXT)),
                    List.of(open), 0));
        }
        if (bundles.isEmpty()) {
            rows.add(HomeList.row(font, rowWidth, List.of(part(HomeList.MUTED, WorkspaceKeys.TRANSFER_EMPTY)),
                    List.of(), 0));
        }
    }

    private void preview(List<HomeList.Row> rows, int rowWidth, ConfigTransfer.Preview shown) {
        ConfigBundle.Origin origin = shown.bundle().origin();
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(Component.literal(String.valueOf(chosen == null ? "" : chosen.getFileName())),
                        HomeList.HEADING),
                part(HomeList.MUTED, WorkspaceKeys.TRANSFER_ORIGIN, origin.client(), origin.minecraft(),
                        origin.loader(), origin.created().replace('T', ' ').replace("Z", " UTC")),
                part(HomeList.MUTED, WorkspaceKeys.TRANSFER_REPLACES)), List.of(), 0));
        for (PartPreview part : shown.parts()) {
            List<HomeList.Part> texts = new ArrayList<>();
            texts.add(new HomeList.Part(name(part.part()), HomeList.TEXT));
            texts.add(part(part.state() == PartState.NEWER_SCHEMA ? WARNING : HomeList.MUTED,
                    WorkspaceKeys.transferState(part.state().name().toLowerCase(Locale.ROOT)), part.values()));
            features(part, texts);
            if (part.olderSchema()) {
                texts.add(part(HomeList.MUTED, WorkspaceKeys.TRANSFER_OLDER));
            }
            if (part.enablesExperimental()) {
                texts.add(part(WARNING, WorkspaceKeys.TRANSFER_EXPERIMENTAL));
            }
            rows.add(HomeList.row(font, rowWidth, texts, part.state() == PartState.CHANGED
                    ? List.of(toggle(part.part().id(), name(part.part()))) : List.of(), 2));
        }
        ConfigTransfers.KeyPreview keys = ConfigTransfers.preview(minecraft, shown.bundle().keys());
        List<HomeList.Part> texts = new ArrayList<>();
        texts.add(part(HomeList.TEXT, WorkspaceKeys.TRANSFER_KEYS));
        PartState state = shown.bundle().keys().isEmpty() ? PartState.NOT_INCLUDED
                : keys.changes() == 0 ? PartState.UNCHANGED : PartState.CHANGED;
        texts.add(part(HomeList.MUTED, WorkspaceKeys.transferState(state.name().toLowerCase(Locale.ROOT)),
                keys.changes()));
        if (keys.skipped() > 0) {
            texts.add(part(WARNING, WorkspaceKeys.TRANSFER_KEYS_SKIPPED, keys.skipped()));
        }
        if (keys.changes() > 0 && !keys.inUse().isEmpty()) {
            texts.add(part(WARNING, WorkspaceKeys.TRANSFER_KEYS_IN_USE, join(keys.inUse().stream()
                    .map(name -> (Component) Component.translatable(name)).toList())));
        }
        rows.add(HomeList.row(font, rowWidth, texts, state == PartState.CHANGED
                ? List.of(toggle(KEYS, Component.translatable(WorkspaceKeys.TRANSFER_KEYS))) : List.of(), 2));
    }

    private static Component name(ConfigPart part) {
        return Component.translatable(part.nameKey());
    }

    /** The features an import changes, by name; ids this client does not know are only counted. */
    private static void features(PartPreview part, List<HomeList.Part> texts) {
        List<Component> known = new ArrayList<>();
        int unknown = 0;
        for (String id : part.features()) {
            String key = part.part().id() + ".feature." + id + ".name";
            if (Language.getInstance().has(key)) {
                known.add(Component.translatable(key));
            } else {
                unknown++;
            }
        }
        if (!known.isEmpty()) {
            texts.add(part(HomeList.MUTED, WorkspaceKeys.TRANSFER_FEATURES, join(known)));
        }
        if (unknown > 0) {
            texts.add(part(WARNING, WorkspaceKeys.TRANSFER_UNKNOWN, unknown));
        }
    }

    private static Component join(List<Component> names) {
        var text = Component.empty();
        for (int i = 0; i < names.size(); i++) {
            text.append(i == 0 ? "" : ", ").append(names.get(i));
        }
        return text;
    }

    private AbstractWidget toggle(String id, Component name) {
        return EraControls.cycle((Boolean on) -> Component.translatable(on
                        ? WorkspaceKeys.TRANSFER_INCLUDE : WorkspaceKeys.TRANSFER_LEAVE_OUT), selected.contains(id),
                        List.of(true, false)).displayOnlyValue()
                .create(0, 0, BUTTON, 20, name, (button, value) -> {
                    if (value) {
                        selected.add(id);
                    } else {
                        selected.remove(id);
                    }
                    rebuildRequested = true; // the Import button follows
                });
    }

    private void note(int color, String key, Object... args) {
        notes.add(part(color, key, args));
    }

    /** Shows a preview, or the overview for null; the notes of the last action are kept only by their caller. */
    private void show(@Nullable Path file, ConfigTransfer.@Nullable Preview next) {
        notes.clear();
        chosen = file;
        preview = next;
        selected.clear();
        if (next != null) {
            next.parts().stream().filter(part -> part.state() == PartState.CHANGED)
                    .forEach(part -> selected.add(part.part().id()));
            if (ConfigTransfers.preview(minecraft, next.bundle().keys()).changes() > 0) {
                selected.add(KEYS);
            }
        }
        list = null;
        scroll = 0;
        rebuildRequested = true;
    }

    private void open(Path file) {
        try {
            show(file, ConfigTransfers.transfer().preview(file));
        } catch (BundleException e) {
            LOGGER.warn("Unified Settings refused a configuration bundle: {}", e.getMessage());
            show(null, null);
            note(ERROR, WorkspaceKeys.transferRefused(e.reason().name().toLowerCase(Locale.ROOT)));
        } catch (IOException e) {
            LOGGER.warn("Unified Settings could not read a configuration bundle", e);
            show(null, null);
            note(ERROR, WorkspaceKeys.TRANSFER_READ_FAILED);
        }
    }

    private void export() {
        show(null, null);
        try {
            ConfigTransfer.Export export = ConfigTransfers.export();
            note(GREEN, WorkspaceKeys.TRANSFER_EXPORTED, export.file().getFileName().toString());
            if (!export.unreadable().isEmpty()) {
                note(WARNING, WorkspaceKeys.TRANSFER_UNREADABLE, join(export.unreadable().stream()
                        .map(ConfigTransferScreen::name).toList()));
            }
        } catch (IOException e) {
            LOGGER.warn("Unified Settings could not export the configuration", e);
            note(ERROR, WorkspaceKeys.TRANSFER_EXPORT_FAILED);
        }
    }

    private void stage(ConfigTransfer.Preview shown) {
        try {
            Map<String, String> keys = selected.contains(KEYS)
                    ? ConfigTransfers.preview(minecraft, shown.bundle().keys()).usable() : Map.of();
            ConfigTransfers.transfer().stage(shown, Set.copyOf(selected), keys, ConfigTransfers.currentKeys());
            show(null, null);
        } catch (IOException e) {
            LOGGER.warn("Unified Settings could not store the import", e);
            show(null, null);
            note(ERROR, WorkspaceKeys.TRANSFER_STAGE_FAILED);
        }
    }

    private void cancel() {
        show(null, null);
        try {
            ConfigTransfers.transfer().cancelPending();
            note(HomeList.TEXT, WorkspaceKeys.TRANSFER_CANCELLED);
        } catch (IOException e) {
            LOGGER.warn("Unified Settings could not cancel the import", e);
            note(ERROR, WorkspaceKeys.TRANSFER_STAGE_FAILED);
        }
    }

    private void openFolder() {
        try {
            Path folder = ConfigTransfers.transfer().folder();
            Files.createDirectories(folder);
            ClientEra.openPath(folder);
        } catch (IOException e) {
            LOGGER.warn("Unified Settings could not create the bundles folder", e);
        }
    }

    /** One bundle dropped on the window is previewed where it is. */
    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.size() == 1) {
            open(files.getFirst());
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (rebuildRequested) {
            rebuildRequested = false;
            rebuildWidgets();
        }
    }

    @Override
    public void onClose() {
        ClientEra.open(minecraft, parent);
    }
}
