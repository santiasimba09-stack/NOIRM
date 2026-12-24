package com.noirm.rinnegan;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayDeque;

/**
 * The top of a moon that somebody keeps: pale rock with rings cut into it, the black stone in the middle, and round that a garden
 * with a small house, a tree, a pond and a field, for one person and whoever they bring. It is laid down once, a few thousand blocks a
 * tick; after that it is only land, and what they change stays changed.
 */
final class MoonPlace {
    /** Half its width, how high its garden lies, and the blocks laid in one tick. */
    static final int R = 31, GROUND = 96, STEP = 9000;
    private static final float FLAT = 14f;

    private final ServerLevel level;
    private final BlockPos middle;
    private final RandomSource random;
    private final ArrayDeque<Object[]> late = new ArrayDeque<>();
    private int column;
    private boolean garden;

    MoonPlace(ServerLevel level, BlockPos middle, long seed) {
        this.level = level;
        this.middle = middle;
        random = RandomSource.create(seed);
    }

    /** Where one arrives, looking at the earth. */
    static BlockPos arrives(BlockPos middle) {
        return middle.above().south(1);
    }

    /** Lays down one tick's worth. True: it is all there. */
    boolean step() {
        int laid = 0, side = R * 2 + 1;
        while (column < side * side && laid < STEP) {
            laid += column(column / side - R, column % side - R);
            column++;
        }
        if (column < side * side) {
            return false;
        }
        if (!garden) {
            garden = true;
            craters();
            garden();
            house();
            tree(8, 2);
            pond();
            return false;
        }
        for (int i = 0; i < 2500 && !late.isEmpty(); i++) {
            Object[] one = late.poll();
            level.setBlock((BlockPos) one[0], (BlockState) one[1], 18);
        }
        return late.isEmpty();
    }

    /** All at once (tests, commands). */
    void all() {
        while (!step()) {
        }
    }

    private void put(int x, int y, int z, BlockState state) {
        late.add(new Object[] {middle.offset(x, y, z), state});
    }

    private void put(int x, int y, int z, Block block) {
        put(x, y, z, block.defaultBlockState());
    }

    private static float top(float d) {
        return d <= FLAT ? 0 : -11 * (1 - Mth.sqrt(Math.max(0f, 1 - Mth.square((d - FLAT) / (R + 0.5f - FLAT)))));
    }

    private static boolean ring(float d) {
        return d > 4.4f && d < 5.6f || d > 16.6f && d < 18.2f || d > 24f && d < 25.6f;
    }

    private int column(int x, int z) {
        float d = Mth.sqrt(x * x + z * z);
        if (d > R + 0.3f) {
            return 0;
        }
        int top = Math.round(top(d) + (d > 19 && !ring(d) ? (random.nextFloat() - 0.5f) * 0.55f : 0)), bottom = -12 - Math.round(25 * Mth.sqrt(Math.max(0f, 1 - d * d / ((R + 1) * (R + 1)))) + random.nextFloat() * 2.2f);
        boolean ring = ring(d);
        if (ring && d > FLAT) {
            top--;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = bottom; y <= top; y++) {
            BlockState state;
            if (y == top) {
                state = surface(d, ring);
            } else if (top - y < 3) {
                state = (random.nextInt(3) == 0 ? Blocks.DIORITE : Blocks.CALCITE).defaultBlockState();
            } else if (y - bottom < 2) {
                int roll = random.nextInt(26);
                state = (roll == 0 ? Blocks.AMETHYST_BLOCK : roll < 9 ? Blocks.CALCITE : roll < 16 ? Blocks.TUFF : Blocks.DIORITE).defaultBlockState();
            } else {
                state = (random.nextInt(60) == 0 ? Blocks.AMETHYST_BLOCK : random.nextInt(5) == 0 ? Blocks.TUFF : Blocks.STONE).defaultBlockState();
            }
            level.setBlock(p.setWithOffset(middle, x, y, z), state, 18);
        }
        return top - bottom + 1;
    }

    private BlockState surface(float d, boolean ring) {
        if (d < 2.7f) {
            return (d < 0.6f ? Blocks.CRYING_OBSIDIAN : Blocks.POLISHED_BLACKSTONE).defaultBlockState();
        }
        if (ring) {
            return (d < 6 ? Blocks.DEEPSLATE_TILES : random.nextInt(4) == 0 ? Blocks.DEEPSLATE_TILES : Blocks.COBBLED_DEEPSLATE).defaultBlockState();
        }
        if (d < 6) {
            return Blocks.SMOOTH_QUARTZ.defaultBlockState();
        }
        if (d < 13.4f + random.nextFloat() * 0.7f) {
            return Blocks.GRASS_BLOCK.defaultBlockState();
        }
        int roll = random.nextInt(20);
        return (roll < 13 ? Blocks.CALCITE : roll < 18 ? Blocks.DIORITE : Blocks.POLISHED_DIORITE).defaultBlockState();
    }

