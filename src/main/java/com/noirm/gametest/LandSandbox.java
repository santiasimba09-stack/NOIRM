package com.noirm.gametest;

import com.noirm.world.lands.LandDensity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Generates a real patch of a world's chunks off to the side, without touching the test world: biomes,
 * terrain, surface, then each middle chunk's decoration (features, and in the NOIRM world the roads),
 * the way the server does it (caves, structures and light are left out). Tests use it to see what the
 * land features actually build, how much open ground is left to walk on, and how long it takes.
 */
final class LandSandbox {
    private LandSandbox() {}

    static final int MARGIN = 2;

    /** A generated patch: {@code size}×{@code size} decorated chunks from (cx0, cz0), with a margin around them. */
    static final class Patch {
        final int cx0, cz0, size, span;
        final ProtoChunk[] chunks;
        /** The ground's height (first free block above it) per column of the decorated area, before decoration. */
        final int[] ground;
        /** Columns under water before decoration. */
        final boolean[] wet;
        long terrainNanos, decorationNanos;

        Patch(int cx0, int cz0, int size) {
            this.cx0 = cx0;
            this.cz0 = cz0;
            this.size = size;
            this.span = size + MARGIN * 2;
            this.chunks = new ProtoChunk[span * span];
            this.ground = new int[size * 16 * size * 16];
            this.wet = new boolean[ground.length];
        }

        ProtoChunk chunk(int cx, int cz) {
            return chunks[(cx - cx0 + MARGIN) + (cz - cz0 + MARGIN) * span];
        }

        int minX() {
            return cx0 << 4;
        }

        int minZ() {
            return cz0 << 4;
        }

        int width() {
            return size * 16;
        }

        BlockState block(int x, int y, int z) {
            return chunk(x >> 4, z >> 4).getBlockState(new BlockPos(x, y, z));
        }

        int index(int x, int z) {
            return (x - minX()) + (z - minZ()) * width();
        }

        Holder<Biome> biome(int x, int z) {
            int i = index(x, z);
            return chunk(x >> 4, z >> 4).getNoiseBiome(x >> 2, ground[i] >> 2, z >> 2);
        }

        /** Whether someone can walk here: the two blocks above the old ground hold nothing solid. */
        boolean open(int x, int z) {
            int g = ground[index(x, z)];
            ProtoChunk c = chunk(x >> 4, z >> 4);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, g, z);
            for (int k = 0; k < 2; k++) {
                pos.setY(g + k);
                BlockState s = c.getBlockState(pos);
                if (!s.getCollisionShape(c, pos).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        /**
         * Draws the decorated area from above (map colours shaded by height) to a PNG, for a person to look
         * at the spacing of features. Self-checks only.
         */
        void draw(java.nio.file.Path file) {
            int w = width();
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w * 2, w * 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = minX(); x < minX() + w; x++) {
                for (int z = minZ(); z < minZ() + w; z++) {
                    ProtoChunk c = chunk(x >> 4, z >> 4);
                    int top = ground[index(x, z)] + 72;
                    pos.set(x, top, z);
                    BlockState s = c.getBlockState(pos);
                    while (s.isAir() && pos.getY() > top - 80) {
                        pos.move(0, -1, 0);
                        s = c.getBlockState(pos);
                    }
                    int rgb = s.getMapColor(c, pos).col;
                    int lift = Math.max(-40, Math.min(60, (pos.getY() - ground[index(x, z)]) * 3));
                    int r = clamp(((rgb >> 16) & 255) + lift), g = clamp(((rgb >> 8) & 255) + lift), b = clamp((rgb & 255) + lift);
                    if (!open(x, z) && !wet[index(x, z)]) {
                        r = clamp(r - 30);
                        g = clamp(g - 30);
                        b = clamp(b - 30);
                    }
                    int v = (r << 16) | (g << 8) | b;
                    int px = (x - minX()) * 2, pz = (z - minZ()) * 2;
                    img.setRGB(px, pz, v);
                    img.setRGB(px + 1, pz, v);
                    img.setRGB(px, pz + 1, v);
                    img.setRGB(px + 1, pz + 1, v);
                }
            }
            try {
                java.nio.file.Files.createDirectories(file.getParent());
                javax.imageio.ImageIO.write(img, "png", file.toFile());
            } catch (java.io.IOException e) {
                throw new RuntimeException(e);
            }
        }

        private static int clamp(int v) {
            return Math.max(0, Math.min(255, v));
        }

        /** Terrain (biomes, noise, surface) per chunk generated. */
        double terrainMs() {
            return terrainNanos / 1e6 / ((span - 2) * (span - 2));
        }

        /** Decoration per decorated chunk. */
        double decorationMs() {
            return decorationNanos / 1e6 / (size * size);
        }
    }

