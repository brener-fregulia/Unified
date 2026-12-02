package unified.qol.feature.targetinfo;

import unified.qol.core.SettingsSnapshot;
import unified.qol.feature.targetinfo.ToolAdvice.Category;
import unified.qol.feature.targetinfo.ToolAdvice.Probe;
import unified.qol.feature.targetinfo.ToolAdvice.Tier;
import unified.qol.mixin.TrialSpawnerStateDataAccessor;
import unified.qol.mixin.VaultSharedDataAccessor;
import unified.qol.platform.ModNames;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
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
            for (DetailLine line : details(state)) {
                lines.add(text(line));
            }
            for (DetailLine line : trialChambers(mc, level, pos, state)) {
                lines.add(text(line));
            }
        }
        ItemStack contents = ItemStack.EMPTY;
        if (block instanceof net.minecraft.world.level.block.ShulkerBoxBlock) {
            contents = shulkerContents(level, pos);
            if (!contents.isEmpty()) {
                lines.add(Component.translatable(TargetInfoTexts.SHULKER_LAST_SEEN));
            }
        }
        return new TargetView(pos, icon, block.getName(), source, tools, mark, List.copyOf(lines), null, instant,
                contents);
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

    static List<DetailLine> details(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof BeehiveBlock) {
            return BlockDetails.honey(state.getValue(BeehiveBlock.HONEY_LEVEL), BeehiveBlock.MAX_HONEY_LEVELS);
        }
        if (block instanceof RedstoneWireBlock) {
            return BlockDetails.wire(state.getValue(RedstoneWireBlock.POWER));
        }
        if (block instanceof LeverBlock) {
            return BlockDetails.lever(state.getValue(LeverBlock.POWERED));
        }
        if (block instanceof ButtonBlock) {
            return BlockDetails.button(state.getValue(ButtonBlock.POWERED));
        }
        if (block instanceof RedstoneLampBlock) {
            return BlockDetails.lamp(state.getValue(RedstoneLampBlock.LIT));
        }
        if (block instanceof RepeaterBlock) {
            return BlockDetails.repeater(state.getValue(RepeaterBlock.DELAY), state.getValue(DiodeBlock.POWERED),
                    state.getValue(RepeaterBlock.LOCKED));
        }
        if (block instanceof ComparatorBlock) {
            return BlockDetails.comparator(state.getValue(ComparatorBlock.MODE) == ComparatorMode.SUBTRACT,
                    state.getValue(DiodeBlock.POWERED));
        }
        if (block instanceof CropBlock crop) {
            return BlockDetails.growth(crop.getAge(state), crop.getMaxAge());
        }
        if (block instanceof NetherWartBlock) {
            return age(state, NetherWartBlock.AGE);
        }
        if (block instanceof CocoaBlock) {
            return age(state, CocoaBlock.AGE);
        }
        if (block instanceof SweetBerryBushBlock) {
            return age(state, SweetBerryBushBlock.AGE);
        }
        return List.of();
    }

    /**
     * Trial Spawner and Vault (§20): state and Ominous flag from the synced block state; the spawner's mob and the
     * vault's connected players from the synced block entity, when it is loaded and of the expected type. Never the
     * integrated server's objects, never a time.
     */
    private static List<DetailLine> trialChambers(Minecraft mc, Level level, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        if (block instanceof TrialSpawnerBlock) {
            Object mob = null;
            if (level.getBlockEntity(pos) instanceof TrialSpawnerBlockEntity spawner) {
                mob = ((TrialSpawnerStateDataAccessor) spawner.getTrialSpawner().getStateData())
                        .qolUnified$nextSpawnData()
                        .flatMap(data -> data.entityToSpawn().getString("id"))
                        .map(Identifier::tryParse)
                        .flatMap(BuiltInRegistries.ENTITY_TYPE::getOptional)
                        .map(EntityType::getDescription)
                        .orElse(null);
            }
            return TrialChambers.spawner(state.getValue(TrialSpawnerBlock.STATE).getSerializedName(),
                    state.getValue(TrialSpawnerBlock.OMINOUS), mob);
        }
        if (block instanceof VaultBlock) {
            String name = state.getValue(VaultBlock.STATE).getSerializedName();
            Set<UUID> connected = level.getBlockEntity(pos) instanceof VaultBlockEntity vault
                    ? ((VaultSharedDataAccessor) vault.getSharedData()).qolUnified$connectedPlayers() : null;
            return TrialChambers.vault(name, state.getValue(VaultBlock.OMINOUS), TrialChambers.eligibility(
                    TrialChambers.VaultPhase.of(name), connected, mc.player.getUUID()));
        }
        return List.of();
    }

    private static List<DetailLine> age(BlockState state, IntegerProperty property) {
        int max = property.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
        return BlockDetails.growth(state.getValue(property), max);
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
        Component name = entity.getName();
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
        return new TargetView(null, icon, name, source, List.of(), ToolAdvice.Mark.NONE, List.copyOf(lines), health,
                false);
    }

    /**
     * Tame status from the synced flag of each family, owner UUID only where the type syncs it (§19). The horse
     * family keeps its owner in a server-only field, so its reference is null on the client and only "Tamed" shows.
     * Other {@link OwnableEntity} types count as owned only when a reference reached the client.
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
        Optional<UUID> owner = Optional.ofNullable(reference).map(EntityReference::getUUID);
        Level level = mc.level;
        ClientPacketListener connection = mc.getConnection();
        TameOwnership.State state = TameOwnership.of(tame, owner, id -> OWNER_NAMES.resolve(id,
                live -> liveName(mc, level, connection, reference, live),
                stored -> mc.services().nameToIdCache().get(stored).map(NameAndId::name).orElse(null)));
        return switch (state) {
            case TameOwnership.Owned owned -> Component.translatable(TargetInfoTexts.OWNER, owned.name());
            case TameOwnership.OwnerUnavailable unavailable ->
                    Component.translatable(TargetInfoTexts.TAMED_OWNER_UNAVAILABLE);
            case TameOwnership.Tamed tamed -> Component.translatable(TargetInfoTexts.TAMED);
            case TameOwnership.Wild wild -> null;
        };
    }

    /** The local player, an owner entity loaded on this client, or the player list; never a network lookup. */
    private static String liveName(Minecraft mc, Level level, ClientPacketListener connection,
            EntityReference<LivingEntity> reference, UUID id) {
        if (mc.player != null && id.equals(mc.player.getUUID())) {
            return mc.player.getGameProfile().name();
        }
        LivingEntity loaded = reference.getEntity(level, LivingEntity.class);
        if (loaded instanceof Player player) {
            return player.getGameProfile().name();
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
