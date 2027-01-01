package com.senrigan.world;

import com.senrigan.Senrigan;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** How a chunk of the land is drawn and handed over: the same as ever in old worlds, with everything in it, and quickly. */
@GameTestHolder(Senrigan.ID)
@PrefixGameTestTemplate(false)
public final class LandMakingGameTests {
    private LandMakingGameTests() {}

    private static ProtoChunk empty(GameTestHelper helper, int x, int z) {
        return new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, LevelHeightAccessor.create(-64, 576), helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME), null);
    }

    /**
     * Worlds from before 0.68.0 go on exactly as they began: this number stands for every block of six chunks as 0.67.0 made them. If this fails,
     * somebody's world gets a seam at the edge of what they have seen: give the change a make of its own ({@code Atlas#make}).
     */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_map", timeoutTicks = 1200)
    public static void oldWorldsGoOnAsTheyBegan(GameTestHelper helper) {
        Builder builder = new Builder(AtlasMap.of(4242, 1));
        long hash = 7;
        for (int[] at : new int[][] {{0, 0}, {200, 130}, {-310, 90}, {400, -400}, {-500, -500}, {640, 200}}) {
            ProtoChunk c = empty(helper, at[0], at[1]);
            builder.build(c, null, false, false);
            for (var section : c.getSections()) {
                for (int k = 0; k < 4096; k++) {
                    BlockState s = section.getBlockState(k & 15, k >> 8, k >> 4 & 15);
                    hash = hash * 31 + BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString().hashCode();
                }
            }
        }
        helper.assertTrue(hash == OLD, "the old land has changed: " + hash + "L");
        helper.succeed();
    }

    private static final long OLD = 5838367986612753915L;

    /** Our own ores and sculk lie in the ground about as thick as Minecraft would lay them, and sculk only in the deep dark. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_map", timeoutTicks = 1200)
    public static void theGroundHoldsItsOres(GameTestHelper helper) {
        AtlasMap map = AtlasMap.of(4242, 2);
        Builder builder = new Builder(map, true);
        Block[] kinds = {Blocks.COAL_ORE, Blocks.COPPER_ORE, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
                Blocks.DEEPSLATE_DIAMOND_ORE};
        int[] least = {40, 30, 15, 9, 9, 15, 6, 6}, count = new int[kinds.length];
        int n = 0, dark = 0, sculk = 0, astray = 0, things = 0;
        for (int x = -400; x < 400; x += 100) {
            for (int z = -400; z < 400; z += 100) {
                ProtoChunk c = empty(helper, x, z);
                builder.build(c, null, false, false);
                n++;
                boolean deep = false;
                for (int k = 0; k < 256; k++) {
                    deep |= SenriganBiomes.darkFrom(map.column((x << 4) + (k & 15), (z << 4) + (k >> 4)), 2) > -64;
                }
                dark += deep ? 1 : 0;
                int here = 0;
                for (var section : c.getSections()) {
                    for (int k = 0; k < 4096 && !section.hasOnlyAir(); k++) {
                        Block b = section.getBlockState(k & 15, k >> 8, k >> 4 & 15).getBlock();
                        for (int i = 0; i < kinds.length; i++) {
                            count[i] += b == kinds[i] ? 1 : 0;
                        }
                        here += b == Blocks.SCULK ? 1 : 0;
                        things += b == Blocks.SCULK_SENSOR || b == Blocks.SCULK_CATALYST || b == Blocks.SCULK_SHRIEKER ? 1 : 0;
                    }
                }
                sculk += here;
                astray += deep ? 0 : here;
                things -= c.getBlockEntityNbts().size();
            }
        }
        for (int i = 0; i < kinds.length; i++) {
            helper.assertTrue(count[i] > least[i] * n && count[i] < least[i] * 6 * n, kinds[i] + ": " + count[i] + " in " + n + " chunks");
        }
        helper.assertTrue(astray == 0 && (dark == 0 || sculk > 0), sculk + " sculk in " + dark + " chunks of deep dark, " + astray + " elsewhere");
        helper.assertTrue(things == 0, "sensors without a memory of their own: " + things);
        helper.succeed();
    }

    /** Whatever is drawn on a chunk stands in it afterwards, from one kind of block to more than a section can list. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_map")
    public static void aChunkHoldsWhatWasDrawn(GameTestHelper helper) {
        List<BlockState> all = new ArrayList<>();
        for (Block b : BuiltInRegistries.BLOCK) {
            if (!b.defaultBlockState().hasBlockEntity()) {
                all.add(b.defaultBlockState());
            }
        }
        Random r = new Random(5);
        int[] kinds = {1, 2, 9, 40, 200, 500};
        Spot[] spots = new Spot[Builder.SIDE * Builder.SIDE];
        ProtoChunk c = empty(helper, 3, -7);
        Canvas canvas = new Canvas(c, spots);
        BlockState[] want = new BlockState[kinds.length * 4096];
        for (int k = 0; k < want.length; k++) {
            want[k] = all.get(r.nextInt(kinds[k >> 12]) * 7 % all.size());
            canvas.set(c.getPos().getMinBlockX() + (k & 15), -64 + (k >> 8), c.getPos().getMinBlockZ() + (k >> 4 & 15), want[k]);
        }
        canvas.finish();
        for (int k = 0; k < want.length; k++) {
            BlockState is = c.getSection(k >> 12).getBlockState(k & 15, k >> 8 & 15, k >> 4 & 15);
            helper.assertTrue(is == want[k], "block " + k + " is " + is + ", not " + want[k]);
        }
        helper.succeed();
    }

    /** The far view knows from which height on water freezes and snow lies, as our biome files say it. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_map")
    public static void farWaterFreezesWhereItDoes(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        String[] names = SenriganBiomes.names();
        for (int i = 0; i < names.length; i++) {
            var biome = biomes.getOrThrow(ResourceKey.create(Registries.BIOME, new ResourceLocation(names[i])));
            int from = SenriganBiomes.freezes(i);
            for (int y : new int[] {64, 90, 130, 200, 260, 320}) { // (the game lets the line wander by some blocks)
                if (Math.abs(y - from) > 24) {
                    helper.assertTrue(biome.coldEnoughToSnow(new BlockPos(8, y, 8)) == y > from, names[i] + " at height " + y + ", said to freeze from " + from);
                }
            }
        }
        helper.succeed();
    }
}
