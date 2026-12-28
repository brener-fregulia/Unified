package unified.serversettings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import unified.client.era.TextBoxes;
import unified.protocol.NamespacedId;
import unified.protocol.admin.AdminPayload;
import unified.protocol.admin.AdminStatus;
import unified.protocol.admin.AdminValue;
import unified.protocol.server.ConfigKey;
import unified.qol.core.era.EraControls;
import unified.settings.api.PanelArea;
import unified.settings.api.SettingsWorkspace;
import unified.settings.api.WorkspaceFeature;
import unified.settings.api.WorkspaceHost;
import unified.settings.api.WorkspaceSetting;
import unified.settings.ui.HomeList;

/**
 * The Unified Server module of the shared settings workspace (administration specification §7, SC9.3): an Overview
 * page (connection, versions, capabilities, and for administrators the checks and counters) and a Configuration page
 * built from the negotiated typed schema. Updates waits for UPD2.
 *
 * <p>Every server value is shown as client-translated text or as literal text (an unknown key or id is shown raw);
 * nothing from the server is ever interpreted as markup, a link or a command. Controls exist only for entries the
 * server marked {@code WRITABLE}; the server still checks every request.
 */
public final class ServerSettingsWorkspace implements SettingsWorkspace {
    public static final String MODULE_ID = "unified_server";
    public static final String OVERVIEW = "overview";
    public static final String CONFIGURATION = "configuration";
    static final String K = "unified_client.server.";
    private static final int WARNING = 0xFFFFC040;
    private static final int ERROR = 0xFFFF7070;
    private static final int OK = 0xFFB8D8B8;
    private static final int EDITED = 0xFF8FD0FF;

    private @Nullable WorkspaceHost host;
    private final Map<String, Double> scroll = new LinkedHashMap<>();
    private @Nullable HomeList list;
    private @Nullable String listPage;
    private @Nullable String focusedKey;
    private final Map<String, EditBox> fields = new LinkedHashMap<>();
    private final ServerAdminModel model;
    private boolean started;
    /** Whether one of this module's pages is on screen; only then does a model change rebuild the screen. */
    private boolean shown;

    public ServerSettingsWorkspace() {
        this.model = ServerSettingsRuntime.model();
    }

    /** The model behind the pages; for development game tests. */
    public ServerAdminModel model() {
        return model;
    }

    @Override
    public void attach(WorkspaceHost host) {
        this.host = host;
        ServerSettingsRuntime.attach(this::modelChanged);
    }

    @Override
    public List<WorkspaceFeature> features() {
        List<WorkspaceSetting> settings = new ArrayList<>();
        for (String key : ConfigKey.keys()) {
            String nameKey = K + "config." + key;
            settings.add(new WorkspaceSetting(key, nameKey, I18n.get(nameKey)));
        }
        return List.of(
                new WorkspaceFeature("server", K + "category.pages", OVERVIEW, K + "page.overview",
                        I18n.get(K + "page.overview"), I18n.get(K + "page.overview.description")),
                new WorkspaceFeature("server", K + "category.pages", CONFIGURATION, K + "page.configuration",
                        I18n.get(K + "page.configuration"), I18n.get(K + "page.configuration.description"),
                        settings));
    }

    /**
     * Called on every rebuild: only the first call of this screen session asks the companion for anything, so a
     * rebuild never causes traffic or another rebuild.
     */
    @Override
    public void opened() {
        if (!started) {
            started = true;
            ServerSettingsRuntime.open();
        }
    }

    @Override
    public boolean flagged(String featureId) {
        return CONFIGURATION.equals(featureId) && !model.invalidText().isEmpty();
    }

    @Override
    public boolean saveFailed() {
        return model.retryable();
    }

    @Override
    public void retrySave() {
        model.apply();
    }

    @Override
    public void undoChange() {
        model.discard();
    }

    @Override
    public void closed() {
        started = false;
        model.closed();
        ServerSettingsRuntime.detach();
    }

    @Override
    public void beforeRebuild() {
        shown = false;
        if (list != null && listPage != null) {
            scroll.put(listPage, list.scrollAmount());
        }
        focusedKey = null;
        fields.forEach((key, box) -> {
            if (box.isFocused()) {
                focusedKey = key;
            }
        });
    }

    private void modelChanged() {
        WorkspaceHost current = host;
        if (current != null && shown) {
            footer(current);
            current.requestRebuild();
        }
    }

    // ---- Panels ----

