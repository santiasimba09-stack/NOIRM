package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.config.NoirmConfig;
import com.noirm.registry.NoirmBlocks;
import com.noirm.world.Destruction;
import com.noirm.world.ground.Craters;
import com.noirm.world.ground.GroundMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The ground in a fight (docs/WAVE_SENRIGAN_1.md): wide, never deep; hard blocks pass the blow on; scars stay and grow over. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public class GroundGameTests {
    private static final int HALF = 10, THICK = 9, UP = 24;

    /** A block of land in the air over the test, {@code THICK} deep, with nothing else round it. Its top layer is at the returned position. */
    private static BlockPos land(GameTestHelper helper, BlockState top, BlockState under) {
        ServerLevel level = helper.getLevel();
        Destruction.testScars = true;
        BlockPos mid = helper.absolutePos(new BlockPos(1, UP, 1));
        for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-HALF, -THICK, -HALF), mid.offset(HALF, 14, HALF))) {
            BlockState state = pos.getY() > mid.getY() ? Blocks.AIR.defaultBlockState() : pos.getY() == mid.getY() ? top : under;
            level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        GroundMemory.of(level).forget(mid, HALF + 4);
        return mid;
    }

    private static void clear(GameTestHelper helper, BlockPos mid) {
        Destruction.testScars = false;
        for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-HALF - 2, -THICK - 2, -HALF - 2), mid.offset(HALF + 2, 14, HALF + 2))) {
            helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        GroundMemory.of(helper.getLevel()).forget(mid, HALF + 4);
        TestKit.clearStrays(helper);
    }

    /** How deep the deepest hole is, and how many columns are lower than they were. */
    private static int[] holes(ServerLevel level, BlockPos mid) {
        int deepest = 0, columns = 0;
        for (int x = -HALF; x <= HALF; x++) {
            for (int z = -HALF; z <= HALF; z++) {
                int deep = 0;
                while (deep < THICK && !level.getBlockState(mid.offset(x, -deep, z)).blocksMotion()) {
                    deep++;
                }
                deepest = Math.max(deepest, deep);
                columns += deep > 0 ? 1 : 0;
            }
        }
        return new int[] {deepest, columns};
    }

    @GameTest(template = "empty", batch = "noirm_ground_deep")
    public static void aHundredJutsuOnOneSpotStayTwoDeep(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos mid = land(helper, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        try {
            int broken = Destruction.crater(level, Vec3.atBottomCenterOf(mid.above()), 4f, 2f);
            int[] first = holes(level, mid);
            helper.assertTrue(broken > 40 && first[0] == 2 && first[1] > 45, "one blast: wide and two deep, not " + first[0] + " deep, " + first[1] + " wide");
            for (int i = 0; i < 100; i++) { // everybody fights from the bottom of the hole
                int floor = 0;
                while (level.getBlockState(mid.below(floor)).isAir() && floor < THICK) {
                    floor++;
                }
                Vec3 feet = Vec3.atBottomCenterOf(mid.below(floor - 1));
                switch (i % 4) {
                    case 0 -> Destruction.crater(level, feet, 3.5f, 3f);
                    case 1 -> Craters.dig(level, feet.add(0, -0.3, 0), 2.4f, 2f, Craters.Kind.SLAM);
                    case 2 -> Destruction.natureImpact(level, feet, new Vec3(1, 0, 0.3), Nature.WIND, 4f, 2f);
                    default -> Destruction.natureImpact(level, feet, Nature.LIGHTNING, 4f, 2f);
                }
            }
            int[] last = holes(level, mid);
            helper.assertTrue(last[0] == 2, "a hundred later it is still two deep, not " + last[0]);
            helper.assertTrue(Destruction.pending() == 0 || !Destruction.willRestore(mid), "and none of it grows back over anybody");
        } finally {
            clear(helper, mid);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_ground_hard")
    public static void aBlowTooWeakForTheStoneGoesToTheSide(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos mid = land(helper, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        try {
            for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-3, -3, -3), mid.offset(3, 0, 3))) {
                level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            int broken = Destruction.crater(level, Vec3.atBottomCenterOf(mid.above()), 2.2f, 1f);
            helper.assertTrue(level.getBlockState(mid).is(Blocks.OBSIDIAN), "the obsidian holds");
            helper.assertTrue(broken > 4, "and the ground beside it takes the blow: " + broken);
            helper.assertTrue(holes(level, mid)[0] <= 2, "never deep");
            // A wall in the way: what it can break, it breaks, above the ground.
            for (BlockPos pos : BlockPos.betweenClosed(mid.offset(6, 1, -4), mid.offset(7, 5, 4))) {
                level.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            Destruction.crater(level, Vec3.atCenterOf(mid.offset(5, 3, 0)), 2.4f, 2f);
            helper.assertTrue(level.getBlockState(mid.offset(6, 3, 0)).isAir(), "the wall it was aimed at has a hole");
        } finally {
            clear(helper, mid);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_ground_great")
    public static void theGreatArtsStillDigAPit(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos mid = land(helper, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        try {
            Destruction.great(level, Vec3.atBottomCenterOf(mid.above()), 6f, 5f);
            helper.assertTrue(holes(level, mid)[0] >= 4, "a tailed beast's bomb goes deep: " + holes(level, mid)[0]);
            helper.assertTrue(!Destruction.willRestore(mid), "and it stays");
        } finally {
            clear(helper, mid);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_ground_age")
    public static void grassComesBackAndTheEdgesRoundOff(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos mid = land(helper, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        try {
            Destruction.crater(level, Vec3.atBottomCenterOf(mid.above()), 4f, 2f);
            int slabs = 0;
            for (BlockPos pos : BlockPos.betweenClosed(mid.offset(-HALF, 0, -HALF), mid.offset(HALF, 1, HALF))) {
                slabs += level.getBlockState(pos).is(NoirmBlocks.TORN_EARTH.get()) ? 1 : 0;
            }
            helper.assertTrue(slabs > 5, "slabs and cracks round it: " + slabs);
            int[] fresh = holes(level, mid);
            GroundMemory memory = GroundMemory.of(level);
            long now = level.getGameTime();
            helper.assertTrue(bare(level, mid.below(2)), "bare earth at the bottom");
            ages(level, mid, memory, now + 24000L * 2);
            helper.assertTrue(bare(level, mid.below(2)), "two days later too");
            ages(level, mid, memory, now + 24000L * NoirmConfig.SCAR_GRASS_DAYS.get() * 2 + 10);
            helper.assertTrue(level.getBlockState(mid.below(2)).is(Blocks.GRASS_BLOCK), "then grass creeps in and covers it");
            helper.assertTrue(holes(level, mid)[1] == fresh[1], "in the same shape");
            ages(level, mid, memory, now + 24000L * NoirmConfig.SCAR_SOFT_DAYS.get() + 10);
            int[] old = holes(level, mid);
            helper.assertTrue(old[1] > 20 && old[1] <= fresh[1], "much later it is still there, a little softer: " + old[1] + " of " + fresh[1]);
            helper.assertTrue(memory.remembered(mid.getX(), mid.getZ()) == null, "and that is how this land is now");
        } finally {
            clear(helper, mid);
        }
        helper.succeed();
    }

    /** Earth without grass: one block in six at the bottom of a crater is stony (Craters.crumble). */
    private static boolean bare(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.DIRT) || level.getBlockState(pos).is(Blocks.COARSE_DIRT);
    }

    private static void ages(ServerLevel level, BlockPos mid, GroundMemory memory, long when) {
        ChunkPos.rangeClosed(new ChunkPos(mid.offset(-HALF, 0, -HALF)), new ChunkPos(mid.offset(HALF, 0, HALF))).forEach(chunk -> memory.age(level, chunk, when));
    }

    @GameTest(template = "empty", batch = "noirm_ground_cost")
    public static void aBigCraterIsCheap(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos mid = land(helper, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.STONE.defaultBlockState());
        try {
            Destruction.crater(level, Vec3.atBottomCenterOf(mid.above()), 6f, 4f); // warm
            clear(helper, mid);
            land(helper, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.STONE.defaultBlockState());
            long before = System.nanoTime();
            int broken = Destruction.crater(level, Vec3.atBottomCenterOf(mid.above()), 6f, 4f);
            double ms = (System.nanoTime() - before) / 1e6;
            Noirm.LOGGER.info("A crater of {} blocks took {} ms", broken, ms);
            helper.assertTrue(ms < 60, "a crater of " + broken + " blocks took " + ms + " ms");
        } finally {
            clear(helper, mid);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_ground_gravel", timeoutTicks = 60)
    public static void gravelFallsOnTornEarth(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 0, 1), Blocks.STONE);
        helper.setBlock(new BlockPos(1, 1, 1), com.noirm.registry.NoirmBlocks.TORN_EARTH.get());
        helper.setBlock(new BlockPos(1, 3, 1), Blocks.GRAVEL);
        helper.succeedWhen(() -> helper.assertBlockPresent(Blocks.GRAVEL, new BlockPos(1, 1, 1)));
    }

    /** A pocket of gravel in the ceiling over an arena doesn't come down on the test ({@link TestWorld#litterFalls}). */
    @GameTest(template = "empty", batch = "noirm_ground_litter", timeoutTicks = 80)
    public static void ceilingsStayOutOfTheArenas(GameTestHelper helper) {
        for (int y = 9; y <= 12; y++) {
            helper.setBlock(new BlockPos(1, y, 1), y < 12 ? Blocks.AIR : Blocks.GRAVEL);
        }
        helper.runAfterDelay(60, () -> {
            for (int y = 1; y <= 12; y++) {
                helper.assertBlockNotPresent(Blocks.GRAVEL, new BlockPos(1, y, 1));
            }
            helper.succeed();
        });
    }
}
