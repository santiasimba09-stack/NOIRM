package com.noirm.world.village;

import com.noirm.clanlife.ClanGrounds;
import com.noirm.registry.NoirmBlocks;
import com.noirm.world.village.VillagePlan.LotType;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

import static com.noirm.world.village.Buildings.HANGING_LANTERN;
import static com.noirm.world.village.Buildings.leaves;
import static com.noirm.world.village.Buildings.slab;
import static com.noirm.world.village.Buildings.stairs;
import static com.noirm.world.village.Buildings.stoneLantern;

/**
 * The two great clans' own quarters (docs/WAVE_BOTH_EYES.md). The Uchiha: dark roofs, a lantern-lit street from the gate to
 * the head's hall, the police station with its cell, a pond with a jetty for the fire rite and, behind a grove, the small
 * Naka shrine. The Hyūga: white walls, the branch families' low houses in front, an inner gate, and behind it on its stone
 * terrace the main house, with the dojo on one side and a raked garden of pines and koi on the other.
 *
 * <p>Whatever the story needs to find again is noted down as it is drawn ({@link ClanGrounds}).
 */
public final class ClanCompounds {
    private static final Block SLATE = Blocks.DEEPSLATE_TILES, SLATE_STAIRS = Blocks.DEEPSLATE_TILE_STAIRS, SLATE_SLAB = Blocks.DEEPSLATE_TILE_SLAB;
    private static final Block DARK = Blocks.DARK_OAK_LOG, DARK_PLANKS = Blocks.DARK_OAK_PLANKS;

    /** The quarters being drawn (by this thread) while one of their houses is: the houses are lots of their own. */
    private static final ThreadLocal<LotFrame> WHOLE = new ThreadLocal<>();

    private ClanCompounds() {}

    /** Notes where something of the clan's is; {@code y} is the height somebody would stand at. */
    private static void spot(LotFrame f, String name, int u, int y, int v) {
        if (f.c.inside(f.x(u, v), y, f.z(u, v))) {
            LotFrame whole = WHOLE.get() == null ? f : WHOLE.get();
            ClanGrounds.note(f.c.level, clan(whole), f.c.world(whole.lot.cx(), 0, whole.lot.cz()), name, f.c.world(f.x(u, v), y, f.z(u, v)));
        }
    }

    private static String clan(LotFrame f) {
        return f.lot.style() == 0 ? ClanGrounds.UCHIHA : f.lot.style() == 1 ? ClanGrounds.HYUGA : ClanGrounds.SHRINE;
    }

