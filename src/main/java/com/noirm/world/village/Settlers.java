package com.noirm.world.village;

import com.noirm.registry.NoirmEntities;
import com.noirm.entity.VillageMerchant;
import com.noirm.world.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** People who come to live where nobody was any more (at the edge of a great hole): first in tents, later in a few small houses. */
public final class Settlers {
    private static final int FLAGS = Block.UPDATE_ALL;

    private Settlers() {}

    /** The ground at a column, or null where there is water, or it is too uneven for something {@code half} wide. */
    public static BlockPos flat(ServerLevel level, int x, int z, int half, int uneven) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int dx = -half; dx <= half; dx += Math.max(1, half / 2)) {
            for (int dz = -half; dz <= half; dz += Math.max(1, half / 2)) {
                if (!Land.chunkReady(level, x + dx >> 4, z + dz >> 4)) {
                    return null;
                }
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dx, z + dz) - 1;
                BlockState state = level.getBlockState(new BlockPos(x + dx, y, z + dz));
                if (!state.getFluidState().isEmpty() || state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(Blocks.MAGMA_BLOCK)) {
                    return null;
                }
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        return high - low <= uneven ? new BlockPos(x, (low + high) / 2, z) : null;
    }

    private static void level(ServerLevel level, BlockPos mid, int half, Block ground) {
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                BlockPos p = mid.offset(dx, 0, dz);
                for (int y = 6; y > 0; y--) {
                    if (!level.getBlockState(p.above(y)).isAir()) {
                        level.setBlock(p.above(y), Blocks.AIR.defaultBlockState(), FLAGS);
                    }
                }
                level.setBlock(p, ground.defaultBlockState(), FLAGS);
                for (int y = 1; y < 5 && level.getBlockState(p.below(y)).canBeReplaced(); y++) {
                    level.setBlock(p.below(y), Blocks.DIRT.defaultBlockState(), FLAGS);
                }
            }
        }
    }

    /** One tent on {@code ground}, open towards {@code front}. */
    public static void tent(ServerLevel level, BlockPos ground, Direction front, Block cloth, Block trim) {
        level(level, ground, 2, Blocks.COARSE_DIRT);
        Direction side = front.getClockWise();
        for (int along = -2; along <= 2; along++) {
            BlockPos row = ground.above().relative(front, along);
            Block c = Math.abs(along) == 2 ? trim : cloth;
            set(level, row.relative(side, 2), c);
            set(level, row.relative(side, -2), c);
            set(level, row.relative(side, 1).above(), c);
            set(level, row.relative(side, -1).above(), c);
            set(level, row.above(2), c);
            if (along == -2) {
                for (int w = -1; w <= 1; w++) {
                    set(level, row.relative(side, w), cloth);
                }
                set(level, row.above(), cloth);
            }
        }
        BlockPos in = ground.above().relative(front, -1);
        level.setBlock(in.relative(side, 1), Blocks.BARREL.defaultBlockState(), FLAGS);
        VillageLoot.stock(level, in.relative(side, 1), VillageLoot.GARDEN);
        set(level, in, Blocks.HAY_BLOCK);
        set(level, ground.above().relative(side, -1), trim == Blocks.WHITE_WOOL ? Blocks.WHITE_CARPET : Blocks.BROWN_CARPET);
        BlockPos post = ground.above().relative(front, 3).relative(side, 2);
        if (level.getBlockState(post).canBeReplaced() && !level.getBlockState(post.below()).canBeReplaced()) {
            set(level, post, Blocks.OAK_FENCE);
            set(level, post.above(), Blocks.OAK_FENCE);
            level.setBlock(post.above(2), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false), FLAGS);
        }
    }

    private static void set(ServerLevel level, BlockPos at, Block block) {
        level.setBlock(at, block.defaultBlockState(), FLAGS);
    }

    /** Tents round a fire, and whoever sleeps in them. Returns how many people came (0: there is no room). */
    public static int camp(ServerLevel level, BlockPos near, VillagePalette palette, RandomSource random) {
        BlockPos fire = flat(level, near.getX(), near.getZ(), 7, 4);
        if (fire == null) {
            return 0;
        }
        level(level, fire, 1, Blocks.GRAVEL);
        level.setBlock(fire.above(), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true), FLAGS);
        int people = 0;
        Direction first = Direction.from2DDataValue(random.nextInt(4));
        for (int i = 0; i < 3 + random.nextInt(2); i++) {
            Direction way = i == 0 ? first : i == 1 ? first.getClockWise() : i == 2 ? first.getCounterClockWise() : first.getOpposite();
            BlockPos at = fire.relative(way, 6);
            BlockPos ground = flat(level, at.getX(), at.getZ(), 2, 3);
            if (ground == null) {
                continue;
            }
            tent(level, ground, way.getOpposite(), i % 2 == 0 ? palette.awningA : palette.awningB, i % 2 == 0 ? palette.awningB : palette.awningA);
            people += person(level, ground.above().relative(way, -3), fire, i == 1 ? VillageMerchant.Role.CHILD : VillageMerchant.Role.CIVILIAN);
            if (i == 0) {
                people += person(level, ground.above().relative(way, -3).relative(way.getClockWise()), fire, VillageMerchant.Role.CIVILIAN);
            }
        }
        return people;
    }

    /** One small house at {@code near}, its door towards {@code front}. */
    public static boolean house(ServerLevel level, BlockPos near, Direction front, VillagePalette palette, RandomSource random) {
        BlockPos ground = flat(level, near.getX(), near.getZ(), 5, 4);
        if (ground == null) {
            return false;
        }
        level(level, ground, 5, palette.ground);
        VillageCanvas canvas = new VillageCanvas(level, new BoundingBox(ground).inflatedBy(16), ground.above(), Rotation.NONE);
        canvas.loot = VillageLoot.HOUSE;
        Buildings.draw(new LotFrame(canvas, palette, new VillagePlan.Lot(VillagePlan.LotType.HOUSE, -4, -5, 4, 5, front, 1, random.nextInt(3) * 3, random.nextLong())));
        person(level, ground.above().relative(front, 6), ground, VillageMerchant.Role.CIVILIAN);
        if (random.nextBoolean()) {
            person(level, ground.above().relative(front, 6), ground, VillageMerchant.Role.CHILD);
        }
        return true;
    }

    private static int person(ServerLevel level, BlockPos at, BlockPos home, VillageMerchant.Role role) {
        VillageMerchant one = NoirmEntities.VILLAGE_MERCHANT.get().create(level);
        if (one == null) {
            return 0;
        }
        BlockPos on = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
        one.moveTo(on.getX() + 0.5, on.getY(), on.getZ() + 0.5, level.random.nextFloat() * 360f, 0f);
        one.setup(role, VillageMerchant.SHOP_GENERAL, home, home, 10);
        one.setPersistenceRequired();
        return level.addFreshEntity(one) ? 1 : 0;
    }
}