    @Override
    public void panel(String featureId, PanelArea area) {
        shown = true;
        Font font = area.getFont();
        int rowWidth = area.getWidth() - 18;
        List<HomeList.Row> rows = new ArrayList<>();
        fields.clear();
        if (CONFIGURATION.equals(featureId)) {
            configuration(font, rowWidth, rows);
        } else {
            overview(font, rowWidth, rows);
        }
        HomeList view = new HomeList(Minecraft.getInstance(), area.getWidth(), area.getHeight(), area.getY(),
                rowWidth);
        view.setX(area.getX());
        view.setRows(rows);
        view.setScrollAmount(scroll.getOrDefault(featureId, 0.0));
        area.add(view);
        list = view;
        listPage = featureId;
        if (focusedKey != null && fields.get(focusedKey) instanceof EditBox box) {
            area.getScreen().setFocused(box);
        }
    }

    /** The rows of the visible page; for development game tests. */
    public @Nullable HomeList list() {
        return list;
    }

    private void overview(Font font, int width, List<HomeList.Row> rows) {
        ServerAdminModel.Link link = model.link();
        heading(font, width, rows, Component.translatable(K + "page.overview"), 0);
        rows.add(text(font, width, Component.translatable(K + "state." + stateKey(link)),
                Component.translatable(K + "state." + stateKey(link) + ".hint")));
        if (link.state() == ServerAdminModel.State.MISMATCH) {
            rows.add(text(font, width, Component.translatable(K + "protocol.mismatch", link.mismatchMin(),
                    link.mismatchMax(), unified.protocol.ProtocolLimits.PROTOCOL_VERSION), null));
        }
        if (link.state() == ServerAdminModel.State.READY) {
            heading(font, width, rows, Component.translatable(K + "section.connection"), 4);
            rows.add(pair(font, width, K + "field.protocol", Component.literal(Integer.toString(link.protocol()))));
            if (link.limits() != null) {
                rows.add(pair(font, width, K + "field.limits", Component.translatable(K + "field.limits.value",
                        link.limits().requestsPerSecond(), link.limits().burst())));
            }
            List<Component> names = new ArrayList<>();
            for (NamespacedId grant : link.grants()) {
                names.add(label("capability", grant));
            }
            rows.add(pair(font, width, K + "field.capabilities", join(names)));
            AdminPayload.Info info = model.info();
            if (model.access() == ServerAdminModel.Access.NOT_OFFERED) {
                rows.add(text(font, width, Component.translatable(K + "older"), null));
            } else if (info != null) {
                heading(font, width, rows, Component.translatable(K + "section.version"), 4);
                rows.add(pair(font, width, K + "field.product", Component.literal(info.productVersion())));
                rows.add(pair(font, width, K + "field.platform", label("platform", info.platform())));
                rows.add(pair(font, width, K + "field.minecraft", Component.literal(info.minecraftVersion())));
                rows.add(pair(font, width, K + "field.protocols", Component.literal(info.protocolMin() == info.protocolMax()
                        ? Integer.toString(info.protocolMin()) : info.protocolMin() + "–" + info.protocolMax())));
            } else if (model.loading()) {
                rows.add(text(font, width, Component.translatable(K + "loading"), null));
            }
            rows.add(pair(font, width, K + "field.access",
                    Component.translatable(K + "access." + model.access().name().toLowerCase(java.util.Locale.ROOT))));
            diagnostics(font, width, rows);
            Button refresh = Button.builder(Component.translatable(K + "refresh"), b -> model.refresh())
                    .bounds(0, 0, 90, 20).build();
            refresh.active = link.admin() && !model.loading();
            rows.add(HomeList.row(font, width, List.of(new HomeList.Part(
                    Component.translatable(K + "refresh.hint"), HomeList.MUTED)), List.of(refresh), 4));
        }
    }

    private void diagnostics(Font font, int width, List<HomeList.Row> rows) {
        List<AdminPayload.Check> checks = model.checks();
        List<AdminPayload.Counter> counters = model.counters();
        if (checks == null && counters == null) {
            return;
        }
        heading(font, width, rows, Component.translatable(K + "section.diagnostics"), 4);
        if (checks != null) {
            for (AdminPayload.Check check : checks) {
                String result = switch (check.result()) {
                    case 0 -> "pass";
                    case 1 -> "warn";
                    default -> "fail";
                };
                int color = check.result() == 0 ? OK : check.result() == 1 ? WARNING : ERROR;
                rows.add(HomeList.row(font, width, List.of(new HomeList.Part(
                        Component.translatable(K + "check.result." + result, label("check", check.id())), color)),
                        List.of(), 0));
            }
        }
        if (counters != null) {
            for (AdminPayload.Counter counter : counters) {
                rows.add(pairText(font, width, label("counter", counter.id()),
                        Component.literal(Long.toString(counter.value()))));
            }
        }
    }

