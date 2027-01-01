package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.speed.Causes;
import com.noirm.speed.QuickStart;
import com.noirm.speed.Saving;
import com.noirm.speed.Sight;
import com.noirm.world.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The speed side (docs/WAVE_SENRIGAN_1.md): what may be left out, and that nothing is lost by it. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public class SpeedGameTests {
    @GameTest(template = "empty", batch = "noirm_speed_sight")
    public static void onlyAWholeWallHidesSomebody(GameTestHelper helper) {
        BlockPos base = helper.absolutePos(new BlockPos(1, 0, 1)).atY(260); // over every hill
        var level = helper.getLevel();
        Vec3 eye = new Vec3(base.getX() + 0.5, base.getY() + 1.6, base.getZ() - 7.5);
        AABB body = new AABB(base.getX() + 0.2, base.getY(), base.getZ() + 2.2, base.getX() + 0.8, base.getY() + 1.8, base.getZ() + 2.8);
        try {
            helper.assertTrue(!Sight.behindWalls(level, eye, body), "nothing between: seen");
            wall(helper, base, Blocks.STONE);
            helper.assertTrue(Sight.behindWalls(level, eye, body), "a whole wall hides them");
            helper.assertTrue(!Sight.behindWalls(level, body.getCenter().add(0, 0, -1), body), "never hidden from close by");
            level.setBlockAndUpdate(base.above(), Blocks.GLASS.defaultBlockState());
            helper.assertTrue(!Sight.behindWalls(level, eye, body), "a window at head height shows them");
            wall(helper, base, Blocks.OAK_LEAVES);
            helper.assertTrue(!Sight.behindWalls(level, eye, body), "leaves have holes: seen");
        } finally {
            wall(helper, base, Blocks.AIR);
        }
        helper.succeed();
    }

    private static void wall(GameTestHelper helper, BlockPos base, net.minecraft.world.level.block.Block block) {
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-3, -3, 0), base.offset(3, 5, 0))) {
            helper.getLevel().setBlockAndUpdate(p, block.defaultBlockState());
        }
    }

    @GameTest(template = "empty", batch = "noirm_speed_orbs")
    public static void experienceClumpsAndKeepsEveryPoint(GameTestHelper helper) {
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1.2, 1.5));
        int[] worth = {3, 7, 11, 1, 1, 37};
        for (int w : worth) {
            helper.getLevel().addFreshEntity(new ExperienceOrb(helper.getLevel(), at.x, at.y, at.z, w));
        }
        var orbs = helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, new AABB(at, at).inflate(3));
        int sum = orbs.stream().mapToInt(o -> o.value).sum();
        orbs.forEach(ExperienceOrb::discard);
        helper.assertTrue(orbs.size() == 1 && sum == 60, "six drops become one of 60: " + orbs.size() + " of " + sum);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_speed_rules")
    public static void savingAndTheStartKeepToTheirRules(GameTestHelper helper) {
        helper.assertTrue(Saving.leaves(6000, 12f), "the five-minute sweep is left to the ticks");
        helper.assertTrue(!Saving.leaves(6000, 48f), "but not when they have no time");
        helper.assertTrue(!Saving.leaves(6001, 12f) && !Saving.leaves(0, 12f), "and a save somebody asks for is whole");
        helper.assertTrue(QuickStart.ready(441) == 441 && QuickStart.percent(40) == 40, "a server starts the plain way");
        BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(9000, 0, 9000);
        long start = System.nanoTime();
        boolean ready = Land.ready(helper.getLevel(), far);
        helper.assertTrue(!ready && System.nanoTime() - start < 20_000_000L, "land that isn't made says so at once");
        String[] cause = Causes.of(new StackTraceElement[] {new StackTraceElement("java.lang.Object", "wait", "", 1),
                new StackTraceElement("net.minecraft.server.level.ServerChunkCache", "getChunk", "", 2),
                new StackTraceElement("com.noirm.world.village.VillageCamps", "tick", "", 3)});
        helper.assertTrue(cause[0].equals("villages") && cause[1].contains("waiting_land"), "a cause names whoever asked: " + cause[0] + ", " + cause[1]);
        helper.succeed();
    }

    /** Memory running out in the middle of the light's work doesn't stop it for good: the work is taken up again (mixin/LightGoesOnMixin). */
    @GameTest(template = "empty", batch = "noirm_speed_light", timeoutTicks = 200)
    public static void lightGoesOnAfterMemoryRanOut(GameTestHelper helper) throws ReflectiveOperationException {
        var light = helper.getLevel().getChunkSource().getLightEngine();
        java.lang.reflect.Method add = java.util.Arrays.stream(light.getClass().getDeclaredMethods())
                .filter(m -> m.getParameterCount() == 4 && m.getParameterTypes()[3] == Runnable.class && m.getParameterTypes()[0] == int.class
                        && m.getParameterTypes()[1] == int.class && m.getParameterTypes()[2].isEnum()).findFirst().orElseThrow();
        add.setAccessible(true);
        Object pre = add.getParameterTypes()[2].getEnumConstants()[0];
        var at = new net.minecraft.world.level.ChunkPos(helper.absolutePos(net.minecraft.core.BlockPos.ZERO));
        var tries = new java.util.concurrent.atomic.AtomicInteger();
        add.invoke(light, at.x, at.z, pre, (Runnable) () -> {
            if (tries.incrementAndGet() == 1) {
                throw new OutOfMemoryError("(a test: the first try runs out of memory)");
            }
        });
        helper.succeedWhen(() -> helper.assertTrue(tries.get() >= 2, "the light's work is taken up again, tries " + tries.get()));
    }
}
