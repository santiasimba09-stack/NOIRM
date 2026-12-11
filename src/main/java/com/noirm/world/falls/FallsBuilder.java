package com.noirm.world.falls;

import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.master.MasterData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Builds the Falls of Truth around {@code origin} (the floor), in code like the sanctuary, clipped to {@code clip} so
 * world generation can build it a chunk at a time.
 *
 * <pre>
 *     ▲▲▲▲▲▲▲▲▲ tall cliff ▲▲▲▲▲▲▲▲▲      a curtain of water five wide falls from a stone lip at the top;
 *     ▲▲▲▲▲▲▲ ░hollow░ ▲▲▲▲▲▲▲▲▲▲▲      behind it a hollow with a soul lantern (swim through to sit there)
 *     ▲▲▲▲▲▲▲ ║║║║║ ▲▲▲▲▲▲▲▲▲▲▲▲▲      the curtain (falling water)
 *       ~~~~~~ ~[▣]~ ~~~~~~             the pool; the seat [▣] faces the falls three blocks off
 *        ~~~~~~ ▫ ~~~~~~      ┌───┐    stepping stones; Taiko (T) by the shore; his hut to the east
 *     ●   ═╤═══════╤═   T    │ ◘ │    with the drums (◘); a sacred rope on two posts; boulders and lanterns
 *          path          ●   └───┘
 * </pre>
 */
public final class FallsBuilder {
    public static final int RADIUS = 12;
    /** The curtain's row and half width; the cliff's height above the floor. */
    public static final int CURTAIN_Z = -8, CURTAIN_HALF = 2, CLIFF_HEIGHT = 17;
    /** The pool's centre and size; the seat's centre. */
    public static final int POOL_Z = -5;
    public static final double POOL_RX = 6.2, POOL_RZ = 3.6;
    public static final int SEAT_Z = -5;
    /** Where Taiko stands; his hut's centre. */
    public static final int MASTER_X = 4, MASTER_Z = -1, HUT_X = 9, HUT_Z = 2;
    public static final ResourceLocation TAIKO = Noirm.id("taiko");

    private FallsBuilder() {}

    public static BoundingBox box(BlockPos origin) {
        int r = RADIUS + 3;
        return new BoundingBox(origin.getX() - r, origin.getY() - 1, origin.getZ() - r, origin.getX() + r, origin.getY() + CLIFF_HEIGHT + 3,
                origin.getZ() + r);
    }

    public static BoundingBox fullBox(BlockPos origin) {
        int r = RADIUS + 3;
        return new BoundingBox(origin.getX() - r, origin.getY() - 12, origin.getZ() - r, origin.getX() + r, origin.getY() + CLIFF_HEIGHT + 6,
                origin.getZ() + r);
    }

    public static BlockPos masterPos(BlockPos origin) {
        return origin.offset(MASTER_X, 0, MASTER_Z);
    }

    /** The seat's centre (where you meditate, facing the falls). */
    public static BlockPos seat(BlockPos origin) {
        return origin.offset(0, 0, SEAT_Z);
    }

    public static double pool(int dx, int dz) {
        double x = dx / POOL_RX, z = (dz - POOL_Z) / POOL_RZ;
        return x * x + z * z;
    }

    public static void build(ServerLevelAccessor level, BoundingBox clip, BlockPos origin, long seed, boolean master) {
        Canvas c = new Canvas(level, clip, origin, seed);
        ground(c);
        pool(c);
        cliff(c);
        seat(c);
        rope(c);
        hut(c);
        boulders(c);
        plants(c);
        if (master && clip.isInside(masterPos(origin))) {
            spawnTaiko(level, origin);
        }
    }

    // ---------------------------------------------------------------- the ground and the pool

