package com.senrigan.world;

import com.senrigan.atlas.Noise3;
import com.senrigan.atlas.Rand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.SculkShriekerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

import java.util.Set;

/**
 * The growth of the deep dark, laid while a chunk is drawn: patches over the floors, walls and roofs of caves with veins along their edges.
 * Minecraft lets it creep from block to block afterwards, 256 tries a chunk, and that was a sixth of all the work of making land.
 * About as much of everything here as there.
 */
final class Sculk {
    /** The names of Minecraft's own that this stands in for. */
    static final Set<String> STAND_FOR = Set.of("sculk_patch_deep_dark", "sculk_vein");

    private static final BlockState GROWTH = Blocks.SCULK.defaultBlockState(), SENSOR = Blocks.SCULK_SENSOR.defaultBlockState(), CATALYST = Blocks.SCULK_CATALYST.defaultBlockState(),
            SHRIEKER = Blocks.SCULK_SHRIEKER.defaultBlockState().setValue(SculkShriekerBlock.CAN_SUMMON, true);
    private static final Direction[] SIDES = Direction.values();
    /** Veins by the sides they hold on to (a bit for each side). */
    private static final BlockState[] VEINS = new BlockState[64];

    static {
        for (int m = 1; m < 64; m++) {
            BlockState s = Blocks.SCULK_VEIN.defaultBlockState();
            for (Direction d : SIDES) {
                s = s.setValue(MultifaceBlock.getFaceProperty(d), (m >> d.ordinal() & 1) != 0);
            }
            VEINS[m] = s;
        }
    }

    /** How much of a patch's edge is veins, and how many of each thing stand on a floor. */
    private static final double EDGE = .13, SENSORS = .026, CATALYSTS = .0065, SHRIEKERS = .003;

    private final Noise3 patch;
    private final long seed;

    Sculk(long seed) {
        this.seed = seed;
        patch = new Noise3(seed);
    }

    /** Where it grows: a chunk being drawn, or one that stands already. */
    private interface Den {
        boolean air(int x, int y, int z);

        boolean takes(int x, int y, int z);

        boolean grown(int x, int y, int z);

        void set(int x, int y, int z, BlockState s);

        ChunkAccess chunk();
    }

    void draw(Canvas c, int make) {
        char growth = c.ink.of(GROWTH), gravel = c.ink.of(Blocks.GRAVEL.defaultBlockState());
        grow(new Den() {
            @Override
            public boolean air(int x, int y, int z) {
                return c.number(x, y, z) == Ink.AIR;
            }

            @Override
            public boolean takes(int x, int y, int z) {
                int s = c.number(x, y, z);
                return c.ink.rock(s) != 0 || s == gravel;
            }

            @Override
            public boolean grown(int x, int y, int z) {
                return c.number(x, y, z) == growth;
            }

            @Override
            public void set(int x, int y, int z, BlockState s) {
                c.set(x, y, z, s);
            }

            @Override
            public ChunkAccess chunk() {
                return c.chunk;
            }
        }, c.spots, c.x0, c.z0, c.low, c.peak(), make);
    }

    /** A city in the deep was built after its hall was dug: the same patches go on over its bricks. */
    void creep(ChunkAccess chunk, AtlasMap map) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        Spot[] spots = new Spot[Builder.SIDE * Builder.SIDE];
        for (int k = 0; k < spots.length; k++) {
            spots[k] = map.column(x0 + k % Builder.SIDE - Builder.RIM, z0 + k / Builder.SIDE - Builder.RIM);
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        grow(new Den() {
            private BlockState get(int x, int y, int z) {
                return chunk.getBlockState(at.set(x, y, z));
            }

            @Override
            public boolean air(int x, int y, int z) {
                return get(x, y, z).isAir();
            }

            @Override
            public boolean takes(int x, int y, int z) {
                return get(x, y, z).is(BlockTags.SCULK_REPLACEABLE_WORLD_GEN);
            }

            @Override
            public boolean grown(int x, int y, int z) {
                return get(x, y, z) == GROWTH;
            }

            @Override
            public void set(int x, int y, int z, BlockState s) {
                chunk.setBlockState(at.set(x, y, z), s, false);
            }

            @Override
            public ChunkAccess chunk() {
                return chunk;
            }
        }, spots, x0, z0, chunk.getMinBuildHeight(), 0, map.make);
    }

    private void grow(Den den, Spot[] spots, int x0, int z0, int low, int top, int make) {
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int from = Math.min(top, SenriganBiomes.darkFrom(spots[(z + Builder.RIM) * Builder.SIDE + x + Builder.RIM], make));
                for (int y = from; y > low + 5; y--) {
                    if (den.air(x0 + x, y, z0 + z)) {
                        open(den, x0 + x, y, z0 + z);
                    }
                }
            }
        }
    }

    /** One open block: what lies around it in this chunk is overgrown, or it holds a vein itself. */
    private void open(Den den, int x, int y, int z) {
        int rock = 0;
        for (Direction d : SIDES) {
            int nx = x + d.getStepX(), nz = z + d.getStepZ();
            if (nx >> 4 == x >> 4 && nz >> 4 == z >> 4 && den.takes(nx, y + d.getStepY(), nz)) {
                rock |= 1 << d.ordinal();
            }
        }
        boolean floor = den.grown(x, y - 1, z);
        if (rock == 0 && !floor) {
            return;
        }
        long r = Rand.hash(seed + y, x, z, 11);
        double v = patch.at(x / 11.0, y / 8.0, z / 11.0) + .3 * patch.at(x / 4.0, y / 4.0, z / 4.0) + .1 * (Rand.unit(r) - .5);
        if (v <= 0) {
            if (v > -EDGE && rock != 0) {
                den.set(x, y, z, VEINS[rock]);
            }
            return;
        }
        for (Direction d : SIDES) {
            if ((rock >> d.ordinal() & 1) != 0) {
                den.set(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ(), GROWTH);
            }
        }
        if (floor || (rock & 1) != 0) {
            double u = Rand.unit(Rand.mix(r + 1));
            if (u < SENSORS) {
                thing(den, x, y, z, SENSOR);
            } else if (u < SENSORS + SHRIEKERS) {
                thing(den, x, y, z, SHRIEKER);
            } else if (u < SENSORS + SHRIEKERS + CATALYSTS) {
                thing(den, x, y - 1, z, CATALYST);
            }
        }
    }

    /** A block with a memory of its own: the chunk makes that when it wakes. */
    private static void thing(Den den, int x, int y, int z, BlockState s) {
        den.set(x, y, z, s);
        CompoundTag tag = new CompoundTag();
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        tag.putString("id", "DUMMY");
        den.chunk().setBlockEntityNbt(tag);
    }
}
