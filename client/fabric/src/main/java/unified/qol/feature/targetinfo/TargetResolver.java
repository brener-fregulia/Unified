package unified.qol.feature.targetinfo;

import unified.qol.core.SettingsSnapshot;
import unified.qol.feature.targetinfo.ToolAdvice.Category;
import unified.qol.feature.targetinfo.ToolAdvice.Probe;
import unified.qol.feature.targetinfo.ToolAdvice.Tier;
import unified.qol.platform.ModNames;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import unified.protocol.capability.ShulkerBoxSummary;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Builds a {@link TargetView} from the crosshair target vanilla already computed ({@code Minecraft.hitResult}); it
 * never casts a ray of its own. Stable per-block-state answers (tool probes) are kept in a small bounded cache.
 */
final class TargetResolver {
    private static final int CACHE_SIZE = 256;
    /** Owner names learned this connection (§19); cleared by {@link TargetInfoHooks} on join and disconnect. */
    static final OwnerNames OWNER_NAMES = new OwnerNames();

    /** Vanilla tools per category, by tier; probed with the game's own checks, never matched by name. */
    private static final Map<Category, Map<Tier, ItemStack>> TOOLS = new EnumMap<>(Category.class);

    static {
        tools(Category.PICKAXE, Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.COPPER_PICKAXE, Items.IRON_PICKAXE,
                Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE);
        tools(Category.AXE, Items.WOODEN_AXE, Items.STONE_AXE, Items.COPPER_AXE, Items.IRON_AXE, Items.DIAMOND_AXE,
                Items.NETHERITE_AXE);
        tools(Category.SHOVEL, Items.WOODEN_SHOVEL, Items.STONE_SHOVEL, Items.COPPER_SHOVEL, Items.IRON_SHOVEL,
                Items.DIAMOND_SHOVEL, Items.NETHERITE_SHOVEL);
        tools(Category.HOE, Items.WOODEN_HOE, Items.STONE_HOE, Items.COPPER_HOE, Items.IRON_HOE, Items.DIAMOND_HOE,
                Items.NETHERITE_HOE);
        tools(Category.SWORD, Items.WOODEN_SWORD, Items.STONE_SWORD, Items.COPPER_SWORD, Items.IRON_SWORD,
                Items.DIAMOND_SWORD, Items.NETHERITE_SWORD);
        Map<Tier, ItemStack> shears = new EnumMap<>(Tier.class);
        shears.put(Tier.WOODEN, new ItemStack(Items.SHEARS));
        TOOLS.put(Category.SHEARS, shears);
    }

    private static void tools(Category category, Item... byTier) {
        Map<Tier, ItemStack> map = new EnumMap<>(Tier.class);
        for (Tier tier : Tier.values()) {
            map.put(tier, new ItemStack(byTier[tier.ordinal()]));
        }
        TOOLS.put(category, map);
    }

