package unified.server.runtimetest;

import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.contents.TranslatableContents;
import unified.client.era.ClientEra;
import unified.protocol.admin.AdminPayload;
import unified.protocol.admin.AdminStatus;
import unified.protocol.admin.AdminValue;
import unified.serversettings.ServerAdminModel;
import unified.serversettings.ServerAdminModel.Access;
import unified.serversettings.ServerAdminModel.Outcome;
import unified.serversettings.ServerAdminModel.State;
import unified.serversettings.ServerSettingsWorkspace;
import unified.settings.ui.UnifiedSettingsScreen;

/**
 * SC9.3 over a real connection: the Unified Server module of Unified Settings (administration spec §7) opened on a
 * real server. The screen is the real one; edits go through the page's model API (the same calls its controls make),
 * then the real Protocol V1 requests reach the companion, whose answers drive what the page shows. Each step takes a
 * screenshot named {@code sc93-<where>-<step>}.
 */
final class ServerSettingsUiScenario {
    private static final String K = "unified_client.server.";
    private static final int WAIT = 200;

    private ServerSettingsUiScenario() {
    }

    /** A player without the admin permissions: version information only, no configuration values. */
    static void guest(ClientGameTestContext ctx, String where) {
        open(ctx, ServerSettingsWorkspace.OVERVIEW);
        waitFor(ctx, m -> m.link().state() == State.READY && m.info() != null && m.access() == Access.GUEST,
                where + ": guest overview");
        check(ctx.computeOnClient(mc -> shows(mc, K + "state.ready") && shows(mc, K + "section.version")
                && !model(mc).info().productVersion().isEmpty() && !shows(mc, K + "section.diagnostics")),
                where + ": public version information, no diagnostics");
        ctx.takeScreenshot("sc93-" + where + "-guest-overview");
        select(ctx, ServerSettingsWorkspace.CONFIGURATION);
        check(ctx.computeOnClient(mc -> shows(mc, K + "configuration.guest")) && model(ctx).entries().isEmpty(),
                where + ": guest configuration: no values");
        ctx.takeScreenshot("sc93-" + where + "-guest-configuration");
        close(ctx);
    }