    private void configuration(Font font, int width, List<HomeList.Row> rows) {
        ServerAdminModel.Link link = model.link();
        heading(font, width, rows, Component.translatable(K + "page.configuration"), 0);
        Component unavailable = null;
        if (link.state() != ServerAdminModel.State.READY) {
            unavailable = Component.translatable(K + "state." + stateKey(link));
        } else {
            unavailable = switch (model.access()) {
                case NOT_OFFERED -> Component.translatable(K + "older");
                case NOTHING_TO_ADMINISTER -> Component.translatable(K + "configuration.integrated");
                case GUEST -> Component.translatable(K + "configuration.guest");
                case UNKNOWN -> Component.translatable(K + "loading");
                case READ, WRITE -> null;
            };
        }
        if (unavailable != null) {
            rows.add(text(font, width, unavailable, null));
            if (!model.drafts().isEmpty() || !model.invalidText().isEmpty()) {
                rows.add(text(font, width, Component.translatable(K + "drafts.kept",
                        model.drafts().size() + model.invalidText().size()).withColor(WARNING), null));
            }
            report(font, width, rows);
            return;
        }
        boolean write = model.access() == ServerAdminModel.Access.WRITE;
        int unsaved = model.drafts().size() + model.invalidText().size();
        List<AbstractWidget> actions = new ArrayList<>();
        if (write) {
            Button undo = Button.builder(Component.translatable(K + "undo"), b -> model.discard()).bounds(0, 0, 60, 20)
                    .tooltip(Tooltip.create(Component.translatable(K + "undo.hint"))).build();
            undo.active = unsaved > 0 && !model.busy();
            Button apply = Button.builder(Component.translatable(K + "apply", model.drafts().size()), b -> model.apply())
                    .bounds(0, 0, 80, 20).tooltip(Tooltip.create(Component.translatable(K + "apply.hint"))).build();
            apply.active = model.canApply();
            actions.add(undo);
            actions.add(apply);
        }
        Component status = model.busy() ? Component.translatable(K + "applying")
                : unsaved > 0 ? Component.translatable(K + "unsaved", unsaved).withColor(EDITED)
                : Component.translatable(write ? K + "configuration.write" : K + "configuration.read");
        rows.add(HomeList.row(font, width, List.of(
                new HomeList.Part(Component.translatable(K + "revision", model.revision()), HomeList.TEXT),
                new HomeList.Part(status, HomeList.MUTED)), actions, 0));
        report(font, width, rows);
        NamespacedId category = null;
        for (AdminPayload.Entry entry : model.entries()) {
            if (!entry.category().equals(category)) {
                category = entry.category();
                heading(font, width, rows, label("category", category), 4);
            }
            rows.add(entryRow(font, width, entry));
        }
        if (write) {
            Button reload = Button.builder(Component.translatable(K + "reload"), b -> model.reload())
                    .bounds(0, 0, 80, 20).tooltip(Tooltip.create(Component.translatable(K + "reload.hint"))).build();
            reload.active = !model.busy() && unsaved == 0;
            rows.add(HomeList.row(font, width, List.of(
                    new HomeList.Part(Component.translatable(K + "reload.title"), HomeList.TEXT),
                    new HomeList.Part(Component.translatable(K + "reload.hint"), HomeList.MUTED)), List.of(reload), 6));
        }
    }

    private HomeList.Row entryRow(Font font, int width, AdminPayload.Entry entry) {
        String key = entry.key();
        List<HomeList.Part> parts = new ArrayList<>();
        Component name = configLabel(key);
        boolean edited = model.drafts().containsKey(key) || model.invalidText().containsKey(key);
        parts.add(new HomeList.Part(edited ? Component.translatable(K + "edited", name) : name,
                edited ? EDITED : HomeList.TEXT));
        String descriptionKey = K + "config." + key + ".description";
        if (Language.getInstance().has(descriptionKey)) {
            parts.add(new HomeList.Part(Component.translatable(descriptionKey), HomeList.MUTED));
        }
        if (entry.value().type() == AdminValue.INT) {
            parts.add(new HomeList.Part(Component.translatable(K + "range", entry.min(), entry.max()), HomeList.MUTED));
        }
        if (entry.has(AdminPayload.SENSITIVE)) {
            // The client's own warning text: the server only sets a flag (§5.4).
            parts.add(new HomeList.Part(Component.translatable(K + "sensitive"), WARNING));
        }
        if (entry.has(AdminPayload.RESTART_PENDING)) {
            parts.add(new HomeList.Part(Component.translatable(K + "restart_pending"), WARNING));
        }
        AdminValue shown = model.shown(key);
        if ("enabled".equals(key) && shown instanceof AdminValue.Bool b && !b.value()
                && model.drafts().containsKey(key)) {
            parts.add(new HomeList.Part(Component.translatable(K + "configuration.enabled_off_warning"), WARNING));
        }
        if (model.invalidText().containsKey(key)) {
            parts.add(new HomeList.Part(Component.translatable(K + "invalid", entry.min(), entry.max()), ERROR));
        }
        List<AbstractWidget> widgets = new ArrayList<>();
        if (model.editable(key)) {
            widgets.add(control(font, entry, name));
        } else {
            parts.add(new HomeList.Part(Component.translatable(K + "value", valueText(entry, shown)), HomeList.TEXT));
        }
        return HomeList.row(font, width, parts, widgets, 0);
    }

