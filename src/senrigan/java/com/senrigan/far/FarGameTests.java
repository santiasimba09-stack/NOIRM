package com.senrigan.far;

import com.senrigan.Senrigan;
import com.senrigan.world.AtlasMap;
import com.senrigan.world.FarLand;
import com.senrigan.world.SenriganBiomes;
import com.senrigan.world.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/** The far view: land made from the map, land remembered, and the faces both are drawn with. */
@GameTestHolder(Senrigan.ID)
@PrefixGameTestTemplate(false)
public final class FarGameTests {
    private static final long SEED = 20261230L;

    private FarGameTests() {}

    /** Flat ground of one block, with a tower of another in one corner. */
    private static FarCell cell(int ground, int tower) {
        int stone = Mats.of(Blocks.STONE.defaultBlockState(), 0), planks = Mats.of(Blocks.OAK_PLANKS.defaultBlockState(), 0);
        FarCell.Maker m = new FarCell.Maker();
        for (int c = 0; c < 256; c++) {
            if (c == 0) {
                m.add(ground, ground + tower, planks, 15);
            }
            m.add(0, ground, stone, 15);
            m.next();
        }
        return m.done();
    }

    private static int top(FarTile t, int i, int j) {
        int c = FarTile.column(i, j);
        return t.start[c] == t.start[c + 1] ? -1 : FarTile.top(t.runs[t.start[c]]);
    }