    /** Generates {@code size}×{@code size} chunks from (cx0, cz0) of the given world (decorated when asked). */
    static Patch generate(ServerLevel level, LandWorldgenGameTests.Lands lands, int cx0, int cz0, int size, boolean decorate) {
        Patch p = new Patch(cx0, cz0, size);
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        LandDensity.SANDBOX.set(lands.map());
        try {
            long t0 = System.nanoTime();
            for (int dz = 0; dz < p.span; dz++) {
                for (int dx = 0; dx < p.span; dx++) {
                    ChunkPos pos = new ChunkPos(cx0 - MARGIN + dx, cz0 - MARGIN + dz);
                    ProtoChunk chunk = new ProtoChunk(pos, UpgradeData.EMPTY, level, biomes, null);
                    chunk.fillBiomesFromNoise(lands.generator().getBiomeSource(), lands.random().sampler());
                    chunk.setStatus(ChunkStatus.BIOMES);
                    p.chunks[dx + dz * p.span] = chunk;
                }
            }
            for (int i = 0; i < p.chunks.length; i++) {
                int dx = i % p.span, dz = i / p.span;
                if (dx == 0 || dz == 0 || dx == p.span - 1 || dz == p.span - 1) {
                    continue; // the outer ring only lends its biomes to the surface
                }
                ProtoChunk chunk = p.chunks[i];
                WorldGenRegion one = new WorldGenRegion(level, List.of(chunk), ChunkStatus.NOISE, 0);
                lands.generator().fillFromNoise(Runnable::run, Blender.empty(), lands.random(), structures(level, one), chunk).join();
                chunk.setStatus(ChunkStatus.NOISE);
            }
            for (int dz = 1; dz < p.span - 1; dz++) {
                for (int dx = 1; dx < p.span - 1; dx++) {
                    WorldGenRegion region = region(level, p, dx, dz, ChunkStatus.SURFACE, 1, lands.seed());
                    ProtoChunk chunk = p.chunks[dx + dz * p.span];
                    lands.generator().buildSurface(region, structures(level, region), lands.random(), chunk);
                    chunk.setStatus(ChunkStatus.CARVERS);
                }
            }
            p.terrainNanos = System.nanoTime() - t0;
            for (int x = p.minX(); x < p.minX() + p.width(); x++) {
                for (int z = p.minZ(); z < p.minZ() + p.width(); z++) {
                    ProtoChunk c = p.chunk(x >> 4, z >> 4);
                    int g = c.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x & 15, z & 15) + 1;
                    p.ground[p.index(x, z)] = g;
                    p.wet[p.index(x, z)] = !c.getFluidState(new BlockPos(x, g, z)).isEmpty();
                }
            }
            if (decorate) {
                long t1 = System.nanoTime();
                for (ProtoChunk chunk : p.chunks) {
                    if (chunk.getStatus() != ChunkStatus.CARVERS) {
                        continue;
                    }
                    Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                            Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE));
                }
                for (int dz = MARGIN; dz < MARGIN + size; dz++) {
                    for (int dx = MARGIN; dx < MARGIN + size; dx++) {
                        WorldGenRegion region = region(level, p, dx, dz, ChunkStatus.FEATURES, MARGIN, lands.seed());
                        try {
                            lands.generator().applyBiomeDecoration(region, p.chunks[dx + dz * p.span], structures(level, region));
                        } catch (net.minecraft.ReportedException e) {
                            throw failed(e, p.chunks[dx + dz * p.span].getPos());
                        }
                    }
                }
                p.decorationNanos = System.nanoTime() - t1;
            }
        } finally {
            LandDensity.SANDBOX.remove();
        }
        return p;
    }

    /**
     * Tries a configured feature at (x, z) on a generated patch (dropped onto the ground there), the way
     * decoration would place it; true if it built.
     */
    static boolean placeAt(ServerLevel level, LandWorldgenGameTests.Lands lands, Patch p,
                           net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> feature, int x, int z, long seed) {
        int dx = (x >> 4) - p.cx0 + MARGIN, dz = (z >> 4) - p.cz0 + MARGIN;
        if (dx < MARGIN || dz < MARGIN || dx >= MARGIN + p.size || dz >= MARGIN + p.size) {
            return false;
        }
        LandDensity.SANDBOX.set(lands.map());
        try {
            WorldGenRegion region = region(level, p, dx, dz, ChunkStatus.FEATURES, MARGIN, lands.seed());
            int y = p.chunk(x >> 4, z >> 4).getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x & 15, z & 15) + 1;
            return feature.place(region, lands.generator(), net.minecraft.util.RandomSource.create(seed), new BlockPos(x, y, z));
        } finally {
            LandDensity.SANDBOX.remove();
        }
    }

    /**
     * A failed decoration as one line that names the feature: the test log shows only the deepest cause, which
     * never says what was being placed.
     */
    private static IllegalStateException failed(net.minecraft.ReportedException e, ChunkPos chunk) {
        Throwable root = e;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\tDescription: (\\S+)").matcher(e.getReport().getFriendlyReport());
        String feature = "a feature";
        while (m.find()) {
            feature = m.group(1); // the report's own title is "Description:" too, without the tab; the feature's comes last
        }
        IllegalStateException out = new IllegalStateException(feature + " in chunk " + chunk.x + ", " + chunk.z
                + ": " + root.getMessage());
        out.setStackTrace(root.getStackTrace());
        com.noirm.Noirm.LOGGER.error("Sandbox decoration failed: {}", out.getMessage(), root);
        return out;
    }

    private static StructureManager structures(ServerLevel level, WorldGenRegion region) {
        return level.structureManager().forWorldGenRegion(region);
    }

    /** The 3×3 chunks around one (the neighbours a step may read and write). */
    /**
     * The chunks within {@code radius} of (dx, dz) as a region that writes only to its own chunk and the ring
     * around it, as the server does. Decoration reads two chunks out (the patch's margin): vanilla lets a
     * feature read much further (deep-dark sculk wanders past the ring), and a 3×3 region crashed on it.
     */
    private static WorldGenRegion region(ServerLevel level, Patch p, int dx, int dz, ChunkStatus status, int radius, long seed) {
        List<ChunkAccess> cache = new ArrayList<>((2 * radius + 1) * (2 * radius + 1));
        for (int oz = -radius; oz <= radius; oz++) {
            for (int ox = -radius; ox <= radius; ox++) {
                cache.add(p.chunks[(dx + ox) + (dz + oz) * p.span]);
            }
        }
        return new Region(level, cache, status, seed);
    }

    /**
     * A region that rolls decoration and blurs biome edges with the sandbox's own seed. The server's region
     * uses the test world's seed, and a fresh test world gets a new one every run, so the same patch came out
     * different from run to run.
     */
    private static final class Region extends WorldGenRegion {
        private final long seed;
        private final BiomeManager biomes;

        Region(ServerLevel level, List<ChunkAccess> cache, ChunkStatus status, long seed) {
            super(level, cache, status, 1);
            this.seed = seed;
            this.biomes = new BiomeManager(this, BiomeManager.obfuscateSeed(seed));
        }

        @Override
        public long getSeed() {
            return seed;
        }

        @Override
        public BiomeManager getBiomeManager() {
            return biomes;
        }
    }
}
