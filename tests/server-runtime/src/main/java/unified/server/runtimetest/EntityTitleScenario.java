package unified.server.runtimetest;

import static unified.server.runtimetest.ServerRuntimeGameTest.LOGGER;
import static unified.server.runtimetest.ServerRuntimeGameTest.check;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.resources.Identifier;
import unified.client.era.ClientEra;
import unified.qol.feature.targetinfo.TargetInfoRenderer;
import unified.qol.feature.targetinfo.TargetView;
import unified.server.common.era.GameVersion;

/**
 * BUG-TI-02 / BUG-TI-02.1 over a real multiplayer connection (target-info-v1.md §29): the title of unnamed, empty-named,
 * blank-named, renamed and un-named mobs, in en_us and pt_br switched without restarting. The expected text is read
 * from the vanilla language file itself, never from the code under test; identifier-like custom names are kept.
 */
final class EntityTitleScenario {
    private static final String[] TYPES = {"wolf", "cat", "horse", "skeleton_horse", "pig", "cow", "sheep"};

    private final ClientGameTestContext ctx;
    private final Consumer<String> server;
    private final String where;

    /** Entity.load clears a missing CustomName since 1.21.4 (compared in the games' code). */
    private static final boolean REMOVES_NAMES = !Set.of("1.21", "1.21.1", "1.21.2", "1.21.3")
            .contains(GameVersion.name());

    private EntityTitleScenario(ClientGameTestContext ctx, Consumer<String> server, String where) {
        this.ctx = ctx;
        this.server = server;
        this.where = where;
    }

    static void run(ClientGameTestContext ctx, Consumer<String> server, String where) {
        new EntityTitleScenario(ctx, server, where).run();
    }

    private void run() {
        server.accept("setblock 0 100 2 air");
        server.accept("tp @p 0.5 100 0.5 0 30");
        ctx.waitTicks(10);
        try {
            for (String language : new String[] {"en_us", "pt_br", "en_us"}) {
                setLanguage(language);
                for (String type : TYPES) {
                    one(type, language);
                }
            }
        } finally {
            setLanguage("en_us");
        }
        LOGGER.info("[server-runtime] {}: entity titles (BUG-TI-02.1) passed", where);
    }

    /** Before Minecraft 1.21.5 a name is saved as a string of JSON. */
    private static String name(String text) {
        return unified.test.era.EraData.text("\"" + text + "\"");
    }

    private void one(String type, String language) {
        String expected = vanilla(type, language);
        String tag = where + " " + type + " [" + language + "]";
        server.accept("summon " + type + " 0.5 100 2.5 {NoAI:1b,Silent:1b}");
        check(waitTitle(expected), tag + ": unnamed title " + title() + ", expected " + expected + "; "
                + ctx.computeOnClient(mc -> mc.player.position() + " rot " + mc.player.getXRot() + "/"
                        + mc.player.getYRot() + " hit " + mc.hitResult));
        if (type.equals("wolf") || type.equals("skeleton_horse")) {
            ctx.takeScreenshot("bug-ti-02-1-" + where + "-" + type + "-" + language);
        }
        for (String blank : new String[] {"", "   "}) {
            server.accept("data merge entity " + mob(type) + " {CustomName:" + name(blank) + "}");
            check(waitTitle(expected), tag + ": blank custom name \"" + blank + "\" gave " + title());
        }
        server.accept("data merge entity " + mob(type) + " {CustomName:" + name("Grumm") + "}");
        check(waitTitle("Grumm"), tag + ": custom name gave " + title());
        server.accept("data merge entity " + mob(type) + " {CustomName:" + name(type) + "}");
        check(waitTitle(type), tag + ": identifier-like custom name gave " + title());
        if (REMOVES_NAMES) {
            server.accept("data remove entity " + mob(type) + " CustomName");
        } else { // the game keeps a name its data no longer has: a new mob stands in for the unnamed one
            server.accept("kill " + mob(type));
            ctx.waitTicks(30);
            server.accept("summon " + type + " 0.5 100 2.5 {NoAI:1b,Silent:1b}");
        }
        check(waitTitle(expected), tag + ": removed name gave " + title());
        String tame = tame(type);
        if (tame != null) {
            // Tamed: the state the PO reported (horses, skeleton horses, wolves, cats), still unnamed.
            server.accept("data merge entity " + mob(type) + " " + tame);
            check(waitTitle(expected), tag + ": tamed title " + title());
            if (type.equals("skeleton_horse") || type.equals("wolf")) {
                ctx.takeScreenshot("bug-ti-02-1-" + where + "-" + type + "-tamed-" + language);
            }
        }
        server.accept("kill " + mob(type));
        ctx.waitTicks(5);
    }

    private static String tame(String type) {
        return switch (type) {
            case "horse", "skeleton_horse" -> "{Tame:1b,Owner:[I;1,2,3,4]}";
            case "wolf", "cat" -> "{Owner:[I;1,2,3,4]}";
            default -> null;
        };
    }

    /** The summoned mob only: other mobs of the type may roam the world. */
    private static String mob(String type) {
        return "@e[type=" + type + ",x=0.5,y=100,z=2.5,distance=..3,limit=1]";
    }

    private boolean waitTitle(String expected) {
        for (int i = 0; i < 40; i++) {
            ctx.waitTicks(2);
            if (expected.equals(title())) {
                return true;
            }
        }
        return false;
    }

    private String title() {
        return ctx.computeOnClient(mc -> {
            TargetView view = TargetInfoRenderer.lastDrawn();
            return view == null ? null : view.name().getString();
        });
    }

    private void setLanguage(String code) {
        ctx.runOnClient(mc -> {
            mc.options.languageCode = code;
            mc.getLanguageManager().setSelected(code);
        });
        CompletableFuture<Void> reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
        ctx.waitTicks(5);
    }

    /** The vanilla text of the entity type, parsed from the language file of the loaded resources. */
    private String vanilla(String type, String language) {
        return ctx.computeOnClient(mc -> {
            Identifier id = Identifier.fromNamespaceAndPath("minecraft", "lang/" + language + ".json");
            try (var in = mc.getResourceManager().getResourceOrThrow(id).open();
                    var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return com.google.gson.JsonParser.parseReader(reader).getAsJsonObject()
                        .get("entity.minecraft." + type).getAsString();
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
    }
}