    private final Map<BlockState, List<Probe>> probes = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<BlockState, List<Probe>> eldest) {
            return size() > CACHE_SIZE;
        }
    };
    private final Map<String, Component> modNames = new HashMap<>();
    private Level cachedLevel;

    static ItemStack toolIcon(ToolAdvice.Recommendation recommendation) {
        Map<Tier, ItemStack> tiers = TOOLS.get(recommendation.category());
        return tiers.get(recommendation.tier() == null ? Tier.WOODEN : recommendation.tier());
    }

    /** The view for the current target, or {@code null} when there is nothing to show. */
    TargetView resolve(Minecraft mc, SettingsSnapshot settings) {
        Level level = mc.level;
        HitResult hit = mc.hitResult;
        if (level == null || mc.player == null || hit == null) {
            return null;
        }
        if (level != cachedLevel) {
            // A new world or server may come with different data packs (tags, tool components).
            probes.clear();
            cachedLevel = level;
        }
        if (hit.getType() == HitResult.Type.BLOCK && hit instanceof BlockHitResult blockHit) {
            if (!settings.getBoolean(TargetInfoSettings.SHOW_BLOCKS)) {
                return null;
            }
            BlockPos pos = blockHit.getBlockPos();
            BlockState state = level.getBlockState(pos);
            return state.isAir() ? null : block(mc, level, pos.immutable(), state, settings);
        }
        if (hit.getType() == HitResult.Type.ENTITY && hit instanceof EntityHitResult entityHit) {
            if (!settings.getBoolean(TargetInfoSettings.SHOW_ENTITIES) || entityHit.getEntity() == null) {
                return null;
            }
            return entity(mc, entityHit.getEntity(), settings);
        }
        return null;
    }

    // ---- Blocks ----

    private TargetView block(Minecraft mc, Level level, BlockPos pos, BlockState state, SettingsSnapshot settings) {
        Block block = state.getBlock();
        ItemStack icon = state.getCloneItemStack(level, pos, false);
        if (icon.isEmpty()) {
            icon = new ItemStack(block.asItem());
        }
        float hardness = state.getDestroySpeed(level, pos);
        boolean instant = hardness <= 0.0f; // 0: instant; -1: unbreakable, where no tool helps either
        Component source = settings.getBoolean(TargetInfoSettings.SHOW_SOURCE)
                ? modName(BuiltInRegistries.BLOCK.getKey(block).getNamespace()) : null;

        List<ItemStack> tools = List.of();
        ToolAdvice.Mark mark = ToolAdvice.Mark.NONE;
        List<Component> lines = new ArrayList<>();
        if (settings.getBoolean(TargetInfoSettings.SHOW_TOOLS)) {
            ItemStack held = mc.player.getMainHandItem();
            ToolAdvice.Advice advice = ToolAdvice.evaluate(probes(state), instant,
                    state.requiresCorrectToolForDrops(), held.isCorrectToolForDrops(state),
                    held.getDestroySpeed(state) > 1.0f);
            tools = advice.tools().stream().map(TargetResolver::toolIcon).toList();
            mark = advice.mark();
            if (advice.requirement() != null) {
                lines.add(Component.translatable(TargetInfoTexts.REQUIRES,
                        toolIcon(advice.requirement()).getHoverName()));
            }
        }
        if (settings.getBoolean(TargetInfoSettings.SHOW_BLOCK_DETAILS)) {
            for (DetailLine line : BlockProviders.lines(
                    new BlockProviders.Context(level, pos, state, mc.player.getUUID(),
                            settings.getBoolean(TargetInfoSettings.SHOW_BLOCK_PROGRESS)))) {
                lines.add(text(line));
            }
        }
        ItemStack contents = ItemStack.EMPTY;
        TargetView.Bars bars = null;
        if (block instanceof net.minecraft.world.level.block.ShulkerBoxBlock) {
            ServerShulkerSummaries.Lookup server = ServerShulkerSummaries.INSTANCE.lookup(level, pos, state,
                    TargetInfoRenderer.resolutions());
            switch (server.kind()) {
                case AUTHORITATIVE -> {
                    // The server's current summary (SC8): it always wins over the last-seen snapshot.
                    ShulkerBoxSummary summary = server.summary();
                    contents = authoritativeIcon(summary, shulkerIconSource());
                    lines.add(summary.isEmpty() ? Component.translatable(TargetInfoTexts.SHULKER_EMPTY)
                            : Component.translatable(TargetInfoTexts.SHULKER_CONTENTS, summary.usedSlots(),
                                    summary.totalSlots(), summary.totalItems()));
                    bars = bars(summary);
                }
                case DENIED -> {
                    // Withheld by the server: nothing about the contents, not even the snapshot.
                }
                case NONE -> {
                    contents = shulkerContents(level, pos);
                    if (!contents.isEmpty()) {
                        lines.add(Component.translatable(TargetInfoTexts.SHULKER_LAST_SEEN));
                    }
                }
            }
        }
        return new TargetView(pos, icon, block.getName(), source, tools, mark, List.copyOf(lines), null, instant,
                contents, bars);
    }

    /**
     * The icon of an authoritative summary: the first occupied or the predominant item, by the player's Shulker
     * Preview choice. The server sends item ids only (no components), so the icon is the plain item.
     */
    static ItemStack authoritativeIcon(ShulkerBoxSummary summary, String source) {
        if (summary.isEmpty()) {
            return ItemStack.EMPTY;
        }
        unified.protocol.NamespacedId id = unified.qol.feature.shulkerpreview.ShulkerPreviewSettings.PREDOMINANT
                .equals(source) ? summary.predominantItem() : summary.firstItem();
        return net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getOptional(net.minecraft.resources.Identifier.tryParse(id.toString()))
                .map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    /** Shulker Preview's slot-overlay bars for a summary (13 px, the bundle rule). */
    static TargetView.Bars bars(ShulkerBoxSummary summary) {
        if (summary.isEmpty()) {
            return null;
        }
        int width = unified.qol.feature.shulkerpreview.ShulkerSummary.BAR_WIDTH;
        return new TargetView.Bars(
                unified.qol.feature.shulkerpreview.ShulkerSummary.barWidth(summary.capacityFraction(), width),
                summary.full(),
                unified.qol.feature.shulkerpreview.ShulkerSummary.barWidth(summary.slotFraction(), width));
    }

    /**
     * A placed box's representative item from its last-seen snapshot, chosen with Shulker Preview's own rule and the
     * player's Shulker Preview preference (first occupied slot by default); empty when unknown or empty.
     */
    static ItemStack shulkerContents(Level level, BlockPos pos) {
        var summary = ShulkerSnapshots.lastSeen(level, pos);
        if (summary == null || summary.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack icon = summary.iconStack(shulkerIconSource());
        return icon == null ? ItemStack.EMPTY : icon;
    }

    /** The player's Shulker Preview {@code slot_icon_source} choice, stored even while that feature is off. */
    static String shulkerIconSource() {
        try {
            return unified.qol.QolUnifiedClient.core().choices()
                    .get(unified.qol.feature.shulkerpreview.ShulkerPreviewSettings.ID).settings()
                    .getEnum(unified.qol.feature.shulkerpreview.ShulkerPreviewSettings.SLOT_ICON_SOURCE);
        } catch (RuntimeException e) {
            return unified.qol.feature.shulkerpreview.ShulkerPreviewSettings.FIRST_OCCUPIED;
        }
    }

    private List<Probe> probes(BlockState state) {
        List<Probe> cached = probes.get(state);
        if (cached != null) {
            return cached;
        }
        List<Probe> result = new ArrayList<>(Category.values().length);
        for (Category category : Category.values()) {
            Map<Tier, ItemStack> tiers = TOOLS.get(category);
            ItemStack best = category == Category.SHEARS ? tiers.get(Tier.WOODEN) : tiers.get(Tier.NETHERITE);
            Tier minimum = null;
            for (Map.Entry<Tier, ItemStack> entry : tiers.entrySet()) {
                if (entry.getValue().isCorrectToolForDrops(state)) {
                    minimum = entry.getKey();
                    break;
                }
            }
            result.add(new Probe(category, best.getDestroySpeed(state) > 1.0f, minimum));
        }
        List<Probe> list = List.copyOf(result);
        probes.put(state, list);
        return list;
    }

    // ---- Entities ----

    private TargetView entity(Minecraft mc, Entity entity, SettingsSnapshot settings) {
        if (entity instanceof Player player) {
            // Privacy (Q-TI7): a player's name only.
            return new TargetView(null, ItemStack.EMPTY, player.getName(), null, List.of(), ToolAdvice.Mark.NONE,
                    List.of(), null, false);
        }
        Component source = settings.getBoolean(TargetInfoSettings.SHOW_SOURCE)
                ? modName(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace()) : null;
        List<Component> lines = new ArrayList<>();
        ItemStack icon = ItemStack.EMPTY;
        Component name = entityName(entity);
        EntityDetails.Health health = null;
        if (entity instanceof ItemEntity item) {
            ItemStack stack = item.getItem();
            icon = stack;
            name = stack.getHoverName();
            if (stack.getCount() > 1) {
                lines.add(Component.translatable(TargetInfoTexts.COUNT, stack.getCount()));
            }
        }
        if (entity instanceof LivingEntity living && settings.getBoolean(TargetInfoSettings.SHOW_HEALTH)) {
            health = EntityDetails.health(living.getHealth(), living.getMaxHealth());
        }
        if (entity instanceof OwnableEntity ownable && settings.getBoolean(TargetInfoSettings.SHOW_OWNER)) {
            Component line = ownerLine(mc, entity, ownable);
            if (line != null) {
                lines.add(line);
            }
        }
        if (entity instanceof LivingEntity living && settings.getBoolean(TargetInfoSettings.SHOW_ENTITY_DETAILS)) {
            for (DetailLine line : EntityProviders.lines(living)) {
                lines.add(text(line));
            }
            for (DetailLine line : timerLines(entity, settings.getBoolean(TargetInfoSettings.SHOW_ENTITY_TIMERS))) {
                lines.add(text(line));
            }
        }
        // One QUERY for this entity's owner and timers when both ask (TI-E1); nothing when neither does.
        EntityQueries.flush();
        return new TargetView(null, icon, name, source, List.of(), ToolAdvice.Mark.NONE, List.copyOf(lines), health,
                false);
    }

    /**
     * The title of a non-player entity (BUG-TI-02): a custom name with visible text wins; an absent, empty or
     * whitespace-only one falls back to the localized entity-type name (vanilla translation, no catalog of ours).
     */
    static Component entityName(Entity entity) {
        Component custom = entity.getCustomName();
        if (custom != null && EntityDetails.hasVisibleText(custom.getString())) {
            return entity.getName();
        }
        Component type = entity.getType().getDescription();
        return EntityDetails.hasVisibleText(type.getString()) ? type : Component.literal(
                BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath());
    }

    /**
     * Age lock from the synced vanilla flag (no companion needed), then the companion's timers (§27) when the setting
     * is on and the mob can have any: an ageable mob, or a zombie villager being cured. Nothing else is ever asked.
     */
    private static List<DetailLine> timerLines(Entity entity, boolean timers) {
        boolean synced = entity instanceof net.minecraft.world.entity.AgeableMob mob && mob.isAgeLocked();
        java.util.Optional<unified.protocol.capability.EntityTimers> server = java.util.Optional.empty();
        if (timers && (entity instanceof net.minecraft.world.entity.AgeableMob
                || entity instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zombie
                        && zombie.isConverting())) {
            server = ServerTimers.INSTANCE.lookup(entity, TargetInfoRenderer.resolutions());
        }
        List<DetailLine> lines = new ArrayList<>(EntityTimerLines.ageLocked(
                synced || server.map(unified.protocol.capability.EntityTimers::ageLocked).orElse(false)));
        if (server.isPresent()) {
            EntityTimerLines.Lay lay = entity instanceof net.minecraft.world.entity.animal.chicken.Chicken
                    ? EntityTimerLines.Lay.EGG
                    : entity instanceof net.minecraft.world.entity.animal.armadillo.Armadillo
                            ? EntityTimerLines.Lay.SCUTE : EntityTimerLines.Lay.NONE;
            lines.addAll(EntityTimerLines.of(server.get(), lay, synced, entity.level().getGameTime(),
                    entity.level().tickRateManager().tickrate()));
        }
        return lines;
    }

    /**
     * Tame status from the synced flag of each family, owner UUID only where the type syncs it (§19). Local sources
     * come first; only when they cannot name the owner (the horse family never syncs one) is the server asked through
     * {@code unified:entity_owner} (TI-O1, §25), and only for a tamed animal with a granting session. Without an
     * answer the TP1 wording stays: "Tamed" for the horse family, "Tamed (owner name unavailable)" otherwise.
     */
    private static Component ownerLine(Minecraft mc, Entity entity, OwnableEntity ownable) {
        EntityReference<LivingEntity> reference = ownable.getOwnerReference();
        boolean tame = switch (entity) {
            case TamableAnimal tamable -> tamable.isTame();
            // Camels (and camel husks) need no taming: Camel.isTamed() always returns true, so it says nothing.
            case Camel camel -> false;
            case AbstractHorse horse -> horse.isTamed();
            default -> reference != null;
        };
        if (!tame) {
            return null; // never a query for a wild animal
        }
        Level level = mc.level;
        ClientPacketListener connection = mc.getConnection();
        java.util.function.Function<UUID, String> local = id -> OWNER_NAMES.resolve(id,
                live -> liveName(mc, level, connection, reference, live),
                stored -> mc.services().nameToIdCache().get(stored).map(NameAndId::name).orElse(null));
        Optional<UUID> owner = Optional.ofNullable(reference).map(EntityReference::getUUID);
        String localName = owner.map(local).orElse(null);
        if (localName == null && (entity instanceof TamableAnimal || entity instanceof AbstractHorse)) {
            Optional<unified.protocol.capability.EntityOwner> server = ServerOwners.INSTANCE.lookup(entity,
                    TargetInfoRenderer.resolutions());
            if (server.isPresent() && server.get().owned()) {
                unified.protocol.capability.EntityOwner answer = server.get();
                owner = Optional.of(answer.owner());
                // Local sources first for the server's UUID too; then the server's name (already learned).
                localName = local.apply(answer.owner());
                if (localName == null) {
                    localName = answer.name();
                }
            }
        }
        String name = localName;
        TameOwnership.State state = TameOwnership.of(true, owner, id -> name);
        return switch (state) {
            case TameOwnership.Owned owned -> Component.translatable(TargetInfoTexts.OWNER, owned.name());
            case TameOwnership.OwnerUnavailable unavailable ->
                    Component.translatable(TargetInfoTexts.TAMED_OWNER_UNAVAILABLE);
            case TameOwnership.Tamed tamed -> Component.translatable(TargetInfoTexts.TAMED);
            case TameOwnership.Wild wild -> null;
        };
    }

    /** The local player, a player or owner entity loaded on this client, or the player list; never a network lookup. */
    private static String liveName(Minecraft mc, Level level, ClientPacketListener connection,
            EntityReference<LivingEntity> reference, UUID id) {
        if (mc.player != null && id.equals(mc.player.getUUID())) {
            return mc.player.getGameProfile().name();
        }
        Player player = level == null ? null : level.getPlayerByUUID(id);
        if (player != null) {
            return player.getGameProfile().name();
        }
        LivingEntity loaded = reference != null && reference.getUUID().equals(id)
                ? reference.getEntity(level, LivingEntity.class) : null;
        if (loaded instanceof Player p) {
            return p.getGameProfile().name();
        }
        if (loaded != null) {
            return loaded.getName().getString();
        }
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(id);
        return info == null ? null : info.getProfile().name();
    }

    // ---- Shared ----

    private Component modName(String namespace) {
        return modNames.computeIfAbsent(namespace, ns -> Component.literal(ModNames.displayName(ns)));
    }

    static Component text(DetailLine line) {
        Object[] args = line.args().stream()
                .map(a -> a instanceof DetailLine nested ? text(nested) : a).toArray();
        return Component.translatable(line.key(), args);
    }
}
