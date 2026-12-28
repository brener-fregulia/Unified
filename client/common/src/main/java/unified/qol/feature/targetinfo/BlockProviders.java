package unified.qol.feature.targetinfo;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CauldronBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LavaCauldronBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.SpawnerBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.VaultBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import unified.qol.core.era.EraClient;
import unified.qol.mixin.BaseSpawnerAccessor;
import unified.qol.mixin.TrialSpawnerStateDataAccessor;
import unified.qol.mixin.VaultSharedDataAccessor;
import unified.server.common.era.EraSaves;

/**
 * The block providers of Target Info (target-info-v1.md §6, §20, §21): one small reader per block family, checked in
 * order, the first matching family wins. Each reader only reads what the client already has (the synced block state,
 * or a synced block entity through a read-only accessor) and hands plain values to the pure {@link BlockDetails} and
 * {@link TrialChambers}. Nothing is created, initialized or mutated; a missing block entity omits its rows.
 */
final class BlockProviders {
    /**
     * What a reader may use: the client level and the targeted state; {@code self} is the local player's UUID;
     * {@code progress} whether server block progress may be asked for (TI-B1 setting).
     */
    record Context(Level level, BlockPos pos, BlockState state, UUID self, boolean progress) {
    }

    private record Entry(Class<? extends Block> family, Function<Context, List<DetailLine>> reader) {
    }

    private static final List<Entry> ENTRIES = List.of(
            new Entry(BeehiveBlock.class, c -> BlockDetails.honey(c.state().getValue(BeehiveBlock.HONEY_LEVEL),
                    BeehiveBlock.MAX_HONEY_LEVELS)),
            new Entry(EraClient.REDSTONE_WIRE, c -> BlockDetails.wire(c.state().getValue(BlockStateProperties.POWER))),
            new Entry(LeverBlock.class, c -> BlockDetails.lever(c.state().getValue(LeverBlock.POWERED))),
            new Entry(ButtonBlock.class, c -> BlockDetails.button(c.state().getValue(ButtonBlock.POWERED))),
            new Entry(RedstoneLampBlock.class, c -> BlockDetails.lamp(c.state().getValue(RedstoneLampBlock.LIT))),
            new Entry(RepeaterBlock.class, c -> BlockDetails.repeater(c.state().getValue(RepeaterBlock.DELAY),
                    c.state().getValue(DiodeBlock.POWERED), c.state().getValue(RepeaterBlock.LOCKED))),
            new Entry(ComparatorBlock.class, c -> BlockDetails.comparator(
                    c.state().getValue(ComparatorBlock.MODE) == ComparatorMode.SUBTRACT,
                    c.state().getValue(DiodeBlock.POWERED))),
            new Entry(CropBlock.class, c -> BlockDetails.growth(((CropBlock) c.state().getBlock()).getAge(c.state()),
                    ((CropBlock) c.state().getBlock()).getMaxAge())),
            new Entry(NetherWartBlock.class, c -> age(c.state(), NetherWartBlock.AGE)),
            new Entry(CocoaBlock.class, c -> age(c.state(), CocoaBlock.AGE)),
            new Entry(SweetBerryBushBlock.class, c -> age(c.state(), SweetBerryBushBlock.AGE)),
            new Entry(NoteBlock.class, BlockProviders::noteBlock),
            new Entry(ComposterBlock.class, c -> BlockDetails.composter(c.state().getValue(ComposterBlock.LEVEL))),
            new Entry(HopperBlock.class, c -> BlockDetails.hopper(c.state().getValue(HopperBlock.ENABLED))),
            new Entry(LayeredCauldronBlock.class, c -> BlockDetails.cauldronLevel(
                    c.state().getValue(LayeredCauldronBlock.LEVEL), LayeredCauldronBlock.MAX_FILL_LEVEL)),
            new Entry(LavaCauldronBlock.class, c -> BlockDetails.cauldronFull()),
            new Entry(CauldronBlock.class, c -> BlockDetails.cauldronEmpty()),
            new Entry(TntBlock.class, c -> BlockDetails.tnt(c.state().getValue(TntBlock.UNSTABLE))),
            new Entry(LecternBlock.class, c -> BlockDetails.lectern(c.state().getValue(LecternBlock.HAS_BOOK))),
            new Entry(JukeboxBlock.class, c -> BlockDetails.jukebox(c.state().getValue(JukeboxBlock.HAS_RECORD))),
            new Entry(SpawnerBlock.class, BlockProviders::mobSpawner),
            new Entry(TrialSpawnerBlock.class, BlockProviders::trialSpawner),
            new Entry(VaultBlock.class, BlockProviders::vault),
            new Entry(AbstractFurnaceBlock.class, c -> List.of()),
            new Entry(BrewingStandBlock.class, c -> List.of()));

    private BlockProviders() {
    }