    private AbstractWidget control(Font font, AdminPayload.Entry entry, Component name) {
        String key = entry.key();
        AdminValue shown = model.shown(key);
        boolean busy = model.busy();
        AbstractWidget widget = switch (entry.value().type()) {
            case AdminValue.BOOL -> CycleButton.onOffBuilder(shown instanceof AdminValue.Bool b && b.value())
                    .displayOnlyValue().create(0, 0, 50, 20, name,
                            (button, value) -> model.edit(key, new AdminValue.Bool(value)));
            case AdminValue.ENUM -> EraControls.<NamespacedId>cycle(id -> label("choice", id),
                            ((AdminValue.Choice) shown).value(),
                        entry.choices()).displayOnlyValue()
                    .create(0, 0, 90, 20, name, (button, value) -> model.edit(key, new AdminValue.Choice(value)));
            default -> {
                int digits = Math.max(String.valueOf(entry.min()).length(), String.valueOf(entry.max()).length());
                EditBox box = new EditBox(font, 0, 0, Math.max(44, font.width("0".repeat(digits)) + 14), 20, name);
                box.setMaxLength(11);
                String invalid = model.invalidText().get(key);
                box.setValue(invalid != null ? invalid : shown == null ? "" : shown.text());
                box.setTextColor(invalid != null ? ERROR : 0xFFE0E0E0);
                TextBoxes.onText(box, text -> {
                    model.editText(key, text);
                    boolean bad = model.invalidText().containsKey(key);
                    box.setTextColor(bad ? ERROR : 0xFFE0E0E0);
                    box.setTooltip(bad ? Tooltip.create(Component.translatable(K + "invalid", entry.min(),
                            entry.max())) : null);
                    if (host != null) {
                        footer(host);
                    }
                });
                fields.put(key, box);
                yield box;
            }
        };
        widget.active = !busy;
        return widget;
    }

    private void report(Font font, int width, List<HomeList.Row> rows) {
        ServerAdminModel.Report report = model.report();
        if (report == null) {
            return;
        }
        for (Component line : reportLines(report)) {
            int color = report.outcome() == ServerAdminModel.Outcome.SAVED ? OK
                    : report.outcome() == ServerAdminModel.Outcome.UNKNOWN ? WARNING : ERROR;
            rows.add(HomeList.row(font, width, List.of(new HomeList.Part(line, color)), List.of(), 2));
        }
    }

    /** The lines that describe an Apply or Reload result; also the footer's source. */
    List<Component> reportLines(ServerAdminModel.Report report) {
        List<Component> lines = new ArrayList<>();
        if (report.reload()) {
            lines.add(report.outcome() == ServerAdminModel.Outcome.SAVED
                    ? Component.translatable(K + "reload.done", model.revision())
                    : report.outcome() == ServerAdminModel.Outcome.UNKNOWN
                    ? Component.translatable(K + "result.unknown_reload")
                    : Component.translatable(K + "reload.failed", statusText(report.status(), report.detail())));
            return lines;
        }
        // Switching the companion off is told by its own sentence: "Saved: Companion enabled" would read backwards.
        boolean disabled = model.companionDisabledByThisClient() && report.saved().contains("enabled");
        List<String> listed = disabled ? report.saved().stream().filter(k -> !k.equals("enabled")).toList()
                : report.saved();
        if (!listed.isEmpty()) {
            lines.add(Component.translatable(K + "result.saved", keys(listed), model.revision()));
        }
        if (report.failedKey() != null) {
            if (report.outcome() == ServerAdminModel.Outcome.UNKNOWN) {
                lines.add(Component.translatable(K + (model.disableOutcomeUnknown()
                        ? "result.unknown_disable" : "result.unknown"), configLabel(report.failedKey())));
            } else {
                lines.add(Component.translatable(K + "result.failed", configLabel(report.failedKey()),
                        statusText(report.status(), report.detail())));
            }
        } else if (report.sessionLost()) {
            lines.add(Component.translatable(K + "result.session_lost"));
        }
        if (!report.unsent().isEmpty()) {
            lines.add(Component.translatable(K + "result.unsent", keys(report.unsent())));
        }
        if (report.outcome() == ServerAdminModel.Outcome.SAVED && model.companionDisabledByThisClient()) {
            lines.add(Component.translatable(K + "result.companion_off"));
        }
        return lines;
    }