    /**
     * An operator (level 4) on Unified Server Fabric: values, diagnostics, invalid input, a saved edit, a revision
     * conflict, a partial apply, reload, draft preservation across module switches and revocation while open.
     */
    static void operator(ClientGameTestContext ctx, Consumer<String> command, Function<String, String> config,
            Consumer<String> console, String player, String where) {
        command.accept("op " + player);
        ctx.waitTicks(20);
        open(ctx, ServerSettingsWorkspace.OVERVIEW);
        waitFor(ctx, m -> m.access() == Access.WRITE && m.counters() != null && m.checks() != null,
                where + ": operator diagnostics");
        check(ctx.computeOnClient(mc -> shows(mc, K + "section.diagnostics")), where + ": diagnostics shown");
        ctx.takeScreenshot("sc93-" + where + "-operator-overview");

        select(ctx, ServerSettingsWorkspace.CONFIGURATION);
        waitFor(ctx, m -> !m.loading() && m.entry("limits.burst") != null && m.editable("limits.burst"),
                where + ": schema loaded, editable");
        ctx.takeScreenshot("sc93-" + where + "-operator-configuration");
        // SENSITIVE over the real connection: the registry marks providers.shulker_summary only, the schema carries
        // the flag, and the page shows the client's own warning (SC9.3.1).
        check(ctx.computeOnClient(mc -> model(mc).entries().stream().filter(e -> e.has(AdminPayload.SENSITIVE))
                .map(AdminPayload.Entry::key).toList()).equals(List.of("providers.shulker_summary")),
                where + ": exactly providers.shulker_summary is SENSITIVE");
        check(ctx.computeOnClient(mc -> shows(mc, K + "sensitive")), where + ": the sensitive warning is shown");
        ctx.runOnClient(mc -> {
            var list = ((ServerSettingsWorkspace) screen(mc).workspace(ServerSettingsWorkspace.MODULE_ID)).list();
            int index = 0;
            for (var row : list.children()) {
                if (row.texts().stream().anyMatch(c -> c.getContents() instanceof TranslatableContents t
                        && t.getKey().equals(K + "sensitive"))) {
                    break;
                }
                index++;
            }
            double y = 0;
            for (int i = 0; i < index - 1; i++) {
                y += list.children().get(i).getHeight();
            }
            list.setScrollAmount(y);
        });
        ctx.waitTicks(3);
        ctx.takeScreenshot("sc93-" + where + "-sensitive");

        // Invalid input is caught before submitting: nothing is sent and Apply stays off.
        String burst = config.apply("limits.burst");
        long revision = model(ctx).revision();
        onModel(ctx, m -> m.editText("limits.burst", "abc"));
        check(ctx.computeOnClient(mc -> model(mc).invalidText().containsKey("limits.burst") && !model(mc).canApply()),
                where + ": invalid text blocks Apply");
        onModel(ctx, m -> m.editText("limits.burst", "999999"));
        check(ctx.computeOnClient(mc -> model(mc).invalidText().containsKey("limits.burst")),
                where + ": out of range is caught locally");
        ctx.takeScreenshot("sc93-" + where + "-invalid");
        check(config.apply("limits.burst").equals(burst) && model(ctx).revision() == revision,
                where + ": nothing sent for invalid input");

        // A boolean and a numeric edit, saved one after the other.
        boolean summary = config.apply("providers.shulker_summary").equals("true");
        String next = Integer.toString(Integer.parseInt(burst) == 6 ? 5 : 6);
        onModel(ctx, m -> {
            m.editText("limits.burst", next);
            m.edit("providers.shulker_summary", new AdminValue.Bool(!summary));
        });
        check(ctx.computeOnClient(mc -> model(mc).canApply()), where + ": Apply offered");
        finish(ctx, ServerAdminModel::apply, where + ": apply finished");
        check(model(ctx).report().outcome() == Outcome.SAVED && model(ctx).drafts().isEmpty(),
                where + ": both saved " + model(ctx).report());
        check(config.apply("limits.burst").equals(next)
                && config.apply("providers.shulker_summary").equals(Boolean.toString(!summary)),
                where + ": the server has the new values");
        check(model(ctx).revision() >= revision + 2, where + ": revision moved by the confirmed writes");
        ctx.takeScreenshot("sc93-" + where + "-saved");

        editable(ctx, where);
        // Revision conflict: the console changes the configuration while this client holds an older revision.
        onModel(ctx, m -> m.editText("limits.burst", burst));
        // A key the WELCOME does not advertise: no renegotiation, so the page still holds the older revision.
        boolean logRejections = config.apply("diagnostics.log_rejections").equals("true");
        console.accept("unified config set diagnostics.log_rejections " + !logRejections);
        finish(ctx, ServerAdminModel::apply, where + ": conflict apply finished");
        ServerAdminModel.Report conflict = model(ctx).report();
        check(conflict.outcome() == Outcome.NOT_SAVED && conflict.status() == AdminStatus.CONFLICT
                && model(ctx).drafts().containsKey("limits.burst"), where + ": CONFLICT keeps the draft " + conflict);
        ctx.takeScreenshot("sc93-" + where + "-conflict");
        check(config.apply("limits.burst").equals(next), where + ": nothing overwritten after the conflict");
        onModel(ctx, ServerAdminModel::discard);
        check(model(ctx).drafts().isEmpty(), where + ": Undo discards the unsaved edit");
        console.accept("unified config set diagnostics.log_rejections " + logRejections);
        waitFor(ctx, m -> !m.loading(), where + ": schema refreshed after the conflict");

        editable(ctx, where);
        // Partial success: the first value is saved, then the console moves the revision before the second.
        onModel(ctx, m -> {
            m.editText("limits.burst", burst);
            m.edit("providers.shulker_summary", new AdminValue.Bool(summary));
        });
        Object previous = ctx.computeOnClient(mc -> (Object) model(mc).report());
        onModel(ctx, ServerAdminModel::apply);
        for (int i = 0; i < 200 && config.apply("limits.burst").equals(next)
                && config.apply("providers.shulker_summary").equals(Boolean.toString(!summary)); i++) {
            ctx.waitTicks(1); // the first write landed: move the revision before the second (spaced 1.1 s)
        }
        console.accept("unified config set diagnostics.log_rejections " + !logRejections);
        waitFor(ctx, m -> m.report() != null && m.report() != previous && !m.busy(),
                where + ": partial apply finished");
        console.accept("unified config set diagnostics.log_rejections " + logRejections);
        ServerAdminModel.Report partial = model(ctx).report();
        if (partial.outcome() == Outcome.PARTIAL) {
            check(partial.saved().size() == 1 && partial.status() == AdminStatus.CONFLICT
                    && model(ctx).drafts().containsKey(partial.failedKey())
                    && !model(ctx).drafts().containsKey(partial.saved().getFirst()),
                    where + ": saved and unsaved values identified " + partial);
            ctx.takeScreenshot("sc93-" + where + "-partial");
            onModel(ctx, ServerAdminModel::discard);
            waitFor(ctx, m -> !m.loading(), where + ": refreshed after partial");
            editable(ctx, where);
            onModel(ctx, m -> {
                m.editText("limits.burst", burst);
                m.edit("providers.shulker_summary", new AdminValue.Bool(summary));
            });
            if (model(ctx).canApply()) {
                finish(ctx, ServerAdminModel::apply, where + ": rest applied");
            }
        } else {
            // The console change landed before the first write (nothing saved, the edits kept) or after the
            // last one (an ordinary save): both are correct, never a silent overwrite.
            check(partial.outcome() == Outcome.SAVED || partial.outcome() == Outcome.NOT_SAVED
                    && partial.status() == AdminStatus.CONFLICT && partial.saved().isEmpty()
                    && !model(ctx).drafts().isEmpty(), where + ": partial run " + partial);
            if (partial.outcome() == Outcome.NOT_SAVED) {
                onModel(ctx, ServerAdminModel::discard);
                editable(ctx, where);
                onModel(ctx, m -> {
                    m.editText("limits.burst", burst);
                    m.edit("providers.shulker_summary", new AdminValue.Bool(summary));
                });
                finish(ctx, ServerAdminModel::apply, where + ": applied after the conflict");
            }
        }
        // Put the fixture back through the console (the page's own retry above is best effort).
        console.accept("unified config set limits.burst " + burst);
        console.accept("unified config set providers.shulker_summary " + summary);
        check(config.apply("limits.burst").equals(burst)
                && config.apply("providers.shulker_summary").equals(Boolean.toString(summary)), where + ": restored");
        onModel(ctx, ServerAdminModel::discard);
        onModel(ctx, ServerAdminModel::refresh);

        // Reload re-reads the file; the page shows the result.
        finish(ctx, ServerAdminModel::reload, where + ": reload finished");
        check(model(ctx).report().outcome() == Outcome.SAVED, where + ": reload OK " + model(ctx).report());
        ctx.takeScreenshot("sc93-" + where + "-reloaded");

        editable(ctx, where);
        // FAILED at runtime (SC9.3.1): a read-only config directory makes the server's atomic save fail. The
        // server rolls back, answers FAILED, and the page keeps the draft. No development code is involved.
        java.nio.file.Path configDir = FabricTcpScenario.configFile().getParent();
        var writable = permissions(configDir);
        editable(ctx, where);
        onModel(ctx, m -> m.editText("limits.burst", next));
        try {
            setPermissions(configDir, java.nio.file.attribute.PosixFilePermissions.fromString("r-xr-xr-x"));
            finish(ctx, ServerAdminModel::apply, where + ": apply with a read-only config directory");
        } finally {
            setPermissions(configDir, writable);
        }
        ServerAdminModel.Report failed = model(ctx).report();
        check(failed.status() == AdminStatus.FAILED && failed.saved().isEmpty()
                && model(ctx).drafts().containsKey("limits.burst"), where + ": FAILED keeps the draft " + failed);
        check(config.apply("limits.burst").equals(burst), where + ": the server rolled the value back");
        ctx.takeScreenshot("sc93-" + where + "-failed");
        onModel(ctx, ServerAdminModel::discard);
        editable(ctx, where);

        // Unsaved drafts survive switching to another module and back; nothing is sent.
        onModel(ctx, m -> m.editText("limits.burst", next));
        long held = model(ctx).revision();
        ctx.runOnClient(mc -> screen(mc).selectModule("qol_unified"));
        ctx.waitTicks(10);
        ctx.runOnClient(mc -> screen(mc).selectModule(ServerSettingsWorkspace.MODULE_ID));
        ctx.waitTicks(5);
        check(ctx.computeOnClient(mc -> "configuration".equals(screen(mc).navigation().selected())
                && model(mc).drafts().containsKey("limits.burst")) && config.apply("limits.burst").equals(burst)
                && model(ctx).revision() == held, where + ": draft kept, nothing applied across module switches");

        // Revocation while the page is open: the values go, the draft is not sent.
        // No frame announces a deop: the page learns it from the next answer. Applying the held draft is refused.
        command.accept("deop " + player);
        ctx.waitTicks(20);
        finish(ctx, ServerAdminModel::apply, where + ": apply after revocation");
        check(model(ctx).report().status() == AdminStatus.DENIED && model(ctx).report().saved().isEmpty(),
                where + ": DENIED after revocation " + model(ctx).report());
        waitFor(ctx, m -> m.access() == Access.GUEST, where + ": revocation seen");
        check(ctx.computeOnClient(mc -> !model(mc).canApply() && model(mc).entries().isEmpty()),
                where + ": revoked: no values, no Apply");
        check(config.apply("limits.burst").equals(burst), where + ": the draft was never sent");
        ctx.takeScreenshot("sc93-" + where + "-revoked");
        close(ctx);
    }