    private static void ground(Canvas c) {
        int r = RADIUS + 3;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > RADIUS + 2.5) {
                    continue;
                }
                for (int dy = 0; dy <= CLIFF_HEIGHT + 3; dy++) {
                    c.set(dx, dy, dz, Blocks.AIR.defaultBlockState());
                }
                for (int dy = -2; dy >= -10 && c.inside(dx, dy, dz); dy--) {
                    BlockState below = c.get(dx, dy, dz);
                    if (below.isAir() || !below.getFluidState().isEmpty() || below.canBeReplaced()) {
                        c.set(dx, dy, dz, dy >= -4 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState());
                    }
                }
                double h = c.hash(dx, 0, dz, 1);
                BlockState floor;
                if (Math.abs(dx) <= 1 && dz >= 1) {
                    floor = (h < 0.6 ? Blocks.MOSSY_COBBLESTONE : h < 0.85 ? Blocks.COBBLESTONE : Blocks.GRAVEL).defaultBlockState();
                } else if (pool(dx, dz) <= 2.2) {
                    floor = (h < 0.45 ? Blocks.MOSSY_COBBLESTONE : h < 0.7 ? Blocks.STONE : h < 0.88 ? Blocks.GRAVEL : Blocks.ANDESITE).defaultBlockState();
                } else {
                    floor = (h < 0.6 ? Blocks.GRASS_BLOCK : h < 0.82 ? Blocks.MOSS_BLOCK : h < 0.93 ? Blocks.COARSE_DIRT : Blocks.MOSSY_COBBLESTONE)
                            .defaultBlockState();
                }
                c.set(dx, -1, dz, d <= RADIUS ? floor : Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }
    }

    /** The pool: three deep under the falls, two elsewhere, a dark bed, a mossy rim, lily pads at the edge. */
    private static void pool(Canvas c) {
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = POOL_Z - 5; dz <= POOL_Z + 5; dz++) {
                double p = pool(dx, dz);
                if (p <= 1.0) {
                    int depth = dz <= POOL_Z - 2 ? 3 : 2;
                    for (int dy = -1; dy >= -depth; dy--) {
                        c.set(dx, dy, dz, Blocks.WATER.defaultBlockState());
                    }
                    double h = c.hash(dx, -4, dz, 2);
                    c.set(dx, -depth - 1, dz, (h < 0.4 ? Blocks.GRAVEL : h < 0.75 ? Blocks.CLAY : Blocks.DEEPSLATE).defaultBlockState());
                    if (p > 0.55 && dz > POOL_Z && c.hash(dx, 0, dz, 3) < 0.18) {
                        c.set(dx, 0, dz, Blocks.LILY_PAD.defaultBlockState());
                    }
                } else if (p <= 1.5) {
                    c.set(dx, -1, dz, (c.hash(dx, -1, dz, 4) < 0.5 ? Blocks.MOSSY_STONE_BRICKS : Blocks.MOSSY_COBBLESTONE).defaultBlockState());
                    c.set(dx, -2, dz, Blocks.STONE.defaultBlockState());
                }
            }
        }
    }

    // ---------------------------------------------------------------- the cliff, the curtain, the hollow

    private static void cliff(Canvas c) {
        int r = RADIUS + 3;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= CURTAIN_Z; dz++) {
                double edge = dx / (double) r;
                int height = (int) Math.round(CLIFF_HEIGHT - 7 * edge * edge - Math.max(0, dz - CURTAIN_Z + 1) * 0.0 + 2 * c.hash(dx, 0, dz, 5));
                if (dz == CURTAIN_Z && Math.abs(dx) > CURTAIN_HALF + 1) {
                    height -= 1 + (int) (c.hash(dx, 1, dz, 6) * 3); // a ragged face
                }
                for (int dy = -1; dy < height; dy++) {
                    c.set(dx, dy, dz, rock(c, dx, dy, dz));
                }
                c.set(dx, height - 1, dz, (c.hash(dx, height, dz, 7) < 0.55 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState());
                if (dz == CURTAIN_Z && Math.abs(dx) >= CURTAIN_HALF + 2) {
                    for (int dy = 1; dy < height - 1; dy++) {
                        if (c.hash(dx, dy, dz, 8) < 0.28 && c.inside(dx, dy, dz + 1) && c.get(dx, dy, dz + 1).isAir()) {
                            c.set(dx, dy, dz + 1, Blocks.VINE.defaultBlockState().setValue(VineBlock.NORTH, true));
                        }
                    }
                }
            }
        }
        // The hollow behind the curtain: a low cave with a smooth floor, a lantern and a seat.
        for (int dx = -CURTAIN_HALF; dx <= CURTAIN_HALF; dx++) {
            for (int dz = CURTAIN_Z - 3; dz <= CURTAIN_Z - 1; dz++) {
                for (int dy = 0; dy <= 3; dy++) {
                    c.set(dx, dy, dz, Blocks.AIR.defaultBlockState());
                }
                c.set(dx, -1, dz, Blocks.SMOOTH_STONE.defaultBlockState());
            }
        }
        c.set(0, 0, CURTAIN_Z - 3, Blocks.SOUL_LANTERN.defaultBlockState());
        c.set(-1, 0, CURTAIN_Z - 2, Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
        c.set(1, 0, CURTAIN_Z - 2, Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
        for (int dx = -CURTAIN_HALF; dx <= CURTAIN_HALF; dx++) {
            c.set(dx, 3, CURTAIN_Z - 4, Blocks.GLOW_LICHEN.defaultBlockState().setValue(net.minecraft.world.level.block.MultifaceBlock
                    .getFaceProperty(Direction.NORTH), true));
        }
        // The curtain: a channel of sources at the top behind a stone lip, falling water all the way down.
        int top = CLIFF_HEIGHT - 1;
        BlockState falling = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 8);
        for (int dx = -CURTAIN_HALF; dx <= CURTAIN_HALF; dx++) {
            for (int dz = CURTAIN_Z - 2; dz <= CURTAIN_Z; dz++) {
                c.set(dx, top, dz, Blocks.WATER.defaultBlockState()); // the stream feeding it
                c.set(dx, top + 1, dz, Blocks.AIR.defaultBlockState());
            }
            c.set(dx, top, CURTAIN_Z + 1, Blocks.MOSSY_STONE_BRICKS.defaultBlockState()); // the lip
            for (int dy = top - 1; dy >= 0; dy--) {
                c.set(dx, dy, CURTAIN_Z, falling);
            }
            c.set(dx, top - 1, CURTAIN_Z - 1, rock(c, dx, top - 1, CURTAIN_Z - 1));
            for (int dy = 4; dy < top - 1; dy++) {
                c.set(dx, dy, CURTAIN_Z - 1, rock(c, dx, dy, CURTAIN_Z - 1)); // the hollow's roof and the rock behind the water
            }
        }
        for (int dz = CURTAIN_Z - 2; dz <= CURTAIN_Z + 1; dz++) {
            for (int dx : new int[]{-CURTAIN_HALF - 1, CURTAIN_HALF + 1}) {
                for (int dy = 0; dy <= top; dy++) {
                    c.set(dx, dy, dz, rock(c, dx, dy, dz)); // the notch's walls
                }
            }
        }
        for (int dx = -CURTAIN_HALF - 1; dx <= CURTAIN_HALF + 1; dx++) {
            c.set(dx, top, CURTAIN_Z - 3, rock(c, dx, top, CURTAIN_Z - 3)); // the stream's back
        }
    }

    private static BlockState rock(Canvas c, int dx, int dy, int dz) {
        double h = c.hash(dx, dy, dz, 9);
        Block block = h < 0.34 ? Blocks.STONE : h < 0.5 ? Blocks.ANDESITE : h < 0.64 ? Blocks.MOSSY_COBBLESTONE
                : h < 0.76 ? Blocks.DEEPSLATE : h < 0.86 ? Blocks.TUFF : h < 0.95 ? Blocks.COBBLESTONE : Blocks.CALCITE;
        return block.defaultBlockState();
    }

    // ---------------------------------------------------------------- the seat, the rope, the hut

    /** A flat stone seat in the pool facing the falls, and stepping stones to it from the shore. */
    private static void seat(Canvas c) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = SEAT_Z - 1; dz <= SEAT_Z + 1; dz++) {
                for (int dy = -3; dy <= -1; dy++) {
                    c.set(dx, dy, dz, dy == -1 ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.STONE.defaultBlockState());
                }
            }
        }
        c.set(0, -1, SEAT_Z, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        for (int dz = SEAT_Z + 2; dz <= 0; dz += 2) {
            c.set(0, -1, dz, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
            c.set(0, -2, dz, Blocks.STONE.defaultBlockState());
        }
    }

    /** A sacred rope (chains) between two stone posts on the shore, with paper seals (white banners) hanging off it. */
    private static void rope(Canvas c) {
        int z = 0;
        for (int x : new int[]{-5, 5}) {
            for (int dy = 0; dy <= 2; dy++) {
                c.set(x, dy, z, (dy == 2 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState());
            }
            c.set(x, 3, z, Blocks.LANTERN.defaultBlockState());
        }
        for (int x = -4; x <= 4; x++) {
            c.set(x, 2, z, Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, Direction.Axis.X));
        }
    }

    /** Taiko's hut: log posts, plank walls with an open front, a dark roof, the drums (note blocks on barrels), a mat. */
    private static void hut(Canvas c) {
        int x0 = HUT_X - 2, x1 = HUT_X + 2, z0 = HUT_Z - 2, z1 = HUT_Z + 2;
        for (int x = x0 - 1; x <= x1 + 1; x++) {
            for (int z = z0 - 1; z <= z1 + 1; z++) {
                for (int dy = 0; dy <= 5; dy++) {
                    c.set(x, dy, z, Blocks.AIR.defaultBlockState());
                }
                if (x >= x0 && x <= x1 && z >= z0 && z <= z1) {
                    c.set(x, -1, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
                }
            }
        }
        for (int x : new int[]{x0, x1}) {
            for (int z : new int[]{z0, z1}) {
                for (int dy = 0; dy <= 2; dy++) {
                    c.set(x, dy, z, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
                }
            }
        }
        for (int z = z0 + 1; z < z1; z++) {
            for (int dy = 0; dy <= 2; dy++) {
                c.set(x1, dy, z, Blocks.SPRUCE_PLANKS.defaultBlockState()); // the back wall
            }
        }
        for (int x = x0 + 1; x < x1; x++) {
            for (int dy = 0; dy <= 1; dy++) {
                c.set(x, dy, z0, Blocks.SPRUCE_PLANKS.defaultBlockState());
                c.set(x, dy, z1, Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
            c.set(x, 2, z0, Blocks.SPRUCE_TRAPDOOR.defaultBlockState());
            c.set(x, 2, z1, Blocks.SPRUCE_TRAPDOOR.defaultBlockState());
        }
        BlockState slab = Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        for (int x = x0 - 1; x <= x1 + 1; x++) {
            for (int z = z0 - 1; z <= z1 + 1; z++) {
                boolean rim = x == x0 - 1 || x == x1 + 1 || z == z0 - 1 || z == z1 + 1;
                c.set(x, 3, z, rim ? slab : Blocks.DARK_OAK_PLANKS.defaultBlockState());
            }
        }
        for (int z = z0; z <= z1; z++) {
            c.set(HUT_X, 4, z, Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        }
        // The drums, the mat, a lantern.
        c.set(x1 - 1, 0, z0 + 1, Blocks.BARREL.defaultBlockState());
        c.stock(x1 - 1, 0, z0 + 1, new net.minecraft.world.item.ItemStack(com.noirm.science.Science.MIND_SEAL_SCROLL.get(), 2)); // his seals
        c.set(x1 - 1, 1, z0 + 1, Blocks.NOTE_BLOCK.defaultBlockState());
        c.set(x1 - 1, 0, z1 - 1, Blocks.BARREL.defaultBlockState());
        c.loot(x1 - 1, 0, z1 - 1, com.noirm.world.village.VillageLoot.FALLS); // his food and training gear
        c.set(x1 - 1, 1, z1 - 1, Blocks.NOTE_BLOCK.defaultBlockState());
        c.set(x0 + 1, 0, HUT_Z, Blocks.BROWN_CARPET.defaultBlockState());
        c.set(x1 - 1, 0, HUT_Z, Blocks.LANTERN.defaultBlockState());
    }

    /** Mossy boulders round the clearing, lanterns on a few. */
    private static void boulders(Canvas c) {
        int[][] spots = {{-9, 2}, {-8, -3}, {-10, 6}, {6, 8}, {-4, 9}, {10, -4}};
        for (int[] s : spots) {
            int size = 1 + (int) (c.hash(s[0], 0, s[1], 10) * 2);
            for (int dx = -size; dx <= size; dx++) {
                for (int dz = -size; dz <= size; dz++) {
                    for (int dy = 0; dy <= size; dy++) {
                        if (dx * dx + dz * dz + dy * dy * 2 <= size * size + 1) {
                            c.set(s[0] + dx, dy, s[1] + dz, (c.hash(s[0] + dx, dy, s[1] + dz, 11) < 0.6 ? Blocks.MOSSY_COBBLESTONE
                                    : Blocks.ANDESITE).defaultBlockState());
                        }
                    }
                }
            }
            if (c.hash(s[0], 9, s[1], 12) < 0.5) {
                c.set(s[0], size + 1, s[1], Blocks.LANTERN.defaultBlockState());
            }
        }
    }

    private static void plants(Canvas c) {
        int r = RADIUS + 2;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r || !c.inside(dx, 0, dz) || !c.get(dx, 0, dz).isAir()) {
                    continue;
                }
                BlockState ground = c.get(dx, -1, dz);
                double h = c.hash(dx, 0, dz, 13);
                if (ground.is(Blocks.GRASS_BLOCK)) {
                    if (h < 0.22) {
                        c.set(dx, 0, dz, Blocks.FERN.defaultBlockState());
                    } else if (h < 0.34) {
                        c.set(dx, 0, dz, Blocks.GRASS.defaultBlockState());
                    } else if (h < 0.36) {
                        c.set(dx, 0, dz, Blocks.BLUE_ORCHID.defaultBlockState());
                    }
                } else if (ground.is(Blocks.MOSS_BLOCK) && h < 0.3) {
                    c.set(dx, 0, dz, Blocks.MOSS_CARPET.defaultBlockState());
                }
            }
        }
    }

    // ---------------------------------------------------------------- Taiko

    public static void spawnTaiko(ServerLevelAccessor level, BlockPos origin) {
        if (MasterData.get(TAIKO) == null) {
            return;
        }
        MasterNinja taiko = NoirmEntities.MASTER.get().create(level.getLevel());
        if (taiko == null) {
            return;
        }
        BlockPos at = masterPos(origin);
        taiko.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180f, 0f);
        taiko.setYHeadRot(180f);
        taiko.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.STRUCTURE, null, null);
        taiko.setMaster(TAIKO);
        taiko.restrictTo(at, MasterNinja.HOME_RADIUS);
        taiko.setPersistenceRequired();
        level.addFreshEntityWithPassengers(taiko);
    }

    private record Canvas(ServerLevelAccessor level, BoundingBox clip, BlockPos origin, long seed) {
        void set(int dx, int dy, int dz, BlockState state) {
            BlockPos pos = origin.offset(dx, dy, dz);
            if (clip.isInside(pos)) {
                level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            }
        }

        boolean inside(int dx, int dy, int dz) {
            return clip.isInside(origin.offset(dx, dy, dz));
        }

        BlockState get(int dx, int dy, int dz) {
            return level.getBlockState(origin.offset(dx, dy, dz));
        }

        /** Gives the container there a loot table (if it's inside the clip). */
        void loot(int dx, int dy, int dz, net.minecraft.resources.ResourceLocation table) {
            BlockPos pos = origin.offset(dx, dy, dz);
            if (clip.isInside(pos)) {
                com.noirm.world.village.VillageLoot.stock(level, pos, table);
            }
        }

        /** Puts {@code stack} in the container there (if it's inside the clip). */
        void stock(int dx, int dy, int dz, net.minecraft.world.item.ItemStack stack) {
            BlockPos pos = origin.offset(dx, dy, dz);
            if (clip.isInside(pos) && level.getBlockEntity(pos) instanceof net.minecraft.world.Container box) {
                box.setItem(0, stack);
            }
        }

        double hash(int x, int y, int z, int salt) {
            long h = seed ^ 0x9E3779B97F4A7C15L * (salt + 7);
            h ^= x * 0x632BE59BD9B4E019L;
            h = Long.rotateLeft(h, 23) ^ y * 0xBF58476D1CE4E5B9L;
            h = Long.rotateLeft(h, 31) ^ z * 0x94D049BB133111EBL;
            h ^= h >>> 33;
            h *= 0xFF51AFD7ED558CCDL;
            h ^= h >>> 33;
            return (h >>> 11) * 0x1.0p-53;
        }
    }
}