    /** Small bowls out on the bare rock. */
    private void craters() {
        for (int i = 0; i < 13; i++) {
            float a = random.nextFloat() * Mth.TWO_PI, far = 19.5f + random.nextFloat() * 8.5f, big = 1.3f + random.nextFloat() * 1.5f;
            int cx = Math.round(Mth.cos(a) * far), cz = Math.round(Mth.sin(a) * far), r = Mth.ceil(big) + 1;
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    float e = Mth.sqrt(x * x + z * z), d = Mth.sqrt((cx + x) * (cx + x) + (cz + z) * (cz + z));
                    if (d > R - 1 || ring(d) || e > big + 0.9f) {
                        continue;
                    }
                    int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, middle.getX() + cx + x, middle.getZ() + cz + z) - 1 - middle.getY();
                    if (e <= big) {
                        put(cx + x, y, cz + z, Blocks.AIR);
                        put(cx + x, y - 1, cz + z, Blocks.TUFF);
                    } else {
                        put(cx + x, y, cz + z, Blocks.POLISHED_DIORITE);
                    }
                }
            }
        }
    }

    private static boolean house(int x, int z) {
        return x >= -5 && x <= 5 && z >= -14 && z <= -6;
    }

    private static boolean water(int x, int z) {
        return Mth.square((x + 9) / 2.6f) + Mth.square((z - 0.5f) / 3.4f) <= 1;
    }

    private void garden() {
        for (int k = 0; k < 4; k++) { // four lights round the black stone
            Direction way = Direction.from2DDataValue(k);
            int x = way.getStepX() * 5, z = way.getStepZ() * 5;
            put(x, 1, z, Blocks.PURPLE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2 + k % 2).setValue(CandleBlock.LIT, true));
        }
        for (int z = -6; z <= -6; z++) {
            for (int x = -1; x <= 1; x++) {
                put(x, 0, z, Blocks.SMOOTH_STONE);
            }
        }
        for (int[] at : new int[][] {{-6, 8}, {6, 8}, {-7, -5}, {7, -5}}) { // stone lanterns
            put(at[0], 1, at[1], Blocks.POLISHED_ANDESITE);
            put(at[0], 2, at[1], Blocks.ANDESITE_WALL);
            put(at[0], 3, at[1], Blocks.LANTERN);
        }
        for (int x = -13; x <= 13; x++) {
            for (int z = -13; z <= 13; z++) {
                float d = Mth.sqrt(x * x + z * z);
                if (d < 6.2f || d > 13 || house(x, z) || water(x, z) || field(x, z) || Math.abs(x) == 7 && z == -5 || Math.abs(x) == 6 && z == 8 || x == 8 && z == 2) {
                    continue;
                }
                float roll = random.nextFloat(), tree = Mth.sqrt((x - 8) * (x - 8) + (z - 2) * (z - 2));
                if (tree < 4.6f && roll < 0.55f) {
                    put(x, 1, z, Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 1 + random.nextInt(4)).setValue(PinkPetalsBlock.FACING, Direction.from2DDataValue(random.nextInt(4))));
                } else if (roll > 0.72f) {
                    int kind = random.nextInt(12);
                    put(x, 1, z, kind < 3 ? Blocks.WHITE_TULIP : kind < 6 ? Blocks.LILY_OF_THE_VALLEY : kind < 8 ? Blocks.AZURE_BLUET : kind < 9 ? Blocks.ALLIUM : Blocks.GRASS);
                }
            }
        }
    }

    private static boolean field(int x, int z) {
        return x >= -11 && x <= -8 && (z == 5 || z == 6);
    }

    private void pond() {
        for (int x = -13; x <= -6; x++) {
            for (int z = -4; z <= 5; z++) {
                if (water(x, z)) {
                    put(x, -1, z, random.nextInt(3) == 0 ? Blocks.MOSS_BLOCK : Blocks.CALCITE);
                    put(x, 0, z, Blocks.WATER);
                    if (random.nextInt(5) == 0) {
                        put(x, 1, z, Blocks.LILY_PAD);
                    }
                }
            }
        }
        put(-9, 0, 4, Blocks.WATER);
        for (int x = -11; x <= -8; x++) {
            for (int z = 5; z <= 6; z++) {
                put(x, 0, z, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
                put(x, 1, z, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 2 + random.nextInt(5)));
            }
        }
    }

    private void tree(int x, int z) {
        BlockState log = Blocks.CHERRY_LOG.defaultBlockState(), leaf = Blocks.CHERRY_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        int[][] crowns = {{x + 1, 7, z}, {x - 3, 6, z + 1}, {x + 1, 6, z + 3}};
        float[] big = {3.1f, 2.4f, 2.2f};
        for (int i = 0; i < crowns.length; i++) {
            int[] c = crowns[i];
            int r = Mth.ceil(big[i]);
            for (int a = -r; a <= r; a++) {
                for (int b = -2; b <= 2; b++) {
                    for (int e = -r; e <= r; e++) {
                        if (Mth.sqrt(a * a + b * b * 2.2f + e * e) + random.nextFloat() * 0.7f <= big[i]) {
                            put(c[0] + a, c[1] + b, c[2] + e, leaf);
                        }
                    }
                }
            }
        }
        for (int y = 1; y <= 4; y++) {
            put(x, y, z, log);
        }
        put(x + 1, 5, z, log);
        put(x + 1, 6, z, log);
        put(x - 1, 4, z, log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        put(x - 2, 5, z + 1, log);
        put(x, 5, z + 1, log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
        put(x + 1, 5, z + 2, log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
        put(x - 1, 3, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private void house() {
        BlockState post = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), beam = post.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), plank = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        Block mat = ForgeRegistries.BLOCKS.getValue(com.noirm.Noirm.id("tatami"));
        BlockState floor = (mat == null || mat == Blocks.AIR ? Blocks.BIRCH_PLANKS : mat).defaultBlockState();
        for (int x = -4; x <= 4; x++) {
            for (int z = -13; z <= -8; z++) {
                boolean edge = Math.abs(x) == 4 || z == -13 || z == -8;
                put(x, 0, z, Blocks.STONE_BRICKS);
                put(x, 1, z, edge ? plank : floor);
                boolean corner = Math.abs(x) == 4 && (z == -13 || z == -8);
                boolean door = z == -8 && Math.abs(x) <= 1;
                for (int y = 2; y <= 4; y++) {
                    if (corner) {
                        put(x, y, z, post);
                    } else if (edge && !door) {
                        put(x, y, z, y == 2 ? plank : z == -13 && Math.abs(x) != 2 || Math.abs(x) == 4 && z % 2 != 0 ? Blocks.WHITE_CONCRETE.defaultBlockState() : Blocks.WHITE_STAINED_GLASS.defaultBlockState());
                    }
                }
                if (door) {
                    put(x, 4, z, beam);
                }
            }
            put(x, 1, -7, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP)); // where one sits and looks at the earth
            put(x, 0, -7, Blocks.STONE_BRICKS);
        }
        put(-4, 2, -7, Blocks.DARK_OAK_FENCE);
        put(4, 2, -7, Blocks.DARK_OAK_FENCE);
        put(-4, 3, -7, Blocks.DARK_OAK_FENCE);
        put(4, 3, -7, Blocks.DARK_OAK_FENCE);
        put(-4, 4, -7, Blocks.DARK_OAK_FENCE);
        put(4, 4, -7, Blocks.DARK_OAK_FENCE);
        put(0, 1, -6, Blocks.SMOOTH_STONE_SLAB);
        for (int x = -5; x <= 5; x++) { // the roof
            for (int k = 0; k < 4; k++) {
                put(x, 5 + k, -14 + k, Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH).setValue(StairBlock.HALF, Half.BOTTOM));
                put(x, 5 + k, -7 - k, Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, Half.BOTTOM));
            }
            put(x, 9, -11, Blocks.DEEPSLATE_TILE_SLAB);
            put(x, 9, -10, Blocks.DEEPSLATE_TILE_SLAB);
        }
        for (int side = -4; side <= 4; side += 8) {
            for (int k = 0; k < 3; k++) {
                for (int z = -13 + k; z <= -8 - k; z++) {
                    put(side, 5 + k, z, k == 0 ? plank : Blocks.WHITE_CONCRETE.defaultBlockState());
                }
            }
        }
        for (int x = -3; x <= 3; x++) {
            put(x, 5, -13, plank);
            put(x, 5, -8, beam);
        }
        put(-3, 2, -11, Blocks.WHITE_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.FOOT).setValue(BedBlock.FACING, Direction.NORTH));
        put(-3, 2, -12, Blocks.WHITE_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD).setValue(BedBlock.FACING, Direction.NORTH));
        put(-2, 2, -12, Blocks.BARREL.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
        put(-2, 3, -12, Blocks.POTTED_WHITE_TULIP);
        put(3, 2, -12, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST));
        put(3, 2, -11, Blocks.CRAFTING_TABLE);
        put(3, 2, -10, Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.FurnaceBlock.FACING, Direction.WEST));
        put(2, 2, -12, Blocks.BOOKSHELF);
        put(2, 3, -12, Blocks.BOOKSHELF);
        put(0, 2, -11, Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        put(0, 3, -11, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        put(0, 8, -10, Blocks.CHAIN);
        put(0, 7, -10, Blocks.CHAIN);
        put(0, 6, -10, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }
}
