package com.noirm.world.village;

import com.noirm.registry.NoirmBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;

/**
 * The house a character grew up in (docs/WAVE_ROOTS.md): one traditional storey with a porch in the colours of its land, tatami, a
 * hearth, a bed each and a corner for what the family does. Drawn with the village's own tools ({@link Buildings}). A house nobody
 * lives in stands dark: no light, dust in the corners; the dead have an altar.
 */
public final class FamilyHouse {
    /** The lot: this wide and this deep, its front half a small yard. */
    public static final int WIDE = 11, DEEP = 12;
    private static final int U1 = 1, V1 = 1, U2 = 9, V2 = 7, MID = 5;
    /** The land under it may differ this much. */
    private static final int SLOPE = 4;

    /** How it stands: somebody is home, everybody is away, or they are dead. */
    public enum State { LIVED, DARK, MOURNING }

    /** @param centre the middle of the lot, on the ground */
    public record Site(BlockPos centre, Direction front) {
        /** Before the porch, in the yard. */
        public BlockPos yard() {
            return centre.relative(front, DEEP / 2 - 1);
        }

        /** Beside the hearth. */
        public BlockPos inside() {
            return centre.relative(front.getOpposite(), 1).above();
        }
    }

    private FamilyHouse() {}

    /**
     * Free ground for it round {@code from}, the nearest first; null when there is none among the {@code tries} spots from
     * {@code first} on. Only land that is made already is looked at, and only where nobody has built.
     */
    public static Site find(ServerLevel level, BlockPos from, int near, int first, int tries) {
        for (int i = first; i < first + tries; i++) {
            double turn = i * 2.399963, far = near + 5.5 * Math.sqrt(i); // a sunflower's seeds: every spot once, outwards
            BlockPos at = from.offset((int) (Math.cos(turn) * far), 0, (int) (Math.sin(turn) * far));
            Direction front = Direction.getNearest(from.getX() - at.getX(), 0, from.getZ() - at.getZ());
            Integer y = ground(level, at);
            if (y != null) {
                return new Site(new BlockPos(at.getX(), y, at.getZ()), front);
            }
        }
        return null;
    }

