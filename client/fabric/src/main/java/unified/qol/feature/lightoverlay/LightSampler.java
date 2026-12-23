package unified.qol.feature.lightoverlay;

import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Reads one section of the loaded client world (light-overlay-v1.md §2). A reading belongs to a <i>space</i>: a block
 * position without collision directly above a block with collision. Never loads or requests a chunk.
 */
final class LightSampler implements LightSections.Sampler {
    private final ClientLevel level;

    LightSampler(ClientLevel level) {
        this.level = level;
    }

    @Override
    public int[] sample(int sectionX, int sectionY, int sectionZ) {
        if (!(level.getChunkSource().getChunk(sectionX, sectionZ, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) {
            return null;
        }
        int[] labels = new int[256];
        int count = 0;
        int limit = level.dimensionType().monsterSpawnBlockLightLimit();
        BlockPos.MutableBlockPos space = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                below.set(sectionX * 16 + x, sectionY * 16 - 1, sectionZ * 16 + z);
                BlockState ground = chunk.getBlockState(below);
                for (int y = 0; y < 16; y++) {
                    space.set(below.getX(), below.getY() + 1, below.getZ());
                    BlockState state = chunk.getBlockState(space);
                    if (!ground.isAir()) {
                        double top = top(ground, below);
                        if (top > 0 && state.getCollisionShape(level, space).isEmpty()) {
                            int block = level.getBrightness(LightLayer.BLOCK, space);
                            int sky = level.getBrightness(LightLayer.SKY, space);
                            boolean hint = block <= limit && state.getFluidState().isEmpty()
                                    && ground.isValidSpawn(level, below, EntityTypes.ZOMBIE);
                            if (count == labels.length) {
                                labels = Arrays.copyOf(labels, count * 2);
                            }
                            labels[count++] = LightLabel.pack(x, y, z, block, sky,
                                    (int) Math.round(16 * Math.min(top, 1)) + layer(state, space), hint);
                        }
                    }
                    ground = state;
                    below.move(Direction.UP);
                }
            }
        }
        return Arrays.copyOf(labels, count);
    }

    /** The top of the collision shape: 1 for a full block, 0.5 for a bottom slab, 0 without collision. */
    private double top(BlockState ground, BlockPos pos) {
        VoxelShape shape = ground.getCollisionShape(level, pos);
        return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
    }

    /** Sixteenths of a thin full-width layer without collision (one snow layer) that would cover the number. */
    private int layer(BlockState state, BlockPos pos) {
        if (state.isAir()) {
            return 0;
        }
        VoxelShape shape = state.getShape(level, pos);
        if (shape.isEmpty() || shape.max(Direction.Axis.Y) > 0.5 || shape.min(Direction.Axis.X) > 0
                || shape.max(Direction.Axis.X) < 1 || shape.min(Direction.Axis.Z) > 0 || shape.max(Direction.Axis.Z) < 1) {
            return 0;
        }
        return (int) Math.ceil(16 * shape.max(Direction.Axis.Y));
    }
}