    /** Level 3 (ops.json, after the restart): values readable, nothing editable, no Apply. */
    static void reader(ClientGameTestContext ctx, String where) {
        open(ctx, ServerSettingsWorkspace.CONFIGURATION);
        waitFor(ctx, m -> m.access() == Access.READ && !m.loading() && !m.entries().isEmpty(), where + ": reader");
        check(ctx.computeOnClient(mc -> model(mc).entries().stream().noneMatch(e -> model(mc).editable(e.key()))
                && !model(mc).canApply() && shows(mc, K + "configuration.read")), where + ": read-only values");
        ctx.takeScreenshot("sc93-" + where + "-read-only");
        close(ctx);
    }

    /**
     * An operator disables the companion from the page: the server ends every session, so the page reports what it
     * knows (the companion was switched off by this client) and never shows a plain success.
     */
    static void disable(ClientGameTestContext ctx, Consumer<String> command, Consumer<String> console,
            String player, String where) {
        command.accept("op " + player);
        ctx.waitTicks(20);
        open(ctx, ServerSettingsWorkspace.CONFIGURATION);
        waitFor(ctx, m -> m.access() == Access.WRITE && !m.loading() && m.editable("enabled"), where + ": writable");
        onModel(ctx, m -> m.edit("enabled", new AdminValue.Bool(false)));
        check(ctx.computeOnClient(mc -> shows(mc, K + "configuration.enabled_off_warning")),
                where + ": the page warns before disabling");
        waitFor(ctx, m -> !m.busy() && !m.loading(), where + ": idle before disabling");
        onModel(ctx, ServerAdminModel::apply);
        waitFor(ctx, m -> m.link().state() != State.READY && !m.busy()
                || m.report() != null && m.report().status() == AdminStatus.BUSY && !m.busy(), where + ": disable sent");
        if (model(ctx).link().state() == State.READY) {
            // BUSY (the admin budget, shared with the page's reads): reported, the draft kept; Apply again.
            check(model(ctx).drafts().containsKey("enabled"), where + ": BUSY keeps the draft");
            ctx.takeScreenshot("sc93-" + where + "-busy");
            ctx.waitTicks(60);
            onModel(ctx, ServerAdminModel::apply);
        }
        waitFor(ctx, m -> m.link().state() != State.READY && !m.busy(), where + ": session ended");
        ServerAdminModel model = model(ctx);
        // SC9.3.1: confirmed only with the OK; without it the page must say the outcome is unknown.
        check(model.report() != null && model.link().state() != State.READY
                && (model.companionDisabledByThisClient() && model.report().saved().contains("enabled")
                || model.disableOutcomeUnknown() && !model.companionDisabledByThisClient()),
                where + ": reported as companion switched off, session lost " + model.report());
        check(ctx.computeOnClient(mc -> shows(mc, K + "result.companion_off") || shows(mc, K + "result.unknown_disable")),
                where + ": the page says so, never a plain success: " + ctx.computeOnClient(mc -> {
                    var list = ((ServerSettingsWorkspace) screen(mc).workspace(ServerSettingsWorkspace.MODULE_ID)).list();
                    return list == null ? "no list" : list.texts().stream().map(c -> c.getContents().toString()).toList();
                }));
        ctx.takeScreenshot("sc93-" + where + "-disabled");
        close(ctx);
        console.accept("unified config set enabled true");
        command.accept("deop " + player);
        ctx.waitTicks(20);
    }