    private void footer(WorkspaceHost host) {
        ServerAdminModel.Report report = model.report();
        if (model.busy()) {
            host.setMessage(Component.translatable(K + "applying"), false);
        } else if (report != null) {
            List<Component> lines = reportLines(report);
            host.setMessage(lines.isEmpty() ? Component.empty() : lines.getLast(),
                    report.outcome() != ServerAdminModel.Outcome.SAVED);
        } else if (!model.invalidText().isEmpty()) {
            host.setMessage(Component.translatable(K + "invalid.footer"), true);
        } else if (host.messageIsError()) {
            host.setMessage(Component.empty(), false);
        }
    }

    // ---- Text ----

    static String stateKey(ServerAdminModel.Link link) {
        return link.state().name().toLowerCase(java.util.Locale.ROOT)
                + (link.state() == ServerAdminModel.State.READY && link.integratedWorld() ? "_integrated" : "");
    }

    private Component statusText(@Nullable AdminStatus status, unified.protocol.admin.@Nullable AdminDetail detail) {
        if (status == null) {
            return Component.translatable(K + "status.no_answer");
        }
        String base = K + "status." + status.name().toLowerCase(java.util.Locale.ROOT);
        if (status == AdminStatus.INVALID && detail != null) {
            return Component.translatable(base + "." + detail.name().toLowerCase(java.util.Locale.ROOT));
        }
        return Component.translatable(base);
    }

    private Component keys(List<String> keys) {
        List<Component> names = new ArrayList<>();
        for (String key : keys) {
            names.add(configLabel(key));
        }
        return join(names);
    }

    /** A configuration key's translated label, or the raw key as literal text (§7.3). */
    static Component configLabel(String key) {
        String translation = K + "config." + key;
        return Language.getInstance().has(translation) ? Component.translatable(translation) : Component.literal(key);
    }

    /** {@code <kind>.<namespace>.<path>} translated, or the raw id as literal text. */
    static Component label(String kind, NamespacedId id) {
        String translation = K + kind + "." + id.namespace() + "." + id.path().replace('/', '.');
        return Language.getInstance().has(translation) ? Component.translatable(translation)
                : Component.literal(id.toString());
    }

    private static Component valueText(AdminPayload.Entry entry, @Nullable AdminValue value) {
        if (value instanceof AdminValue.Bool b) {
            return Component.translatable(b.value() ? "options.on" : "options.off");
        }
        if (value instanceof AdminValue.Choice c) {
            return label("choice", c.value());
        }
        return Component.literal(value == null ? "?" : value.text());
    }

    private static Component join(List<Component> parts) {
        if (parts.isEmpty()) {
            return Component.translatable(K + "none");
        }
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                out.append(", ");
            }
            out.append(parts.get(i));
        }
        return out;
    }

    private static void heading(Font font, int width, List<HomeList.Row> rows, Component text, int gap) {
        rows.add(HomeList.row(font, width, List.of(new HomeList.Part(text.copy().withStyle(ChatFormatting.BOLD),
                HomeList.HEADING)), List.of(), gap));
    }

    private static HomeList.Row text(Font font, int width, Component text, @Nullable Component hint) {
        List<HomeList.Part> parts = new ArrayList<>();
        parts.add(new HomeList.Part(text, HomeList.TEXT));
        if (hint != null) {
            parts.add(new HomeList.Part(hint, HomeList.MUTED));
        }
        return HomeList.row(font, width, parts, List.of(), 0);
    }

    private static HomeList.Row pair(Font font, int width, String labelKey, Component value) {
        return pairText(font, width, Component.translatable(labelKey), value);
    }

    private static HomeList.Row pairText(Font font, int width, Component label, Component value) {
        return HomeList.row(font, width, List.of(new HomeList.Part(
                Component.translatable(K + "pair", label, value), HomeList.TEXT)), List.of(), 0);
    }
}