    /** The height the house would stand at, or null: water, a slope, a trunk or somebody's work is in the way. */
    private static Integer ground(ServerLevel level, BlockPos at) {
        int r = DEEP / 2 + 1, low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, sum = 0, n = 0;
        for (int dx = -r; dx <= r; dx += r) {
            for (int dz = -r; dz <= r; dz += r) {
                if (!com.noirm.world.Land.ready(level, at.getX() + dx, at.getZ() + dz)) {
                    return null;
                }
            }
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX() + dx, at.getZ() + dz);
                low = Math.min(low, y);
                high = Math.max(high, y);
                sum += y;
                n++;
                if (high - low > SLOPE || !nature(level.getBlockState(p.set(at.getX() + dx, y - 1, at.getZ() + dz)))) {
                    return null;
                }
            }
        }
        return Math.round(sum / (float) n);
    }

    private static boolean nature(BlockState s) {
        return s.getFluidState().isEmpty() && (s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.TERRACOTTA)
                || s.is(BlockTags.SNOW) || s.is(BlockTags.NYLIUM) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.SANDSTONE) || s.is(Blocks.CALCITE));
    }

    /** Builds it. {@code corner}: what stands in the trade's corner; {@code beds}: how many sleep there besides you. */
    public static void build(ServerLevel level, Site site, long seed, State state, List<Block> corner, int beds) {
        LotFrame f = frame(level, site, seed);
        Block stone = f.p == VillagePalette.SAND ? Blocks.CUT_SANDSTONE : f.p == VillagePalette.SNOW ? Blocks.COBBLED_DEEPSLATE : Blocks.COBBLESTONE;
        // room for it, and something to stand on
        for (int u = -1; u <= f.w; u++) {
            for (int v = -1; v <= f.d; v++) {
                boolean house = u >= U1 - 1 && u <= U2 + 1 && v >= V1 - 1 && v <= V2 + 1;
                for (int y = 0; y <= 11; y++) {
                    BlockState there = f.get(u, y, v);
                    if (!there.isAir() && (house || y > 0 && !there.is(BlockTags.LOGS))) {
                        f.set(u, y, v, Blocks.AIR);
                    }
                }
                for (int y = -1; y >= -SLOPE - 3; y--) {
                    BlockState there = f.get(u, y, v);
                    if (y < -1 && there.isSolid() && !there.is(BlockTags.LEAVES)) {
                        break;
                    }
                    if (!there.isSolid() || there.is(BlockTags.LEAVES)) {
                        f.set(u, y, v, house ? stone : y == -1 ? topOf(level, f, u, v) : Blocks.DIRT);
                    }
                }
            }
        }
        Buildings.traditionalHouse(f, U1, V1, U2, V2, false);
        // a path from the step, a lantern in the yard, something growing
        for (int v = V2 + 3; v < f.d; v++) {
            f.set(MID, -1, v, state == State.LIVED ? Blocks.DIRT_PATH : Blocks.COARSE_DIRT);
        }
        Buildings.stoneLantern(f, MID + 3, f.d - 2);
        furnish(f, state, corner, beds);
    }

    /** Somebody came home, or nobody will: the inside again, the walls stay as they are. */
    public static void refurnish(ServerLevel level, Site site, long seed, State state, List<Block> corner, int beds) {
        furnish(frame(level, site, seed), state, corner, beds);
    }

    private static LotFrame frame(ServerLevel level, Site site, long seed) {
        VillagePalette palette = VillagePalette.forBiome(level.getBiome(site.centre));
        BoundingBox clip = new BoundingBox(site.centre).inflatedBy(DEEP + 2);
        VillageCanvas canvas = new VillageCanvas(level, clip, site.centre, Rotation.NONE);
        boolean sideways = site.front.getAxis() == Direction.Axis.X;
        int w = sideways ? DEEP : WIDE, d = sideways ? WIDE : DEEP;
        return new LotFrame(canvas, palette, new VillagePlan.Lot(VillagePlan.LotType.CLAN_HOUSE, -w / 2, -d / 2, -w / 2 + w - 1, -d / 2 + d - 1, site.front, 1, 0, seed));
    }

    private static Block topOf(ServerLevel level, LotFrame f, int u, int v) {
        BlockState under = level.getBiome(f.c.origin).is(net.minecraftforge.common.Tags.Biomes.IS_SANDY) ? Blocks.SAND.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
        return under.getBlock();
    }

    private static void furnish(LotFrame f, State state, List<Block> corner, int beds) {
        boolean lived = state == State.LIVED;
        RandomSource r = f.rnd;
        // only what is ours or nothing: a player's own things in here stay
        f.fill(U1 + 1, 0, V1 + 1, U2 - 1, 0, V2 - 1, NoirmBlocks.TATAMI.get());
        for (int u = U1 + 1; u < U2; u++) {
            for (int v = V1 + 1; v < V2; v++) {
                for (int y = 1; y <= 3; y++) {
                    if (ours(f.get(u, y, v), corner)) {
                        f.set(u, y, v, Blocks.AIR);
                    }
                }
            }
        }
        // the hearth: a kettle over a sunken fire
        put(f, MID, 0, V1 + 3, Blocks.CAULDRON.defaultBlockState());
        put(f, MID, 3, V1 + 3, lived ? Buildings.HANGING_LANTERN : Blocks.CHAIN.defaultBlockState());
        // beds along the back: two side by side, yours under the other wall
        Block grown = Blocks.LIGHT_GRAY_BED, small = Blocks.RED_BED;
        if (beds > 1) {
            sleep(f, U1 + 1, grown);
            sleep(f, U1 + 2, grown);
        }
        sleep(f, U2 - 1, small);
        if (state == State.MOURNING) { // their altar, where the shelf was
            put(f, MID, 1, V1 + 1, Blocks.DARK_OAK_PLANKS.defaultBlockState());
            put(f, MID, 2, V1 + 1, Blocks.WHITE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(BlockStateProperties.LIT, true));
            put(f, MID - 1, 1, V1 + 1, Blocks.POTTED_WHITE_TULIP.defaultBlockState());
            put(f, MID + 1, 1, V1 + 1, Blocks.POTTED_WHITE_TULIP.defaultBlockState());
        } else {
            put(f, MID, 1, V1 + 1, Blocks.BOOKSHELF.defaultBlockState());
            put(f, MID, 2, V1 + 1, (lived ? Blocks.POTTED_AZURE_BLUET : Blocks.POTTED_DEAD_BUSH).defaultBlockState());
        }
        // the family's chest by the door, and across from it what they work with
        put(f, U1 + 1, 1, V2 - 1, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST));
        put(f, U1 + 1, 1, V2 - 2, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        int[][] spots = {{U2 - 1, 1, V2 - 1}, {U2 - 2, 1, V2 - 1}, {U2 - 1, 1, V2 - 2}, {U2 - 1, 2, V2 - 1}};
        for (int i = 0; i < Math.min(spots.length, corner.size()); i++) {
            BlockState b = corner.get(i).defaultBlockState();
            if (b.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                b = b.setValue(BlockStateProperties.HORIZONTAL_FACING, i == 2 ? Direction.WEST : Direction.NORTH);
            }
            put(f, spots[i][0], spots[i][1], spots[i][2], b);
        }
        if (!lived) {
            for (int[] c : new int[][] {{U1 + 1, V1 + 1}, {U2 - 1, V1 + 1}, {U1 + 1, V2 - 1}, {U2 - 1, V2 - 2}}) {
                if (r.nextInt(3) > 0) {
                    put(f, c[0], 3, c[1], Blocks.COBWEB.defaultBlockState());
                }
            }
        }
        for (int u : new int[] {U1 - 1, U2 + 1}) { // the lanterns under the eaves
            BlockState there = f.get(u, 3, V2 + 2);
            if (there.isAir() || there.is(Blocks.LANTERN)) {
                f.set(u, 3, V2 + 2, lived ? Buildings.HANGING_LANTERN : Blocks.AIR.defaultBlockState());
            }
        }
    }

    private static void sleep(LotFrame f, int u, Block bed) {
        if (f.get(u, 1, V1 + 1).isAir() && f.get(u, 1, V1 + 2).isAir()) {
            BlockState s = bed.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.NORTH);
            f.set(u, 1, V1 + 2, s.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT));
            f.set(u, 1, V1 + 1, s.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        }
    }

    private static void put(LotFrame f, int u, int y, int v, BlockState state) {
        BlockState there = f.get(u, y, v);
        if (there.isAir() || y == 0 && there.is(NoirmBlocks.TATAMI.get())) {
            f.set(u, y, v, state);
        }
    }

    /** What the builder puts inside itself. Chests and barrels never: they may hold something. */
    private static boolean ours(BlockState s, List<Block> corner) {
        return s.is(Blocks.LIME_CARPET) || s.is(Blocks.SPRUCE_TRAPDOOR) || s.is(BlockTags.BEDS) || s.is(Blocks.BOOKSHELF) || s.is(BlockTags.FLOWER_POTS)
                || s.is(Blocks.LANTERN) || s.is(Blocks.CHAIN) || s.is(Blocks.COBWEB) || s.is(Blocks.WHITE_CANDLE) || s.is(Blocks.DARK_OAK_PLANKS)
                || s.hasBlockEntity() == false && corner.contains(s.getBlock());
    }

    /** Where the family's chest stands. */
    public static BlockPos chest(ServerLevel level, Site site) {
        LotFrame f = frame(level, site, 0);
        return f.c.world(f.x(U1 + 1, V2 - 1), 1, f.z(U1 + 1, V2 - 1));
    }
}