    /** The integrated host (SC8): INFO only, nothing to administer. */
    static void host(ClientGameTestContext ctx, String where) {
        open(ctx, ServerSettingsWorkspace.OVERVIEW);
        waitFor(ctx, m -> m.info() != null && m.link().integratedWorld(), where + ": host overview");
        check(ctx.computeOnClient(mc -> model(mc).info().platform().toString().equals("unified:integrated")
                && shows(mc, K + "state.ready_integrated")), where + ": integrated platform");
        ctx.takeScreenshot("sc93-" + where + "-host-overview");
        select(ctx, ServerSettingsWorkspace.CONFIGURATION);
        waitFor(ctx, m -> m.access() == Access.NOTHING_TO_ADMINISTER, where + ": nothing to administer");
        check(ctx.computeOnClient(mc -> shows(mc, K + "configuration.integrated")), where + ": host page text");
        ctx.takeScreenshot("sc93-" + where + "-host-configuration");
        close(ctx);
        portugueseHost(ctx, where);
    }

    /** L10N1: the same connected host pages in Brazilian Portuguese, then back to English. */
    private static void portugueseHost(ClientGameTestContext ctx, String where) {
        language(ctx, "pt_br");
        try {
            open(ctx, ServerSettingsWorkspace.OVERVIEW);
            waitFor(ctx, m -> m.info() != null && m.link().integratedWorld(), where + ": pt_br host overview");
            check(ctx.computeOnClient(mc -> shows(mc, K + "state.ready_integrated")
                    && !screenText(mc).toLowerCase(java.util.Locale.ROOT).contains("companheiro")),
                    where + ": pt_br host overview text");
            ctx.takeScreenshot("sc93-" + where + "-host-overview-pt-br");
            select(ctx, ServerSettingsWorkspace.CONFIGURATION);
            waitFor(ctx, m -> m.access() == Access.NOTHING_TO_ADMINISTER, where + ": pt_br nothing to administer");
            ctx.takeScreenshot("sc93-" + where + "-host-configuration-pt-br");
            close(ctx);
        } finally {
            language(ctx, "en_us");
        }
    }