    /** Raises a clan's quarters round {@code middle} on flat ground (command and tests); {@code style} 0 Uchiha, 1 Hyūga, 2 the lone shrine. */
    public static void raise(net.minecraft.world.level.WorldGenLevel level, net.minecraft.core.BlockPos middle, int style) {
        net.minecraft.world.level.levelgen.structure.BoundingBox all = net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(middle.offset(-40, -40, -40), middle.offset(40, 60, 40));
        VillageCanvas canvas = new VillageCanvas(level, all, middle, net.minecraft.world.level.block.Rotation.NONE);
        for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(middle.offset(-31, -4, -26), middle.offset(31, -1, 26))) {
            if (level.getBlockState(p).isAir()) {
                level.setBlock(p, (p.getY() == middle.getY() - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), 2);
            }
        }
        if (style == 2) {
            LonelyShrine.draw(canvas);
        } else {
            draw(new LotFrame(canvas, VillagePalette.LEAF, new VillagePlan.Lot(LotType.CLAN_COMPOUND, -30, -25, 30, 25, Direction.SOUTH, 1, style, middle.asLong())));
        }
    }

    static void draw(LotFrame f) {
        WHOLE.set(f);
        try {
            if (f.lot.style() == 0) {
                uchiha(f);
            } else {
                hyuga(f);
            }
        } finally {
            WHOLE.remove();
        }
        spot(f, "centre", f.w / 2, 0, f.d / 2);
        spot(f, "gate", f.w / 2, 0, f.d - 1);
    }

    /** Whether {@code lot} is drawn here (big enough, and not built of sand) or as the plain old compound. */
    static boolean draws(VillagePalette palette, int w, int d) {
        return palette != VillagePalette.SAND && w >= 57 && d >= 47;
    }

    /** The frame point (across, from the back) of the pond's middle in a compound {@code w} wide and {@code d} deep. */
    static int[] pond(VillagePalette palette, int style, int w, int d) {
        return !draws(palette, w, d) ? new int[] {(w - 1) / 2, d / 2 + 1} : style == 0 ? new int[] {10, 13} : new int[] {(w / 2 + 15 + w - 3) / 2 + 1, 14};
    }

    private static void part(LotFrame f, int u1, int v1, int u2, int v2, Direction front, java.util.function.Consumer<LotFrame> draw) {
        draw.accept(new LotFrame(f.c, f.p, f.sub(LotType.CLAN_HOUSE, u1, v1, u2, v2, front, 1, 0)));
    }

    // ================================================================ walls and gates

    private static void wall(LotFrame f, int u1, int v1, int u2, int v2, int high, Block foot, Block face, Block post, int gate, int half) {
        for (int u = u1; u <= u2; u++) {
            for (int v = v1; v <= v2; v++) {
                if (u != u1 && u != u2 && v != v1 && v != v2 || v == v2 && Math.abs(u - gate) <= half) {
                    continue;
                }
                boolean along = v == v1 || v == v2;
                boolean isPost = (along ? u - u1 : v - v1) % 6 == 0;
                f.set(u, -1, v, foot);
                f.set(u, 0, v, foot);
                f.fill(u, 1, v, u, high - 1, v, isPost ? post : face);
                f.set(u, high, v, slab(SLATE_SLAB, SlabType.BOTTOM));
            }
        }
    }

    /** A roofed gate in a wall along v, open {@code half} blocks to each side of {@code cu}. */
    private static void gate(LotFrame f, int cu, int v, int half, int high, Block post) {
        for (int s = -1; s <= 1; s += 2) {
            f.fill(cu + s * (half + 1), 0, v, cu + s * (half + 1), high, v, post);
            f.set(cu + s * (half + 1), 2, v + 1, HANGING_LANTERN);
            f.set(cu + s * (half + 1), 3, v + 1, slab(SLATE_SLAB, SlabType.TOP));
        }
        f.fill(cu - half - 1, high, v, cu + half + 1, high, v, post.defaultBlockState().hasProperty(RotatedPillarBlock.AXIS)
                ? post.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X) : post.defaultBlockState());
        for (int u = cu - half - 3; u <= cu + half + 3; u++) {
            boolean tip = Math.abs(u - cu) > half + 1;
            f.set(u, high + 1, v + 1, stairs(SLATE_STAIRS, Direction.NORTH));
            f.set(u, high + 1, v - 1, stairs(SLATE_STAIRS, Direction.SOUTH));
            f.set(u, high + 1, v, SLATE);
            f.set(u, high + 2, v, slab(SLATE_SLAB, SlabType.BOTTOM));
            if (tip) {
                f.set(u, high + 1, v, slab(SLATE_SLAB, SlabType.TOP));
            }
        }
    }

    /** The clan's mark painted small on a wall face: a round red and white paddle, three across. */
    private static void paddle(LotFrame f, int u, int y, int v) {
        f.fill(u - 1, y + 1, v, u + 1, y + 1, v, Blocks.RED_CONCRETE);
        f.fill(u - 1, y, v, u + 1, y, v, Blocks.WHITE_CONCRETE);
    }

    /** A path lamp: a dark post with a paper lantern hung from its arm. */
    private static void streetLamp(LotFrame f, int u, int v, int arm) {
        f.fill(u, 0, v, u, 3, v, Blocks.DARK_OAK_FENCE);
        f.set(u, 4, v, slab(SLATE_SLAB, SlabType.BOTTOM));
        f.set(u + arm, 3, v, Blocks.DARK_OAK_FENCE);
        f.set(u + arm, 2, v, HANGING_LANTERN);
    }

    // ================================================================ a wide hall

    /**
     * A wide hall on a raised floor: posts, paper screens along the front with an open middle, a veranda, straw mats inside, a
     * low dais at the back under the clan's banner, and a two-tiered tiled roof. Front to the south at {@code v2}.
     */
    private static void hall(LotFrame f, int u1, int v1, int u2, int v2, int lift, Block wall, Block post, Block floor) {
        int mid = (u1 + u2) / 2;
        f.fill(u1 - 1, -1, v1 - 1, u2 + 1, lift - 1, v2 + 2, Blocks.STONE_BRICKS);
        f.fill(u1, lift, v1, u2, lift, v2, floor);
        f.fill(u1 - 1, lift, v2 + 1, u2 + 1, lift, v2 + 1, slab(Blocks.SPRUCE_SLAB, SlabType.TOP));
        f.walls(u1, lift + 1, v1, u2, lift + 4, v2, wall);
        for (int u = u1; u <= u2; u += 4) {
            f.fill(u, lift + 1, v1, u, lift + 4, v1, post);
            f.fill(u, lift + 1, v2, u, lift + 4, v2, post);
        }
        for (int v = v1; v <= v2; v += 4) {
            f.fill(u1, lift + 1, v, u1, lift + 4, v, post);
            f.fill(u2, lift + 1, v, u2, lift + 4, v, post);
        }
        f.fill(u2, lift + 1, v2, u2, lift + 4, v2, post);
        f.fill(u1 + 1, lift + 1, v1 + 1, u2 - 1, lift + 4, v2 - 1, Blocks.AIR);
        for (int u = u1 + 1; u < u2; u++) {
            if ((u - u1) % 4 != 0) {
                f.fill(u, lift + 1, v2, u, lift + 3, v2, Blocks.WHITE_STAINED_GLASS_PANE);
            }
        }
        f.fill(mid - 1, lift + 1, v2, mid + 1, lift + 3, v2, Blocks.AIR);
        for (int u = u1 + 1; u < u2; u++) {
            for (int v = v1 + 1; v < v2; v++) {
                f.set(u, lift, v, mat(u / 2 + v));
            }
        }
        f.fill(mid - 3, lift + 1, v1 + 1, mid + 3, lift + 1, v1 + 2, slab(Blocks.DARK_OAK_SLAB, SlabType.BOTTOM));
        f.set(mid - 4, lift + 1, v1 + 1, Blocks.SPRUCE_LOG);
        f.set(mid - 4, lift + 2, v1 + 1, Blocks.POTTED_BAMBOO);
        f.set(mid + 4, lift + 1, v1 + 1, Blocks.SPRUCE_LOG);
        f.set(mid + 4, lift + 2, v1 + 1, Blocks.LANTERN);
        for (int u = u1 + 3; u <= u2 - 3; u += 6) {
            f.set(u, lift + 4, (v1 + v2) / 2 + 1, HANGING_LANTERN);
        }
        // steps up to it
        for (int k = 0; k <= lift; k++) {
            f.fill(mid - 2, lift - k, v2 + 2 + k, mid + 2, lift - k, v2 + 2 + k, stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH));
            if (lift - k > 0) {
                f.fill(mid - 2, -1, v2 + 2 + k, mid + 2, lift - k - 1, v2 + 2 + k, Blocks.STONE_BRICKS);
            }
        }
        roof(f, u1 - 2, v1 - 2, u2 + 2, v2 + 3, lift + 5, wall);
        f.set(u1 - 1, lift + 4, v2 + 2, HANGING_LANTERN);
        f.set(u2 + 1, lift + 4, v2 + 2, HANGING_LANTERN);
    }

    /** Straw mats, laid so that the seams of a room don't all run one way. */
    private static BlockState mat(int k) {
        return NoirmBlocks.TATAMI.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Math.floorMod(k, 4) < 2 ? Direction.Axis.X : Direction.Axis.Z);
    }

    /** A dark tiled roof with a flat lower skirt and lifted corners. */
    private static void roof(LotFrame f, int u1, int v1, int u2, int v2, int y, Block gable) {
        f.fill(u1 + 1, y, v1 + 1, u2 - 1, y, v2 - 1, DARK_PLANKS);
        for (int u = u1; u <= u2; u++) {
            f.set(u, y, v2, stairs(SLATE_STAIRS, Direction.NORTH));
            f.set(u, y, v1, stairs(SLATE_STAIRS, Direction.SOUTH));
        }
        for (int v = v1 + 1; v < v2; v++) {
            f.set(u1, y, v, stairs(SLATE_STAIRS, Direction.EAST));
            f.set(u2, y, v, stairs(SLATE_STAIRS, Direction.WEST));
        }
        for (int[] c : new int[][] {{u1, v1}, {u1, v2}, {u2, v1}, {u2, v2}}) {
            f.set(c[0], y, c[1], slab(SLATE_SLAB, SlabType.TOP));
        }
        Buildings.pitchedRoofOf(f, u1 + 2, v1 + 1, u2 - 2, v2 - 1, y + 1, gable, SLATE_STAIRS, SLATE_SLAB);
    }

    // ================================================================ the Uchiha

    private static void uchiha(LotFrame f) {
        int w = f.w, d = f.d, mid = w / 2;
        wall(f, 0, 0, w - 1, d - 1, 4, Blocks.COBBLED_DEEPSLATE, Blocks.WHITE_TERRACOTTA, DARK, mid, 2);
        gate(f, mid, d - 1, 2, 5, DARK);
        for (int u = 9; u < w - 6; u += 12) {
            if (Math.abs(u - mid) > 6) {
                paddle(f, u, 2, d - 1);
                paddle(f, u, 2, 0);
            }
        }
        f.fill(mid - 1, 5, d, mid + 1, 5, d, Blocks.RED_CONCRETE); // the crest over the gate
        f.fill(mid - 1, 4, d, mid + 1, 4, d, Blocks.WHITE_CONCRETE);
        // the street, lit all the way up to the hall
        int hallFront = 14;
        for (int v = hallFront + 4; v < d; v++) {
            f.fill(mid - 2, -1, v, mid + 2, -1, v, (v & 3) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS);
        }
        for (int v = hallFront + 7; v < d - 3; v += 7) {
            streetLamp(f, mid - 4, v, 1);
            streetLamp(f, mid + 4, v, -1);
        }
        hall(f, mid - 10, 4, mid + 10, hallFront - 1, 1, Blocks.WHITE_TERRACOTTA, DARK, DARK_PLANKS);
        f.fill(mid - 1, 4, 5, mid + 1, 4, 5, Blocks.RED_WOOL);
        f.fill(mid - 1, 3, 5, mid + 1, 3, 5, Blocks.WHITE_WOOL);
        spot(f, "head", mid, 2, 7);
        // the police station by the gate, its front on the street
        part(f, 3, d - 19, mid - 6, d - 4, Direction.EAST, ClanCompounds::station);
        // homes
        part(f, mid + 7, d - 16, w - 4, d - 4, Direction.WEST, ClanCompounds::home);
        part(f, mid + 7, d - 30, w - 4, d - 18, Direction.WEST, ClanCompounds::home);
        spot(f, "home0", mid + 15, 1, d - 10);
        spot(f, "home1", mid + 15, 1, d - 24);
        // the pond where the fire rite is held
        pond(f, 10, 13, 7, 9);
        f.fill(9, 0, 15, 11, 0, 24, Blocks.SPRUCE_PLANKS);
        for (int v = 15; v <= 24; v += 3) {
            f.fill(8, -2, v, 8, 0, v, Blocks.SPRUCE_LOG);
            f.fill(12, -2, v, 12, 0, v, Blocks.SPRUCE_LOG);
        }
        f.set(8, 1, 15, Blocks.LANTERN);
        f.set(12, 1, 15, Blocks.LANTERN);
        spot(f, "jetty", 10, 1, 16);
        // the grove and the shrine in it
        nakaShrine(f, w - 10, 3);
        for (int[] t : new int[][] {{w - 18, 5}, {w - 17, 12}, {w - 3, 6}, {w - 3, 14}, {w - 18, 18}, {w - 4, 19}, {4, 27}, {17, 26}, {3, 4}, {17, 4}}) {
            pine(f, t[0], t[1], 7 + f.rnd.nextInt(3), Blocks.SPRUCE_LEAVES);
        }
    }

    /** One storey for a family: a clan house with its own strip of garden. */
    private static void home(LotFrame f) {
        Buildings.traditionalHouse(f, 1, 1, f.w - 2, f.d - 5, false);
        for (int u = 2; u < f.w - 2; u += 4) {
            f.set(u, 0, f.d - 1, u % 8 < 4 ? Blocks.AZALEA : Blocks.FLOWERING_AZALEA);
        }
    }

    /**
     * The police station: a counter and the captain's desk in front, racks along the wall, and at the back two cells behind bars.
     * Front to the south.
     */
    private static void station(LotFrame f) {
        int w = f.w, d = f.d, mid = w / 2, back = d - 14 < 1 ? 1 : d - 14, cells = back + 5;
        int v2 = d - 4;
        f.fill(0, -1, back - 1, w - 1, -1, v2, Blocks.STONE_BRICKS);
        f.fill(1, 0, back, w - 2, 0, v2, Blocks.POLISHED_DEEPSLATE);
        f.walls(1, 1, back, w - 2, 4, v2, Blocks.WHITE_TERRACOTTA);
        for (int u = 1; u <= w - 2; u += 4) {
            f.fill(u, 1, back, u, 4, back, DARK);
            f.fill(u, 1, v2, u, 4, v2, DARK);
        }
        f.fill(w - 2, 1, v2, w - 2, 4, v2, DARK);
        f.fill(2, 1, back + 1, w - 3, 4, v2 - 1, Blocks.AIR);
        for (int u = 3; u < w - 2; u += 4) {
            f.fill(u, 2, v2, u, 3, v2, Blocks.IRON_BARS);
        }
        f.fill(mid - 1, 1, v2, mid + 1, 3, v2, Blocks.AIR);
        f.set(mid - 1, 0, v2 + 1, stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH));
        f.set(mid, 0, v2 + 1, stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH));
        f.set(mid + 1, 0, v2 + 1, stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH));
        paddle(f, mid, 4, v2 + 1);
        f.set(mid - 3, 3, v2 + 1, HANGING_LANTERN);
        f.set(mid + 3, 3, v2 + 1, HANGING_LANTERN);
        // the desk, with its papers and its chair
        f.fill(mid - 2, 1, cells + 3, mid + 1, 1, cells + 3, slab(Blocks.DARK_OAK_SLAB, SlabType.TOP));
        f.set(mid - 2, 2, cells + 3, Blocks.LANTERN);
        f.set(mid + 1, 2, cells + 3, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true));
        spot(f, "captain", mid, 1, cells + 2);
        spot(f, "station", mid, 1, v2 - 1);
        f.set(2, 1, v2 - 1, Blocks.BARREL);
        f.set(2, 1, v2 - 2, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.EAST));
        f.fill(w - 3, 1, v2 - 2, w - 3, 2, v2 - 1, Blocks.BOOKSHELF);
        f.set(mid, 4, cells + 4, HANGING_LANTERN);
        // two cells: stone, a mat, one high window
        f.fill(2, 0, back + 1, w - 3, 0, cells, Blocks.COBBLED_DEEPSLATE);
        f.fill(2, 1, cells, w - 3, 4, cells, Blocks.IRON_BARS);
        f.fill(mid, 1, back + 1, mid, 4, cells, Blocks.DEEPSLATE_BRICKS);
        for (int s = 0; s < 2; s++) {
            int cu = s == 0 ? (2 + mid) / 2 : (mid + w - 2) / 2;
            BlockState low = Blocks.IRON_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING, Direction.NORTH);
            f.set(cu, 1, cells, low.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
            f.set(cu, 2, cells, low.setValue(net.minecraft.world.level.block.DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
            f.set(cu - 1, 1, back + 1, Blocks.BROWN_CARPET);
            f.set(cu - 1, 1, back + 2, Blocks.BROWN_CARPET);
            f.set(cu, 3, back, Blocks.IRON_BARS);
            f.set(cu + 1, 4, back + 2, Blocks.CHAIN);
            spot(f, "cell" + s, cu, 1, back + 2);
        }
        roof(f, 0, back - 1, w - 1, v2 + 2, 5, Blocks.WHITE_TERRACOTTA);
    }

    /**
     * The small Naka shrine: a red gate, a stone path between lanterns, and one room of straw mats. Seven mats lie along the back
     * wall; the seventh from the right hides what is below. Its middle is {@code cu}; it runs from {@code v0} seventeen blocks forward.
     */
    static void nakaShrine(LotFrame f, int cu, int v0) {
        int u1 = cu - 5, u2 = cu + 5, v1 = v0, v2 = v0 + 8;
        Landmarks.torii(f, cu, v0 + 16, 2);
        for (int v = v2 + 3; v <= v0 + 17; v++) {
            f.fill(cu, -1, v, cu, -1, v, Blocks.STONE_BRICKS);
            f.set(cu - 1, -1, v, (v & 1) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE);
            f.set(cu + 1, -1, v, (v & 1) == 0 ? Blocks.COBBLESTONE : Blocks.MOSSY_COBBLESTONE);
        }
        stoneLantern(f, cu - 3, v2 + 4);
        stoneLantern(f, cu + 3, v2 + 4);
        f.fill(u1, -1, v1, u2, 0, v2 + 1, Blocks.STONE_BRICKS);
        f.fill(cu - 1, 0, v2 + 2, cu + 1, 0, v2 + 2, stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH));
        f.fill(u1 + 1, 0, v1 + 1, u2 - 1, 0, v2 - 1, DARK_PLANKS);
        f.walls(u1, 1, v1, u2, 4, v2, DARK_PLANKS);
        for (int u = u1; u <= u2; u += 5) {
            f.fill(u, 1, v1, u, 4, v1, Blocks.RED_CONCRETE);
            f.fill(u, 1, v2, u, 4, v2, Blocks.RED_CONCRETE);
        }
        f.fill(u1 + 1, 1, v1 + 1, u2 - 1, 4, v2 - 1, Blocks.AIR);
        f.fill(cu - 1, 1, v2, cu + 1, 3, v2, Blocks.AIR);
        for (int s = -1; s <= 1; s += 2) {
            f.fill(cu + s * 3, 2, v2, cu + s * 3, 3, v2, Blocks.WHITE_STAINED_GLASS_PANE);
        }
        // the mats: a plain floor, and at the back the row of seven
        for (int u = u1 + 1; u < u2; u++) {
            for (int v = v1 + 1; v < v2; v++) {
                f.set(u, 0, v, mat(u / 2 + v / 2));
            }
        }
        for (int i = 0; i < 7; i++) {
            BlockState row = i == 0 ? NoirmBlocks.SEALED_TATAMI.get().defaultBlockState() : NoirmBlocks.TATAMI.get().defaultBlockState();
            f.set(cu - 3 + i, 0, v1 + 2, row.setValue(RotatedPillarBlock.AXIS, i % 2 == 0 ? Direction.Axis.Z : Direction.Axis.X));
        }
        spot(f, "tatami", cu - 3, 0, v1 + 2);
        spot(f, "shrine", cu, 1, v1 + 5);
        // the altar: an old mirror between candles
        f.fill(cu - 1, 1, v1 + 1, cu + 1, 1, v1 + 1, slab(Blocks.DARK_OAK_SLAB, SlabType.TOP));
        f.set(cu, 2, v1 + 1, Blocks.LANTERN);
        f.set(cu - 1, 2, v1 + 1, Blocks.RED_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
        f.set(cu + 1, 2, v1 + 1, Blocks.RED_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2).setValue(CandleBlock.LIT, true));
        f.fill(cu, 3, v1 + 1, cu, 3, v1 + 1, Blocks.RED_WOOL);
        roof(f, u1 - 1, v1 - 1, u2 + 1, v2 + 2, 5, DARK_PLANKS);
        f.set(cu, 4, v2 + 1, Blocks.BELL.defaultBlockState().setValue(net.minecraft.world.level.block.BellBlock.ATTACHMENT,
                net.minecraft.world.level.block.state.properties.BellAttachType.CEILING));
    }

    // ================================================================ the Hyūga

    private static void hyuga(LotFrame f) {
        int w = f.w, d = f.d, mid = w / 2, inner = d - 26;
        wall(f, 0, 0, w - 1, d - 1, 4, Blocks.POLISHED_ANDESITE, Blocks.WHITE_CONCRETE, Blocks.CALCITE, mid, 2);
        gate(f, mid, d - 1, 2, 5, Blocks.STRIPPED_SPRUCE_LOG);
        // the front court: raked stone with the branch families on both sides
        for (int v = inner + 1; v < d - 1; v++) {
            f.fill(mid - 6, -1, v, mid + 6, -1, v, (v & 1) == 0 ? Blocks.CALCITE : Blocks.DIORITE);
            f.fill(mid - 1, -1, v, mid + 1, -1, v, Blocks.POLISHED_ANDESITE);
        }
        f.fill(mid - 1, -1, d - 1, mid + 1, -1, d - 1, Blocks.POLISHED_ANDESITE);
        for (int s = 0; s < 2; s++) {
            Direction front = s == 0 ? Direction.EAST : Direction.WEST;
            int a = s == 0 ? 3 : mid + 9, b = s == 0 ? mid - 9 : w - 4;
            part(f, a, d - 13, b, d - 3, front, ClanCompounds::branch);
            part(f, a, d - 25, b, d - 15, front, ClanCompounds::branch);
            spot(f, "branch" + (2 * s), (a + b) / 2, 1, d - 8);
            spot(f, "branch" + (2 * s + 1), (a + b) / 2, 1, d - 20);
        }
        pine(f, mid - 5, d - 14, 6, Blocks.SPRUCE_LEAVES);
        pine(f, mid + 5, d - 14, 6, Blocks.SPRUCE_LEAVES);
        // the inner wall: this far, and no further, for those with the seal
        for (int u = 1; u < w - 1; u++) {
            if (Math.abs(u - mid) > 2) {
                f.fill(u, 0, inner, u, 3, inner, (u - mid) % 6 == 0 ? Blocks.CALCITE : Blocks.WHITE_CONCRETE);
                f.set(u, 4, inner, slab(SLATE_SLAB, SlabType.BOTTOM));
            }
        }
        gate(f, mid, inner, 2, 5, Blocks.STRIPPED_SPRUCE_LOG);
        spot(f, "inner_gate", mid, 0, inner + 1);
        // the main house on its terrace
        hall(f, mid - 11, 4, mid + 11, 13, 2, Blocks.WHITE_CONCRETE, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS);
        f.fill(mid - 1, 5, 5, mid + 1, 6, 5, Blocks.WHITE_WOOL);
        f.set(mid, 5, 5, Blocks.LIGHT_BLUE_WOOL);
        spot(f, "head", mid, 3, 7);
        spot(f, "child", mid + 7, 3, 9);
        for (int v = 19; v < inner; v++) {
            f.fill(mid - 1, -1, v, mid + 1, -1, v, Blocks.POLISHED_ANDESITE);
        }
        // the dojo
        part(f, 2, 3, 15, inner - 2, Direction.EAST, ClanCompounds::dojo);
        // the garden
        int g1 = mid + 15, g2 = w - 3;
        for (int u = g1; u <= g2; u++) {
            for (int v = 3; v < inner - 1; v++) {
                f.set(u, -1, v, (v + (int) (1.6 * Math.sin(u * 0.7))) % 2 == 0 ? Blocks.CALCITE : Blocks.DIORITE);
            }
        }
        pond(f, (g1 + g2) / 2 + 1, 14, 5, 5);
        spot(f, "pond", (g1 + g2) / 2 - 5, 0, 14);
        for (int[] stone : new int[][] {{g1 + 2, 5}, {g1 + 3, 6}, {g2 - 2, 20}, {g1 + 1, 19}}) {
            f.set(stone[0], 0, stone[1], Blocks.MOSSY_COBBLESTONE);
            f.set(stone[0], -1, stone[1], Blocks.MOSS_BLOCK);
        }
        stoneLantern(f, g1 + 2, 9);
        stoneLantern(f, g2 - 1, 8);
        pine(f, g1 + 6, 5, 6, Blocks.SPRUCE_LEAVES);
        pine(f, g2 - 2, 5, 8, Blocks.SPRUCE_LEAVES);
        pine(f, g1 + 1, 21, 5, Blocks.SPRUCE_LEAVES);
        Buildings.tree(f, g2 - 3, 21, 5, 0);
    }

    /** A branch family's house: small, low, without a veranda. */
    private static void branch(LotFrame f) {
        int u2 = f.w - 2, v2 = f.d - 4, mid = f.w / 2;
        f.fill(1, -1, 1, u2, 0, v2, Blocks.SPRUCE_PLANKS);
        f.walls(1, 1, 1, u2, 3, v2, Blocks.WHITE_CONCRETE);
        for (int[] c : new int[][] {{1, 1}, {1, v2}, {u2, 1}, {u2, v2}}) {
            f.fill(c[0], 1, c[1], c[0], 3, c[1], Blocks.STRIPPED_SPRUCE_LOG);
        }
        f.fill(2, 1, 2, u2 - 1, 3, v2 - 1, Blocks.AIR);
        for (int u = 2; u < u2; u++) {
            for (int v = 2; v < v2; v++) {
                f.set(u, 0, v, mat(u / 2 + v));
            }
        }
        f.fill(mid, 1, v2, mid, 2, v2, Blocks.AIR);
        f.set(mid, 0, v2 + 1, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
        f.set(3, 2, v2, Blocks.WHITE_STAINED_GLASS_PANE);
        f.set(u2 - 2, 2, v2, Blocks.WHITE_STAINED_GLASS_PANE);
        Buildings.bed(f, 2, 3, 1);
        Buildings.bed(f, u2 - 1, 3, 1);
        f.set(mid, 1, 2, Blocks.SPRUCE_LOG);
        f.set(mid, 2, 2, Blocks.LANTERN);
        Buildings.pitchedRoofOf(f, 0, 0, f.w - 1, v2 + 1, 4, Blocks.WHITE_CONCRETE, SLATE_STAIRS, SLATE_SLAB);
    }

    /** The dojo: one long polished floor with the eight trigrams set into it. */
    private static void dojo(LotFrame f) {
        int u2 = f.w - 2, v2 = f.d - 3, mid = f.w / 2, cv = (1 + v2) / 2;
        f.fill(0, -1, 0, f.w - 1, -1, v2 + 1, Blocks.STONE_BRICKS);
        f.fill(1, 0, 1, u2, 0, v2, Blocks.STRIPPED_SPRUCE_WOOD);
        f.walls(1, 1, 1, u2, 4, v2, Blocks.WHITE_CONCRETE);
        for (int u = 1; u <= u2; u += 3) {
            f.fill(u, 1, 1, u, 4, 1, Blocks.STRIPPED_SPRUCE_LOG);
            f.fill(u, 1, v2, u, 4, v2, Blocks.STRIPPED_SPRUCE_LOG);
        }
        f.fill(2, 1, 2, u2 - 1, 4, v2 - 1, Blocks.AIR);
        for (int u = 2; u < u2; u++) {
            if ((u - 1) % 3 != 0) {
                f.fill(u, 1, v2, u, 3, v2, Math.abs(u - mid) <= 1 ? Blocks.AIR : Blocks.WHITE_STAINED_GLASS_PANE);
            }
        }
        f.fill(mid - 1, 1, v2, mid + 1, 3, v2, Blocks.AIR);
        f.fill(mid - 1, 0, v2 + 1, mid + 1, 0, v2 + 1, stairs(Blocks.STONE_BRICK_STAIRS, Direction.NORTH));
        int r = Math.min(mid - 2, cv - 2);
        for (int du = -r; du <= r; du++) {
            for (int dv = -r; dv <= r; dv++) {
                double at = Math.sqrt(du * du + dv * dv);
                if (at <= r + 0.3) {
                    boolean ring = Math.abs(at - r) < 0.6, half = dv < 0 ? du > -at * 0.35 : du > at * 0.35;
                    f.set(mid + du, 0, cv + dv, ring ? Blocks.STRIPPED_DARK_OAK_WOOD : at < r * 0.62 ? half ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_BLACKSTONE : Blocks.STRIPPED_BIRCH_WOOD);
                }
            }
        }
        spot(f, "dojo", mid, 1, 3);
        f.set(2, 4, 2, HANGING_LANTERN);
        f.set(u2 - 1, 4, 2, HANGING_LANTERN);
        f.set(2, 4, v2 - 1, HANGING_LANTERN);
        f.set(u2 - 1, 4, v2 - 1, HANGING_LANTERN);
        roof(f, 0, 0, f.w - 1, v2 + 1, 5, Blocks.WHITE_CONCRETE);
    }

    // ================================================================ gardens

    /** A pond with an uneven edge of stones, {@code ru} wide and {@code rv} deep to each side. */
    private static void pond(LotFrame f, int cu, int cv, int ru, int rv) {
        for (int du = -ru - 1; du <= ru + 1; du++) {
            for (int dv = -rv - 1; dv <= rv + 1; dv++) {
                double r = Math.sqrt(du * du / (double) (ru * ru) + dv * dv / (double) (rv * rv)) + 0.07 * Math.sin(3 * Math.atan2(dv, du) + 1);
                if (r <= 1) {
                    f.set(cu + du, -3, cv + dv, Blocks.CLAY);
                    f.set(cu + du, -2, cv + dv, r > 0.75 ? Blocks.CLAY : Blocks.WATER);
                    f.set(cu + du, -1, cv + dv, Blocks.WATER);
                    f.set(cu + du, 0, cv + dv, (du * 7 + dv * 13) % 23 == 5 ? Blocks.LILY_PAD : Blocks.AIR);
                } else if (r <= 1.22) {
                    f.set(cu + du, -1, cv + dv, (du + dv) % 3 == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE);
                }
            }
        }
    }

    /** A garden pine: a bent trunk with flat pads of needles at different heights. */
    private static void pine(LotFrame f, int u, int v, int high, Block needles) {
        BlockState leaf = leaves(needles);
        int lean = f.rnd.nextInt(3) - 1, top = high;
        for (int y = 0; y < top; y++) {
            f.set(u + (y > high / 2 ? lean : 0), y, v, Blocks.SPRUCE_LOG);
        }
        int[][] pads = {{0, top, 2}, {lean + 2, top - 2, 1}, {lean - 2, top - 3, 1}, {lean, Math.max(3, top - 4), 2}};
        for (int[] pad : pads) {
            int cu = u + (pad[1] > high / 2 ? lean : 0) + (pad[0] - lean) * (pad[2] == 1 ? 1 : 0), cy = pad[1], r = pad[2];
            for (int a = -r; a <= r; a++) {
                for (int b = -r; b <= r; b++) {
                    if (Math.abs(a) + Math.abs(b) <= r + 1 && f.get(cu + a, cy, v + b).isAir()) {
                        f.set(cu + a, cy, v + b, leaf);
                    }
                }
            }
            if (r > 1 && f.get(cu, cy + 1, v).isAir()) {
                f.set(cu, cy + 1, v, leaf);
            }
        }
    }
}
