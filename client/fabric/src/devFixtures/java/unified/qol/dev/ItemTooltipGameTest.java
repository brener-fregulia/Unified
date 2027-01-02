package unified.qol.dev;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import unified.client.era.ClientEra;
import unified.qol.QolUnifiedClient;
import unified.qol.core.CoreRuntime;
import unified.qol.core.FeatureState;
import unified.qol.core.SettingsSnapshot;
import unified.qol.feature.itemtooltip.EnhancedItemTooltipSettings;
import unified.test.era.TestEra;

/**
 * Development-only client game test for Enhanced Item Tooltip (enhanced-item-tooltip-v1.md §7). A disposable
 * singleplayer world in {@code build/run-gametest-itemtooltip}, in English; reads the real tooltip lines of real stacks
 * (normal and F3+H flags) and takes screenshots of hovered items.
 */
final class ItemTooltipGameTest {
    private static final String ID = EnhancedItemTooltipSettings.ID;

    private final ClientGameTestContext ctx;
    private TestServerContext server;

    ItemTooltipGameTest(ClientGameTestContext ctx) {
        this.ctx = ctx;
    }

    void run() {
        on(core -> check(core.lifecycle().state(ID) == FeatureState.ACTIVE, "enabled by default"));
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            server = world.getServer();
            TestEra.waitForChunks(world);
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty peaceful");
            server.runCommand("time set noon");
            ctx.runOnClient(mc -> {
                mc.options.guiScale().set(2);
                mc.resizeGui();
            });
            durability();
            enchantments();
            enchantingTable();
            attackDamage();
        }
    }

    /** Hotbar 0–6: damaged, undamaged, Elytra, stone, unbreakable, damage hidden, nearly broken armor. */
    private void durability() {
        give(0, "netherite_sword[damage=1]");
        give(1, "diamond_pickaxe");
        give(2, "elytra[damage=100]");
        give(3, "stone 5");
        give(4, "diamond_pickaxe[unbreakable={}]");
        give(5, "diamond_pickaxe[damage=10,tooltip_display={hidden_components:[\"minecraft:damage\"]}]");
        give(6, "iron_boots[damage=194]");
        ctx.waitTicks(5);
        check(durabilityLines(0, false).equals(List.of("Durability: 2030 / 2031")), "damaged: " + lines(0, false));
        check(durabilityLines(1, false).equals(List.of("Durability: 1561 / 1561")), "undamaged: " + lines(1, false));
        check(durabilityLines(2, false).equals(List.of("Durability: 332 / 432")), "Elytra");
        check(durabilityLines(6, false).equals(List.of("Durability: 1 / 195")), "nearly broken boots");
        check(durabilityLines(3, false).isEmpty(), "stone: none");
        check(durabilityLines(4, false).isEmpty(), "unbreakable: none");
        check(durabilityLines(5, false).isEmpty(), "damage hidden: none");
        // F3+H: vanilla's line for damaged stacks, ours for undamaged ones; never two.
        check(durabilityLines(0, true).equals(List.of("Durability: 2030 / 2031")), "F3+H damaged: one line");
        check(durabilityLines(1, true).equals(List.of("Durability: 1561 / 1561")), "F3+H undamaged: one line");
        check(lines(0, true).stream().anyMatch(l -> l.equals("minecraft:netherite_sword")), "other F3+H details kept");
        check(lines(0, false).stream().noneMatch(l -> l.startsWith("minecraft:")), "no registry id without F3+H");
        openInventory();
        hoverHotbar(0);
        shot("01-durability-damaged");
        hoverHotbar(1);
        shot("02-durability-undamaged");
        hoverHotbar(3);
        shot("03-stone-none");
        ctx.setScreen(() -> null);

        apply(s -> s.with(EnhancedItemTooltipSettings.SHOW_DURABILITY, false));
        check(durabilityLines(1, false).isEmpty() && durabilityLines(0, false).isEmpty(), "setting off: none");
        check(durabilityLines(0, true).size() == 1 && durabilityLines(1, true).isEmpty(), "setting off: F3+H vanilla");
        apply(s -> s.with(EnhancedItemTooltipSettings.SHOW_DURABILITY, true));
        setEnabled(false);
        check(durabilityLines(1, false).isEmpty(), "feature off: none");
        check(durabilityLines(0, true).size() == 1, "feature off: F3+H vanilla line");
        setEnabled(true);
        check(durabilityLines(1, false).size() == 1, "on again");
    }

    /** Hotbar 0–6: a tool with four enchantments, a book, a curse, above-maximum levels, a datapack enchantment. */
    private void enchantments() {
        give(0, "netherite_pickaxe[enchantments={unbreaking:3,efficiency:4,mending:1,silk_touch:1}]");
        give(1, "enchanted_book[stored_enchantments={sharpness:5}]");
        give(2, "diamond_helmet[enchantments={binding_curse:1,protection:2}]");
        give(3, "diamond_sword[enchantments={sharpness:10,knockback:255}]");
        give(4, "iron_sword[enchantments={\"qol_unified_dev:test_focus\":3}]");
        give(5, "stone");
        ctx.waitTicks(5);
        List<String> tool = lines(0, false);
        check(tool.containsAll(List.of("Unbreaking III/III", "Efficiency IV/V", "Mending I/I", "Silk Touch I/I")),
                "levels and maxima: " + tool);
        check(lines(1, false).contains("Sharpness V/V"), "enchanted book: " + lines(1, false));
        check(lines(2, false).containsAll(List.of("Curse of Binding I/I", "Protection II/IV")), "curse");
        check(ctx.computeOnClient(mc -> mc.player.getInventory().getItem(2)
                .getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL).stream()
                .filter(c -> c.getString().startsWith("Curse of Binding"))
                .allMatch(c -> net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.RED)
                        .equals(c.getStyle().getColor()))), "curse stays red");
        check(lines(3, false).containsAll(List.of("Sharpness X/V", "Knockback CCLV/II")), "above the maximum: "
                + lines(3, false));
        check(lines(4, false).contains("Test Focus III/VII"), "datapack enchantment, its own maximum: "
                + lines(4, false));
        check(lines(0, false).contains("Durability: 2031 / 2031"), "durability unchanged by the level format");
        List<String> enhancedOrder = enchantmentNames(0);
        openInventory();
        hoverHotbar(0);
        shot("04-enchantments-roman");
        hoverHotbar(1);
        shot("05-enchanted-book");
        hoverHotbar(2);
        shot("06-curse");
        hoverHotbar(3);
        shot("07-above-maximum");
        hoverHotbar(4);
        shot("08-datapack-enchantment");

        apply(s -> s.with(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS, false));
        check(lines(0, false).containsAll(List.of("Unbreaking 3/3", "Efficiency 4/5", "Mending 1/1")),
                "Arabic at once: " + lines(0, false));
        check(lines(3, false).contains("Knockback 255/2"), "Arabic above the maximum");
        check(lines(0, false).contains("Durability: 2031 / 2031"), "durability not affected");
        hoverHotbar(0);
        shot("09-enchantments-arabic");

        apply(s -> s.with(EnhancedItemTooltipSettings.SHOW_MAX_ENCHANTMENT_LEVELS, false));
        check(lines(0, false).containsAll(List.of("Unbreaking III", "Efficiency IV", "Mending", "Silk Touch")),
                "vanilla lines, not Arabic: " + lines(0, false));
        check(enchantmentNames(0).equals(enhancedOrder), "same order as vanilla");
        hoverHotbar(0);
        shot("10-max-levels-off-vanilla");
        apply(s -> s.with(EnhancedItemTooltipSettings.SHOW_MAX_ENCHANTMENT_LEVELS, true));
        check(lines(0, false).contains("Unbreaking 3/3"), "the Arabic preference is kept");
        apply(s -> s.with(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS, true));
        setEnabled(false);
        check(lines(0, false).containsAll(List.of("Unbreaking III", "Mending")) && lines(4, false)
                .contains("Test Focus III"), "feature off: vanilla");
        setEnabled(true);
        ctx.setScreen(() -> null);
    }

    // ---- ET1.1: enchanting table offers (enhanced-item-tooltip-v1.md §4, ET-R11 to ET-R13) ----

    /** The offers set on the client menu: enchantment, level and cost per button (what the server would sync). */
    private final String[] offerEnchantments = {"minecraft:lunge", "minecraft:sharpness", "qol_unified_dev:test_focus"};
    /** The first offer's names; Lunge exists since 1.21.11, so Wind Burst, also of three levels, stands in before. */
    private String first = "Lunge";
    private String firstPt = "Estocada";
    private static final int[] OFFER_LEVELS = {3, 2, 3};
    private static final int[] OFFER_COSTS = {5, 12, 31};

    private void enchantingTable() {
        server.runCommand("experience set @a 30 levels");
        if (ctx.computeOnClient(mc -> EraParts.enchantments(mc)
                .getOptional(net.minecraft.resources.Identifier.parse(offerEnchantments[0])).isEmpty())) {
            offerEnchantments[0] = "minecraft:wind_burst";
            first = "Wind Burst";
            firstPt = "Rajada de Vento";
        }
        openTable();
        // Arabic, maximum levels on: the PO's reported case (enchanted book "Lunge 3/3").
        apply(s -> s.with(EnhancedItemTooltipSettings.SHOW_MAX_ENCHANTMENT_LEVELS, true)
                .with(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS, false));
        List<List<Component>> arabic = offers();
        check(clues(arabic).equals(List.of(first + " 3/3 . . . ?", "Sharpness 2/5 . . . ?", "Test Focus 3/7 . . . ?")),
                "Arabic offers, maximum and non-maximum, custom maximum from the registry: " + clues(arabic));
        give(0, "enchanted_book[stored_enchantments={\"" + offerEnchantments[0] + "\":3}]");
        ctx.waitTicks(3);
        check(lines(0, false).contains(first + " 3/3"), "the book reads the same: " + lines(0, false));
        hoverOffer(0);
        shot("15-enchanting-table-arabic");

        apply(s -> s.with(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS, true));
        List<List<Component>> roman = offers();
        check(clues(roman).equals(List.of(first + " III/III . . . ?", "Sharpness II/V . . . ?",
                "Test Focus III/VII . . . ?")), "Roman offers: " + clues(roman));
        hoverOffer(1);
        shot("16-enchanting-table-roman");

        apply(s -> s.with(EnhancedItemTooltipSettings.SHOW_MAX_ENCHANTMENT_LEVELS, false));
        List<List<Component>> vanilla = offers();
        check(clues(vanilla).equals(List.of(first + " III . . . ?", "Sharpness II . . . ?", "Test Focus III . . . ?")),
                "maximum levels off: vanilla clues: " + clues(vanilla));
        apply(s -> s.with(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS, false));
        check(clues(offers()).equals(clues(vanilla)), "maximum levels off: vanilla regardless of the numerals");
        apply(s -> s.with(EnhancedItemTooltipSettings.SHOW_MAX_ENCHANTMENT_LEVELS, true));
        setEnabled(false);
        check(clues(offers()).equals(clues(vanilla)), "feature off: vanilla clues");
        hoverOffer(2);
        shot("17-enchanting-table-vanilla");
        setEnabled(true);
        sameApartFromTheLevel(arabic, vanilla, "en_us");
        check(text(vanilla.get(2)).stream().anyMatch(l -> l.equals("Level Requirement: 31")),
                "an unaffordable offer keeps vanilla's requirement line: " + text(vanilla.get(2)));
        check(text(arabic.get(0)).equals(List.of(first + " 3/3 . . . ?", "", "1 Lapis Lazuli", "1 Enchantment Level")),
                "costs and availability: " + text(arabic.get(0)));

        // A hidden offer (no clue from the server) shows nothing, enhanced or not.
        ctx.runOnClient(mc -> ((net.minecraft.world.inventory.EnchantmentMenu) mc.player.containerMenu)
                .enchantClue[1] = -1);
        // NeoForge and Forge show a tooltip there, without an enchantment: "limited enchantability".
        List<Component> hidden = offer(1);
        var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
        check(hidden == null || (loader.isModLoaded("neoforge") || loader.isModLoaded("forge"))
                && text(hidden).getFirst().strip().startsWith(". . . ?"), "a hidden offer stays hidden");
        setOffers();

        language("pt_br");
        openTable();
        List<List<Component>> portuguese = offers();
        check(clues(portuguese).equals(List.of(firstPt + " 3/3 . . . ?", "Afiação 2/5 . . . ?", "Test Focus 3/7 . . . ?")),
                "pt_br offers: " + clues(portuguese));
        check(text(portuguese.get(0)).contains("1 Lápis-Lazúli"), "pt_br costs: " + text(portuguese.get(0)));
        hoverOffer(0);
        shot("18-enchanting-table-pt-br");
        apply(s -> s.with(EnhancedItemTooltipSettings.SHOW_MAX_ENCHANTMENT_LEVELS, false));
        List<List<Component>> portugueseVanilla = offers();
        check(clues(portugueseVanilla).get(0).equals(firstPt + " III . . . ?"), "pt_br vanilla: "
                + clues(portugueseVanilla));
        sameApartFromTheLevel(portuguese, portugueseVanilla, "pt_br");
        apply(s -> s.with(EnhancedItemTooltipSettings.SHOW_MAX_ENCHANTMENT_LEVELS, true)
                .with(EnhancedItemTooltipSettings.USE_ROMAN_NUMERALS, true));
        language("en_us");
        ctx.runOnClient(mc -> mc.player.closeContainer());
        ctx.waitTicks(2);
    }

    /** Every line but the clue is vanilla's, and every part of every line keeps vanilla's colour. */
    private void sameApartFromTheLevel(List<List<Component>> enhanced, List<List<Component>> vanilla, String language) {
        for (int i = 0; i < 3; i++) {
            List<String> a = text(enhanced.get(i));
            List<String> b = text(vanilla.get(i));
            check(a.subList(1, a.size()).equals(b.subList(1, b.size())), language + " offer " + i
                    + ": costs and availability unchanged: " + a + " / " + b);
            for (int line = 0; line < a.size(); line++) {
                check(colours(enhanced.get(i).get(line)).equals(colours(vanilla.get(i).get(line))), language + " offer "
                        + i + " line " + line + ": colours " + colours(enhanced.get(i).get(line)) + " / "
                        + colours(vanilla.get(i).get(line)));
            }
            check(a.get(0).endsWith(" . . . ?"), "the uncertainty suffix is kept: " + a.get(0));
        }
    }

    private static List<net.minecraft.network.chat.TextColor> colours(Component line) {
        return line.toFlatList().stream().filter(part -> !part.getString().isEmpty())
                .map(part -> part.getStyle().getColor()).toList();
    }

    private static List<String> text(List<Component> tooltip) {
        return tooltip.stream().map(Component::getString).toList();
    }

    private static List<String> clues(List<List<Component>> offers) {
        return offers.stream().map(tooltip -> tooltip.get(0).getString()).toList();
    }

    /** Places an enchanting table, opens it as the player (survival), with three lapis, then sets the offers. */
    private void openTable() {
        server.runOnServer(s -> {
            var player = s.getPlayerList().getPlayers().get(0);
            var pos = player.blockPosition().offset(2, 0, 0);
            player.level().setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.ENCHANTING_TABLE
                    .defaultBlockState());
            player.openMenu(player.level().getBlockState(pos).getMenuProvider(player.level(), pos));
        });
        ctx.waitForScreen(net.minecraft.client.gui.screens.inventory.EnchantmentScreen.class);
        server.runOnServer(s -> {
            var menu = s.getPlayerList().getPlayers().get(0).containerMenu;
            menu.getSlot(1).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LAPIS_LAZULI, 3));
            menu.broadcastChanges();
        });
        ctx.waitTicks(5);
        setOffers();
    }

    /**
     * The offers on the client menu, as the server's data slots would deliver them. With no item in the table the
     * server's own values stay 0 and are never resent, so these stay while the screen is open.
     */
    private void setOffers() {
        ctx.runOnClient(mc -> {
            var menu = (net.minecraft.world.inventory.EnchantmentMenu) mc.player.containerMenu;
            var registry = EraParts.enchantments(mc);
            for (int i = 0; i < 3; i++) {
                var enchantment = registry.getOptional(net.minecraft.resources.Identifier.parse(offerEnchantments[i])).orElse(null);
                check(enchantment != null, "registered: " + offerEnchantments[i]);
                menu.enchantClue[i] = registry.getId(enchantment);
                menu.levelClue[i] = OFFER_LEVELS[i];
                menu.costs[i] = OFFER_COSTS[i];
            }
        });
        ctx.waitTicks(2);
    }

    private List<List<Component>> offers() {
        List<List<Component>> offers = new java.util.ArrayList<>();
        for (int i = 0; i < 3; i++) {
            List<Component> tooltip = offer(i);
            check(tooltip != null && !tooltip.isEmpty(), "offer " + i + " has a tooltip");
            offers.add(tooltip);
        }
        return offers;
    }

    /** The tooltip the screen built while the cursor is over offer {@code index}, or {@code null}. */
    private List<Component> offer(int index) {
        hoverOffer(index);
        EnchantingOfferTooltip.reset();
        ctx.waitTicks(3);
        return ctx.computeOnClient(mc -> EnchantingOfferTooltip.last());
    }

    /** Enchanting table: 176 × 166; offer button i at (60, 14 + 19i), 108 × 17. */
    private void hoverOffer(int index) {
        double[] pos = ctx.computeOnClient(mc -> {
            int w = mc.getWindow().getGuiScaledWidth();
            int h = mc.getWindow().getGuiScaledHeight();
            double scale = mc.getWindow().getGuiScale();
            return new double[] {((w - 176) / 2 + 60 + 54) * scale, ((h - 166) / 2 + 14 + 19 * index + 8) * scale};
        });
        ctx.getInput().setCursorPos(pos[0], pos[1]);
        ctx.waitTicks(2);
    }

    private void language(String code) {
        ctx.runOnClient(mc -> {
            mc.options.languageCode = code;
            mc.getLanguageManager().setSelected(code);
        });
        java.util.concurrent.CompletableFuture<Void> reload = ctx.computeOnClient(mc -> mc.reloadResourcePacks());
        ctx.waitFor(mc -> reload.isDone() && ClientEra.overlay(mc) == null, 1200);
        ctx.waitTicks(5);
    }

    // ---- FR1.1: enchantment-adjusted attack damage (enhanced-item-tooltip-v1.md §10) ----

    private void attackDamage() {
        on(core -> check(core.choices().get(ID).settings()
                .getBoolean(EnhancedItemTooltipSettings.SHOW_ENCHANTMENT_DAMAGE_BONUS), "bonus on by default"));
        // Sharpness I to V on a diamond sword (7): 1 + 0.5 per level above the first, from the definition.
        String[] sharpness = {"7 + 1 = 8", "7 + 1.5 = 8.5", "7 + 2 = 9", "7 + 2.5 = 9.5", "7 + 3 = 10"};
        for (int level = 1; level <= 5; level++) {
            give(0, "diamond_sword[enchantments={sharpness:" + level + "}]");
            ctx.waitTicks(3);
            checkDamage(0, "Attack Damage: " + sharpness[level - 1], "Sharpness " + level);
        }
        give(0, "netherite_sword[enchantments={sharpness:4}]");
        give(1, "netherite_sword");
        give(2, "diamond_axe[enchantments={sharpness:5}]");
        give(3, "diamond_sword[enchantments={smite:5,bane_of_arthropods:5}]");
        give(4, "diamond_sword[enchantments={sharpness:10}]");
        give(5, "iron_sword[enchantments={\"qol_unified_dev:test_edge\":2}]");
        give(6, "iron_sword[enchantments={\"qol_unified_dev:test_multiplier\":1}]");
        give(7, "iron_sword[enchantments={sharpness:1,\"qol_unified_dev:test_chance\":1}]");
        give(8, "mace[enchantments={density:5,breach:4}]");
        ctx.waitTicks(5);
        checkDamage(0, "Attack Damage: 8 + 2.5 = 10.5", "netherite sword, Sharpness IV");
        checkDamage(1, "8 Attack Damage", "unenchanted: vanilla");
        checkDamage(2, "Attack Damage: 9 + 3 = 12", "axe, Sharpness V");
        checkDamage(3, "7 Attack Damage", "Smite and Bane of Arthropods are conditional: left out");
        checkDamage(4, "Attack Damage: 7 + 5.5 = 12.5", "Sharpness X, above the maximum");
        checkDamage(5, "Attack Damage: 6 + 0.5 = 6.5", "datapack, fractional; its conditional effect left out");
        checkDamage(6, "Attack Damage: 6 + 3 = 9", "datapack multiplier");
        checkDamage(7, "6 Attack Damage", "a random effect cannot be evaluated: vanilla");
        check(lines(8, false).stream().filter(l -> l.contains("Attack Damage")).count() == 1
                && lines(8, false).stream().noneMatch(l -> l.contains(" = ")), "mace: Density and Breach are not "
                + "attack damage: " + lines(8, false));
        // Every other line exactly as vanilla's: the enhanced line replaces vanilla's in place.
        List<String> enhanced = lines(0, false);
        // With F3+H NeoForge ends every attribute line with its own base and modifier, worded differently on 1.21.2 and
        // 1.21.3 and not at all on 1.21. The enhanced line keeps what the unenchanted sword's line shows.
        List<String> plain = lines(1, true).stream().filter(l -> l.contains("Attack Damage")).toList();
        check(plain.size() == 1 && plain.getFirst().startsWith(" 8 Attack Damage"), "F3+H, unenchanted: " + plain);
        String loaderDetail = plain.getFirst().substring(" 8 Attack Damage".length());
        check(loaderDetail.isEmpty() || FabricLoader.getInstance().isModLoaded("neoforge"), "only NeoForge adds: " + plain);
        check(lines(0, true).stream().filter(l -> l.contains("Attack Damage")).toList()
                .equals(List.of(" Attack Damage: 8 + 2.5 = 10.5" + loaderDetail)), "F3+H: one line, the same: " + lines(0, true));
        check(ctx.computeOnClient(mc -> {
            var stack = mc.player.getInventory().getItem(0);
            var before = stack.copy();
            stack.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
            return net.minecraft.world.item.ItemStack.matches(before, stack);
        }), "the stack is not changed");
        check(ctx.computeOnClient(mc -> mc.player.getInventory().getItem(0)
                .getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL).stream()
                .filter(c -> c.getString().contains(" = ")).findFirst()
                .map(c -> c.toFlatList().stream().anyMatch(part -> part.getString().equals("+ 2.5")
                        && net.minecraft.network.chat.TextColor.fromLegacyFormat(net.minecraft.ChatFormatting.BLUE)
                                .equals(part.getStyle().getColor())))
                .orElse(false)), "the bonus in its own colour");
        openInventory();
        hoverHotbar(0);
        shot("11-attack-damage-sharpness-iv");
        hoverHotbar(3);
        shot("12-attack-damage-smite-vanilla");
        hoverHotbar(5);
        shot("13-attack-damage-datapack-fractional");

        apply(s -> s.with(EnhancedItemTooltipSettings.SHOW_ENCHANTMENT_DAMAGE_BONUS, false));
        checkDamage(0, "8 Attack Damage", "setting off: vanilla line at once");
        List<String> plain = lines(0, false);
        check(plain.size() == enhanced.size(), "setting off: same lines otherwise: " + plain + " / " + enhanced);
        for (int i = 0; i < plain.size(); i++) {
            check(plain.get(i).equals(enhanced.get(i)) || enhanced.get(i).contains(" = "), "only the damage line "
                    + "differs: " + plain.get(i) + " / " + enhanced.get(i));
        }
        hoverHotbar(0);
        shot("14-attack-damage-setting-off");
        apply(s -> s.with(EnhancedItemTooltipSettings.SHOW_ENCHANTMENT_DAMAGE_BONUS, true));
        setEnabled(false);
        checkDamage(0, "8 Attack Damage", "feature off: vanilla");
        check(lines(0, false).contains("Sharpness IV"), "feature off: vanilla enchantment line");
        setEnabled(true);
        checkDamage(0, "Attack Damage: 8 + 2.5 = 10.5", "on again");
        ctx.setScreen(() -> null);
    }

    /** Exactly one attack damage line, the expected one (vanilla's form is " 8 Attack Damage"). */
    private void checkDamage(int hotbar, String expected, String what) {
        List<String> damage = lines(hotbar, false).stream().filter(l -> l.contains("Attack Damage")).toList();
        check(damage.equals(List.of(" " + expected)), what + ": " + lines(hotbar, false));
    }

    /** The enchantment names of a stack's tooltip, in order, without levels. */
    private List<String> enchantmentNames(int hotbar) {
        return lines(hotbar, false).stream()
                .filter(l -> l.matches("(Unbreaking|Efficiency|Mending|Silk Touch).*"))
                .map(l -> l.replaceAll(" [IVX0-9/]+$", "")).toList();
    }

    // ---- Helpers ----

    private void give(int hotbar, String item) {
        server.runCommand("item replace entity @a hotbar." + hotbar + " with " + item);
    }

    List<String> lines(int hotbar, boolean advanced) {
        return ctx.computeOnClient(mc -> mc.player.getInventory().getItem(hotbar)
                .getTooltipLines(Item.TooltipContext.of(mc.level), mc.player,
                        advanced ? TooltipFlag.ADVANCED : TooltipFlag.NORMAL)
                .stream().map(Component::getString).toList());
    }

    private List<String> durabilityLines(int hotbar, boolean advanced) {
        return lines(hotbar, advanced).stream().filter(l -> l.startsWith("Durability:")).toList();
    }

    void openInventory() {
        ctx.runOnClient(mc -> ClientEra.open(mc, new InventoryScreen(mc.player)));
        ctx.waitForScreen(InventoryScreen.class);
        ctx.waitTicks(2);
    }

    /** Survival inventory: 176 × 166; hotbar slot i at (8 + 18i, 142). */
    void hoverHotbar(int index) {
        double[] pos = ctx.computeOnClient(mc -> {
            int w = mc.getWindow().getGuiScaledWidth();
            int h = mc.getWindow().getGuiScaledHeight();
            double scale = mc.getWindow().getGuiScale();
            return new double[] {((w - 176) / 2 + 8 + 18 * index + 8) * scale, ((h - 166) / 2 + 142 + 8) * scale};
        });
        ctx.getInput().setCursorPos(pos[0], pos[1]);
        ctx.waitTicks(3);
    }

    void apply(UnaryOperator<SettingsSnapshot> change) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withSettings(
                change.apply(core.choices().get(ID).settings())))));
        ctx.waitTicks(2);
    }

    private void setEnabled(boolean enabled) {
        on(core -> core.saveAndApply(Map.of(ID, core.choices().get(ID).withEnabled(enabled))));
        on(core -> check(core.lifecycle().state(ID) == (enabled ? FeatureState.ACTIVE : FeatureState.INACTIVE),
                "state after toggle"));
        ctx.waitTicks(2);
    }

    private void on(Consumer<CoreRuntime> assertion) {
        ctx.runOnClient((Minecraft mc) -> assertion.accept(QolUnifiedClient.core()));
    }

    void shot(String name) {
        ctx.waitTicks(3);
        ctx.takeScreenshot("itemtooltip-" + name);
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Check failed: " + message);
        }
    }
}