    private static void language(ClientGameTestContext ctx, String code) {
        ctx.runOnClient(mc -> {
            mc.options.languageCode = code;
            mc.getLanguageManager().setSelected(code);
        });
        java.util.concurrent.CompletableFuture<Void> reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
        ctx.waitTicks(5);
    }

    /** Unified Client on a server without a companion. */
    static void noCompanion(ClientGameTestContext ctx, String where) {
        open(ctx, ServerSettingsWorkspace.OVERVIEW);
        waitFor(ctx, m -> m.link().state() == State.NO_COMPANION || m.link().state() == State.NO_ANSWER,
                where + ": no companion");
        ctx.takeScreenshot("sc93-" + where + "-no-companion");
        close(ctx);
    }

    // ---- helpers ----

    private static java.util.Set<java.nio.file.attribute.PosixFilePermission> permissions(java.nio.file.Path path) {
        try {
            return java.nio.file.Files.getPosixFilePermissions(path);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void setPermissions(java.nio.file.Path path,
            java.util.Set<java.nio.file.attribute.PosixFilePermission> permissions) {
        try {
            java.nio.file.Files.setPosixFilePermissions(path, permissions);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void open(ClientGameTestContext ctx, String page) {
        ctx.runOnClient(mc -> ClientEra.open(mc, new UnifiedSettingsScreen(null, ServerSettingsWorkspace.MODULE_ID)));
        ctx.waitTicks(2);
        select(ctx, page);
    }

    private static void select(ClientGameTestContext ctx, String page) {
        ctx.runOnClient(mc -> screen(mc).select(ServerSettingsWorkspace.MODULE_ID, page));
        ctx.waitTicks(3);
    }

    private static void close(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> ClientEra.screen(mc).onClose()); // Back/Esc: the workspace's own close path
        ctx.waitTicks(2);
    }

    /** Runs an Apply or Reload and waits for its own report (never the previous one). */
    private static void finish(ClientGameTestContext ctx, Consumer<ServerAdminModel> action, String what) {
        waitFor(ctx, m -> !m.busy() && !m.loading(), what + ": idle first"); // the buttons are off while busy
        Object before = ctx.computeOnClient(mc -> (Object) model(mc).report());
        onModel(ctx, action);
        waitFor(ctx, m -> m.report() != null && m.report() != before && !m.busy(), what);
    }

    /** Waits until the page shows editable controls again (a limit change renegotiates and reloads the schema). */
    private static void editable(ClientGameTestContext ctx, String what) {
        waitFor(ctx, m -> m.link().state() == State.READY && !m.loading() && m.editable("limits.burst")
                && m.editable("providers.shulker_summary"), what + ": controls back");
    }

    private static void onModel(ClientGameTestContext ctx, Consumer<ServerAdminModel> action) {
        ctx.runOnClient(mc -> action.accept(model(mc)));
        ctx.waitTicks(2);
    }

    private static void waitFor(ClientGameTestContext ctx, Predicate<ServerAdminModel> condition, String what) {
        try {
            ctx.waitFor(mc -> ClientEra.screen(mc) instanceof UnifiedSettingsScreen && condition.test(model(mc)), WAIT);
            ctx.waitTicks(3); // the page rebuilds on the next frame
        } catch (RuntimeException | AssertionError e) {
            throw new AssertionError(what + ": " + ctx.computeOnClient(mc -> model(mc).debugState()), e);
        }
    }

    private static ServerAdminModel model(ClientGameTestContext ctx) {
        return ctx.computeOnClient(ServerSettingsUiScenario::model);
    }

    private static ServerAdminModel model(Minecraft mc) {
        return ((ServerSettingsWorkspace) screen(mc).workspace(ServerSettingsWorkspace.MODULE_ID)).model();
    }

    private static UnifiedSettingsScreen screen(Minecraft mc) {
        if (ClientEra.screen(mc) instanceof UnifiedSettingsScreen screen) {
            return screen;
        }
        throw new AssertionError("Unified Settings is not open: " + ClientEra.screen(mc));
    }

    /** Whether the Unified Server page shows a text or widget with translation key {@code key}. */
    private static boolean shows(Minecraft mc, String key) {
        var list = ((ServerSettingsWorkspace) screen(mc).workspace(ServerSettingsWorkspace.MODULE_ID)).list();
        if (list == null) {
            return false;
        }
        return list.texts().stream().anyMatch(c -> c.getContents() instanceof TranslatableContents t
                && t.getKey().equals(key))
                || list.widgets().stream().anyMatch(w -> w.getMessage().getContents() instanceof TranslatableContents t
                && t.getKey().equals(key));
    }

    /** Every text and widget label of the Unified Server page, as shown. */
    private static String screenText(Minecraft mc) {
        var list = ((ServerSettingsWorkspace) screen(mc).workspace(ServerSettingsWorkspace.MODULE_ID)).list();
        if (list == null) {
            return "";
        }
        var out = new StringBuilder();
        list.texts().forEach(c -> out.append(c.getString()).append('\n'));
        list.widgets().forEach(w -> out.append(w.getMessage().getString()).append('\n'));
        return out.toString();
    }
}