    /** A piece of land comes back from its squeezed form as it was. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_far")
    public static void farLandComesBackAsItWas(GameTestHelper helper) throws IOException {
        FarCell a = cell(130, 9), b = FarCell.unpack(a.pack(n -> n), n -> n);
        helper.assertTrue(java.util.Arrays.equals(a.start, b.start) && java.util.Arrays.equals(a.runs, b.runs), "the cell changed on its way");
        helper.assertTrue(a.pack(n -> n).length < 200, "flat land takes too much room");
        helper.succeed();
    }

    /** What somebody has seen is shown instead of the plan, at every size, and still after the world was closed. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_far")
    public static void whatYouHaveSeenIsRemembered(GameTestHelper helper) throws IOException {
        Path folder = Files.createTempDirectory("senrigan-far");
        try {
            FarStore store = new FarStore(folder, null);
            helper.assertTrue(store.keep(5, -3, cell(140, 20)), "new land is news");
            helper.assertTrue(!store.keep(5, -3, cell(140, 20)), "the same land is no news");
            helper.assertTrue(store.knows(5 * 16 + 3, -3 * 16 + 3) && !store.knows(4000, 4000), "it knows where somebody has been");
            store.save();
            FarStore later = new FarStore(folder, null);
            FarTile t = later.make(0, 2, -2); // blocks 64 to 95, -64 to -33: the chunk is its right half's upper part
            helper.assertTrue(top(t, 16, 16) == 160 && top(t, 17, 16) == 140, "the tower and the ground stand: " + top(t, 16, 16) + ", " + top(t, 17, 16));
            for (int level = 1; level < FarTile.LEVELS; level++) {
                int span = FarTile.span(level), x = 5 * 16 + 8, z = -3 * 16 + 8;
                FarTile big = later.make(level, Math.floorDiv(x, span), Math.floorDiv(z, span));
                int high = top(big, Math.floorMod(x, span) >> level, Math.floorMod(z, span) >> level) << level;
                helper.assertTrue(Math.abs(high - 140) <= 1 << level, "size " + level + " shows it at " + high);
            }
        } finally {
            try (var files = Files.walk(folder)) {
                files.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
        helper.succeed();
    }

    /** Land drawn from the map lies where the real land will be made, and costs little. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_far", timeoutTicks = 1200)
    public static void farLandFollowsTheMap(GameTestHelper helper) {
        AtlasMap map = AtlasMap.of(SEED, 2);
        FarLand land = new FarLand(map, SenriganBiomes.names());
        Mesher mesher = new Mesher();
        for (int level = 0; level < FarTile.LEVELS; level++) {
            FarTile t = land.make(level, 1, 2);
            int step = 1 << level, near = 0;
            StringBuilder off = new StringBuilder();
            for (int k = 0; k < 64; k++) {
                int i = k % 8 * 4, j = k / 8 * 4;
                Spot s = map.column(FarTile.span(level) + i * step + step / 2, 2 * FarTile.span(level) + j * step + step / 2);
                double y = Math.max(s.height, s.wet() ? s.water : -999) - FarTile.BOTTOM;
                boolean reaches = top(t, i, j) * step >= y - 3 * step - 4; // trees and houses may stand on it
                near += reaches ? 1 : 0;
                if (!reaches && off.length() < 200) {
                    off.append(' ').append(i).append(',').append(j).append(": ").append(top(t, i, j) * step).append(" for ").append(Math.round(y)).append(s.wet() ? " wet" : "");
                }
            }
            helper.assertTrue(near >= 58, "size " + level + ": only " + near + " of 64 columns reach the ground of the map:" + off);
            Mesher.Mesh mesh = mesher.mesh(t);
            helper.assertTrue(mesh.faces.length > 0 && mesh.faces.length < 9000, "size " + level + " has " + mesh.faces.length + " faces");
        }
        helper.succeed();
    }

    /** A chunk of the real world is read as it stands: its top is where the world's top is. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_far")
    public static void aRealChunkIsReadAsItStands(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, helper.absolutePos(new BlockPos(1, 1, 1))); // under the open sky
        level.setBlockAndUpdate(at, Blocks.GOLD_BLOCK.defaultBlockState());
        helper.runAfterDelay(20, () -> { // the light must have settled
            FarCell c = new FarSeen(level.getChunkAt(at)).cell();
            level.removeBlock(at, false);
            int k = (at.getZ() & 15) * 16 + (at.getX() & 15);
            boolean gold = false;
            StringBuilder seen = new StringBuilder();
            for (int r = c.start[k]; r < c.start[k + 1]; r++) {
                seen.append(' ').append(Mats.name(FarTile.mat(c.runs[r]))).append(' ').append(FarTile.top(c.runs[r]) + FarTile.BOTTOM);
                gold |= Mats.get(FarTile.mat(c.runs[r])).block() == Blocks.GOLD_BLOCK && FarTile.top(c.runs[r]) == at.getY() + 1 - FarTile.BOTTOM;
            }
            helper.assertTrue(gold, "the block of gold at " + at.getY() + " was not seen, but" + seen);
            helper.succeed();
        });
    }

    /** Small plants are nothing from afar, plants under water are water, and trees, lamps and stairs still show. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_far")
    public static void smallPlantsAreNotBlocksFromAfar(GameTestHelper helper) {
        int plains = Mats.biome("minecraft:plains"), water = Mats.of(Blocks.WATER.defaultBlockState(), plains);
        for (var b : new net.minecraft.world.level.block.Block[] {Blocks.GRASS, Blocks.FERN, Blocks.TALL_GRASS, Blocks.POPPY, Blocks.SUGAR_CANE, Blocks.VINE}) {
            helper.assertTrue(Mats.of(b.defaultBlockState(), plains) == Mats.NONE, b + " would stand as a block");
        }
        for (var b : new net.minecraft.world.level.block.Block[] {Blocks.SEAGRASS, Blocks.TALL_SEAGRASS, Blocks.KELP, Blocks.KELP_PLANT}) {
            helper.assertTrue(Mats.of(b.defaultBlockState(), plains) == water, b + " would be a hole in the sea");
        }
        for (var b : new net.minecraft.world.level.block.Block[] {Blocks.OAK_LEAVES, Blocks.LANTERN, Blocks.TORCH, Blocks.OAK_STAIRS, Blocks.GRASS_BLOCK}) {
            helper.assertTrue(Mats.of(b.defaultBlockState(), plains) != Mats.NONE, b + " would be missing");
        }
        helper.succeed();
    }

    /** A chunk read from the game's own file is the same far land as the one read while it is loaded. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_far")
    public static void theDiskTellsTheSame(GameTestHelper helper) {
        var level = helper.getLevel();
        var chunk = level.getChunkAt(helper.absolutePos(BlockPos.ZERO));
        helper.runAfterDelay(20, () -> {
            try {
                Path folder = Files.createTempDirectory("senrigan-disk");
                Path file = folder.resolve("r.0.0.mca");
                int i = (chunk.getPos().z & 31) * 32 + (chunk.getPos().x & 31);
                try (RegionFile region = new RegionFile(file, folder, false); var out = region.getChunkDataOutputStream(chunk.getPos())) {
                    NbtIo.write(ChunkSerializer.write(level, chunk), out);
                }
                FarCell live = new FarSeen(chunk).cell(), read;
                try (FarDisk disk = new FarDisk()) {
                    read = disk.read(file, 0, k -> true)[i];
                }
                Files.delete(file);
                Files.delete(folder);
                helper.assertTrue(read != null, "nothing was read");
                helper.assertTrue(java.util.Arrays.equals(live.start, read.start) && java.util.Arrays.equals(live.runs, read.runs), "read " + read.runs.length + " pieces, standing there " + live.runs.length);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            helper.succeed();
        });
    }
}