    static List<DetailLine> lines(Context context) {
        Block block = context.state().getBlock();
        for (Entry entry : ENTRIES) {
            if (entry.family().isInstance(block)) {
                List<DetailLine> lines = entry.reader().apply(context);
                if (!context.progress() || !wantsProgress(context.state())) {
                    return lines;
                }
                Optional<unified.protocol.capability.BlockProgress> server = ServerBlockProgress.INSTANCE.lookup(
                        context.level(), context.pos(), context.state(), TargetInfoRenderer.resolutions());
                if (server.isEmpty()) {
                    return lines; // the client-synced rows alone, as without a companion
                }
                List<DetailLine> all = new java.util.ArrayList<>(lines);
                all.addAll(BlockProgressLines.of(server.get(), context.level().getGameTime(),
                        context.level().tickRateManager().tickrate()));
                return all;
            }
        }
        return List.of();
    }

    /**
     * The cheap client gate before any block-progress query (TI-D2 §6): a lit furnace, any brewing stand, beehive or
     * comparator, a lectern holding a book. An unlit furnace or an empty lectern is never asked about.
     */
    static boolean wantsProgress(BlockState state) {
        Block block = state.getBlock();
        return block instanceof AbstractFurnaceBlock && state.getValue(AbstractFurnaceBlock.LIT)
                || block instanceof BrewingStandBlock || block instanceof BeehiveBlock
                || block instanceof ComparatorBlock
                || block instanceof LecternBlock && state.getValue(LecternBlock.HAS_BOOK);
    }

    private static List<DetailLine> age(BlockState state, IntegerProperty property) {
        int max = 0;
        for (int value : property.getPossibleValues()) {
            max = Math.max(max, value);
        }
        return BlockDetails.growth(state.getValue(property), max);
    }

    /** Note and instrument from the block state (§21.2); the note only matters for tunable instruments. */
    private static List<DetailLine> noteBlock(Context c) {
        NoteBlockInstrument instrument = c.state().getValue(NoteBlock.INSTRUMENT);
        return BlockDetails.note(c.state().getValue(NoteBlock.NOTE), instrument.getSerializedName(),
                instrument.isTunable());
    }

    /**
     * Regular mob spawner (§21.1): the synced {@code SpawnData} id, read without creating anything. No block entity:
     * no row; a block entity without a usable id: "unknown". The spawn delay is not shown: the client counts it down
     * on its own, so it is not authoritative.
     */
    private static List<DetailLine> mobSpawner(Context c) {
        if (!(c.level().getBlockEntity(c.pos()) instanceof SpawnerBlockEntity spawner)) {
            return List.of();
        }
        SpawnData data = ((BaseSpawnerAccessor) spawner.getSpawner()).qolUnified$nextSpawnData();
        return BlockDetails.spawner(data == null ? null : mobName(data.entityToSpawn()));
    }

    /** Trial spawner (§20): unchanged from TP2. */
    private static List<DetailLine> trialSpawner(Context c) {
        Object mob = null;
        if (c.level().getBlockEntity(c.pos()) instanceof TrialSpawnerBlockEntity spawner) {
            mob = ((TrialSpawnerStateDataAccessor) EraSaves.trialState(spawner.getTrialSpawner()))
                    .qolUnified$nextSpawnData()
                    .map(data -> mobName(data.entityToSpawn()))
                    .orElse(null);
        }
        String state = c.state().getValue(TrialSpawnerBlock.STATE).getSerializedName();
        // Only in the cooldown state, and only with a negotiated companion (§22); otherwise TP2's lines alone.
        DetailLine cooldown = TrialChambers.SpawnerPhase.of(state) == TrialChambers.SpawnerPhase.COOLDOWN
                ? ServerCooldowns.INSTANCE.line(c.level(), c.pos(), c.state(), TargetInfoRenderer.resolutions())
                : null;
        return TrialChambers.spawner(state, c.state().getValue(TrialSpawnerBlock.OMINOUS), mob, cooldown);
    }

    /** Vault (§20): unchanged from TP2. */
    private static List<DetailLine> vault(Context c) {
        String name = c.state().getValue(VaultBlock.STATE).getSerializedName();
        Set<UUID> connected = c.level().getBlockEntity(c.pos()) instanceof VaultBlockEntity vault
                ? ((VaultSharedDataAccessor) vault.getSharedData()).qolUnified$connectedPlayers() : null;
        return TrialChambers.vault(name, c.state().getValue(VaultBlock.OMINOUS),
                TrialChambers.eligibility(TrialChambers.VaultPhase.of(name), connected, c.self()));
    }

    /** The localized name of a registered entity type named by a spawn tag's {@code id}, or null. */
    private static Component mobName(CompoundTag entity) {
        Optional<EntityType<?>> type = EraSaves.string(entity, "id")
                .map(Identifier::tryParse)
                .flatMap(BuiltInRegistries.ENTITY_TYPE::getOptional);
        return type.map(EntityType::getDescription).orElse(null);
    }
}
