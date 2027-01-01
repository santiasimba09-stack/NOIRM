package com.senrigan.world;

import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Noise2;
import com.senrigan.atlas.Noise3;
import com.senrigan.atlas.Rand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Turns the map into blocks, a chunk at a time: stone up to each column's height with broken faces on the steep parts, caves,
 * running and still water, then the skin of soil, plants, trees and whatever stands there. Nothing here looks at a neighbour
 * chunk, and nothing is guessed from random noise that the map doesn't already know, which is why it is quick.
 */
public final class Builder {
    static final int RIM = 2, SIDE = 16 + 2 * RIM;
    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), DEEP = Blocks.DEEPSLATE.defaultBlockState(), BEDROCK = Blocks.BEDROCK.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState(), LAVA = Blocks.LAVA.defaultBlockState();
    private static final BlockState FALLING = WATER.setValue(LiquidBlock.LEVEL, 8);
    private static final int MIN = -64, LAVA_TOP = -55;

    private final AtlasMap map;
    private final Noise3 face, hall, hall2, wormA, wormB;
    private final Noise2 mouth, deepness;
    private final Painter painter;
    private final Flora flora;
    private final Relics relics;
    /** Lays the ores, one for each thread; null when Minecraft does it. */
    private final ThreadLocal<Veins> veins;
    private final Sculk sculk;

    /** One that only makes the ground, without ores. */
    public Builder(AtlasMap map) {
        this(map, false);
    }

    Builder(AtlasMap map, boolean ores) {
        this.map = map;
        veins = ores ? ThreadLocal.withInitial(() -> new Veins(Rand.hash(map.seed(), 8, 9, 10))) : null;
        long s = Rand.hash(map.seed(), 5, 6, 7);
        sculk = new Sculk(s + 9);
        face = new Noise3(s);
        hall = new Noise3(s + 1);
        hall2 = new Noise3(s + 2);
        wormA = new Noise3(s + 3);
        wormB = new Noise3(s + 4);
        mouth = new Noise2(s + 5);
        deepness = new Noise2(s + 6);
        painter = new Painter(s + 7, map.make);
        flora = new Flora(map, s + 8);
        relics = new Relics(map);
    }

    Painter painter() {
        return painter;
    }

    Sculk sculk() {
        return sculk;
    }

    Flora flora() {
        return flora;
    }

    Relics relics() {
        return relics;
    }

    /** How far a steep face sticks out at a spot, about -1 to 1. */
    double crag(double x, double y, double z) {
        return .75 * face.at(x / 24, y / 15, z / 24) + .35 * face.at(x / 9, y / 8, z / 9);
    }

    /** A place to ask a {@link Beardifier} about, used again and again. */
    private static final class Here implements DensityFunction.FunctionContext {
        private int x, y, z;

        Here to(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }

        @Override
        public int blockX() {
            return x;
        }

        @Override
        public int blockY() {
            return y;
        }

        @Override
        public int blockZ() {
            return z;
        }
    }

    /**
     * Which 4x4x4 pieces of a chunk a building's ground reaches: asked at corners four blocks apart, one piece further out on every side, so
     * nothing slips between two corners (the smallest reach is 12 blocks wide).
     */
    private static boolean[] touched(Beardifier beard, int x0, int z0, int cells) {
        int high = cells + 2;
        boolean[] corner = new boolean[7 * 7 * (high + 1)];
        Here at = new Here();
        for (int j = 0; j < 7; j++) {
            for (int i = 0; i < 7; i++) {
                for (int n = 0; n <= high; n++) {
                    corner[(j * 7 + i) * (high + 1) + n] = beard.compute(at.to(x0 + (i - 1) * 4, MIN + (n - 1) * 4, z0 + (j - 1) * 4)) != 0;
                }
            }
        }
        boolean[] out = new boolean[16 * cells];
        for (int j = 0; j < 7; j++) {
            for (int i = 0; i < 7; i++) {
                for (int n = 0; n <= high; n++) {
                    if (corner[(j * 7 + i) * (high + 1) + n]) {
                        // corner (i, j, n) lies at the low side of piece (i - 1, j - 1, n - 1)
                        for (int q = Math.max(0, j - 3); q <= Math.min(3, j); q++) {
                            for (int p = Math.max(0, i - 3); p <= Math.min(3, i); p++) {
                                for (int m = Math.max(0, n - 3); m <= Math.min(cells - 1, n); m++) {
                                    out[(q * 4 + p) * cells + m] = true;
                                }
                            }
                        }
                    }
                }
            }
        }
        return out;
    }

    /** @param house somebody's house or temple stands in this chunk: no cave opens under it */
    public void build(ChunkAccess chunk, Beardifier beard, boolean bearded, boolean house) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        Spot[] spots = new Spot[SIDE * SIDE];
        double most = -64;
        for (int j = 0; j < SIDE; j++) {
            for (int i = 0; i < SIDE; i++) {
                Spot s = map.column(x0 + i - RIM, z0 + j - RIM);
                spots[j * SIDE + i] = s;
                most = Math.max(most, Math.max(s.height, s.water));
            }
        }
        Canvas c = new Canvas(chunk, spots);
        // How steep each column is, and how far its face may stick out.
        double[] slope = new double[256], out = new double[256];
        int[] pour = new int[256], seal = new int[256], cap = new int[256];
        double crag = 0;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int k = z * 16 + x, q = (z + RIM) * SIDE + x + RIM;
                Spot s = spots[q];
                double sx = Math.abs(spots[q + 2].height - spots[q - 2].height) / 4, sz = Math.abs(spots[q + 2 * SIDE].height - spots[q - 2 * SIDE].height) / 4;
                slope[k] = Math.max(Math.sqrt(sx * sx + sz * sz), Math.max(Math.abs(spots[q + 1].height - s.height), Math.abs(spots[q + SIDE].height - s.height)) * .7);
                boolean soft = s.wet() || s.has(com.noirm.world.lands.LandMap.SITE) || s.on(Spot.ROAD | Ground.BANK);
                out[k] = soft ? 0 : Math.min(7, Math.max(0, slope[k] - .7) * 3.6) + s.jagged * 5 * Math.min(1, slope[k]);
                crag = Math.max(crag, out[k]);
                int w = Integer.MIN_VALUE;
                boolean wetNear = s.wet();
                for (int d : new int[] {-1, 1, -SIDE, SIDE}) {
                    Spot n = spots[q + d];
                    if (n.wet() && !n.on(Ground.SEA)) {
                        w = Math.max(w, n.water);
                    }
                    wetNear |= n.wet() || spots[q + 2 * d].wet();
                }
                pour[k] = s.wet() && w > s.water ? w : Integer.MIN_VALUE;
                seal[k] = !s.wet() && w > s.top() ? w : Integer.MIN_VALUE;
                // The roof caves keep: thick under water, villages and roads, none where a cave may open.
                double open = mouth.at(s.x / 210.0, s.z / 210.0);
                cap[k] = wetNear ? 11 : soft || house ? 14 : open > .34 ? 0 : open > .2 ? 5 : 10;
            }
        }
        int top = (int) Math.ceil(most + crag) + 2;
        int cells = (top - MIN >> 2) + 2;
        double[] void3 = new double[25 * cells], face3 = crag > .3 ? new double[25 * cells] : null;
        for (int j = 0; j < 5; j++) {
            for (int i = 0; i < 5; i++) {
                double x = x0 + i * 4, z = z0 + j * 4, wide = deepness.at(x / 700, z / 700);
                double h = spots[Math.min(SIDE - 1, j * 4 + RIM) * SIDE + Math.min(SIDE - 1, i * 4 + RIM)].height;
                for (int n = 0; n < cells; n++) {
                    double y = MIN + n * 4;
                    int k = (j * 5 + i) * cells + n;
                    void3[k] = y > h + crag + 6 ? 1 : cave(x, y, z, h, wide);
                    if (face3 != null && y > h - 60) {
                        face3[k] = .75 * face.at(x / 24, y / 15, z / 24) + .35 * face.at(x / 9, y / 8, z / 9);
                    }
                }
            }
        }
        // Whole pieces of rock: no cave runs through any of their corners.
        boolean[] whole = new boolean[16 * cells];
        for (int j = 0; j < 4; j++) {
            for (int i = 0; i < 4; i++) {
                int a = (j * 5 + i) * cells, b = a + cells, d = a + 5 * cells, e = d + cells;
                boolean under = false;
                for (int n = 0; n < cells; n++) {
                    boolean here = void3[a + n] >= 0 && void3[b + n] >= 0 && void3[d + n] >= 0 && void3[e + n] >= 0;
                    if (n > 0) {
                        whole[(j * 4 + i) * cells + n - 1] = under && here;
                    }
                    under = here;
                }
            }
        }
        boolean[] touched = bearded ? touched(beard, x0, z0, cells + 4) : null; // buildings reach 14 blocks over the ground
        Here at = new Here();
        Ink ink = c.ink;
        char bedrock = ink.of(BEDROCK), lava = ink.of(LAVA), water = ink.of(WATER), falling = ink.of(FALLING);
        long seed = map.seed();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int k = z * 16 + x, wx = x0 + x, wz = z0 + z;
                Spot s = spots[(z + RIM) * SIDE + x + RIM];
                int i = x >> 2, j = z >> 2;
                double fx = (x & 3) / 4.0, fz = (z & 3) / 4.0;
                double w00 = (1 - fx) * (1 - fz), w10 = fx * (1 - fz), w01 = (1 - fx) * fz, w11 = fx * fz;
                int a = (j * 5 + i) * cells, b = a + cells, d = a + 5 * cells, e = d + cells;
                double reach = out[k];
                int ground = Math.max(s.top(), seal[k]);
                int from = Math.max((int) Math.ceil(s.height + reach), Math.max(ground, Math.max(s.wet() ? s.water : MIN, pour[k])));
                if (bearded) {
                    from = Math.max(from, ground + 14);
                }
                long rnd = Rand.hash(seed, wx, wz, 3);
                int slate = (int) (rnd >>> 8 & 7) - 4, rock = 1 + (int) (rnd >>> 12 & 3);
                Painter.Pen pen = painter.start(s, wx, wz, slope[k], rnd);
                int cell = (j * 4 + i) * cells;
                double plain = s.height - 30 - reach;
                int depth = 0; // solid blocks since the last open one
                boolean seen = false;
                for (int y = from; y >= MIN; y--) {
                    boolean solid;
                    int n = y - MIN >> 2;
                    boolean shaped = bearded && touched[(j * 4 + i) * (cells + 4) + n];
                    if ((y & 3) == 3 && y < plain && whole[cell + n] && y <= ground && y > MIN + 8 && !shaped) {
                        for (int to = y - 3; y >= to; y--) {
                            c.put(x, y, z, y <= slate ? Ink.DEEP : y < 20 ? Ink.STONE : ink.of(painter.rock(pen, y)));
                        }
                        y++;
                        depth += 4;
                        continue;
                    }
                    double fy = (y - MIN & 3) / 4.0;
                    if (y <= MIN + rock) {
                        c.put(x, y, z, bedrock);
                        continue;
                    }
                    if (reach > .3 && Math.abs(y - s.height) <= reach + 1) {
                        double f0 = w00 * face3[a + n] + w10 * face3[b + n] + w01 * face3[d + n] + w11 * face3[e + n];
                        double f1 = w00 * face3[a + n + 1] + w10 * face3[b + n + 1] + w01 * face3[d + n + 1] + w11 * face3[e + n + 1];
                        solid = y <= s.height + reach * (f0 + (f1 - f0) * fy);
                    } else {
                        solid = y <= ground;
                    }
                    double beside = 0;
                    if (shaped) {
                        beside = beard.compute(at.to(wx, y, wz));
                        if (Math.abs(beside) > .01) {
                            solid = (solid ? .12 : -.12) + beside > 0;
                        }
                    }
                    if (solid && y < s.height + 1 && beside < .05) {
                        double v0 = w00 * void3[a + n] + w10 * void3[b + n] + w01 * void3[d + n] + w11 * void3[e + n];
                        double v1 = w00 * void3[a + n + 1] + w10 * void3[b + n + 1] + w01 * void3[d + n + 1] + w11 * void3[e + n + 1];
                        double v = v0 + (v1 - v0) * fy, deep = s.height - y;
                        if (deep < cap[k]) {
                            v += (cap[k] - deep) * .05;
                        }
                        if (v < 0) {
                            if (y <= LAVA_TOP) {
                                c.put(x, y, z, lava);
                                depth = 0;
                                continue;
                            }
                            depth = 0;
                            seen = true;
                            continue;
                        }
                    }
                    if (!solid) {
                        if (s.wet() && y <= s.water) {
                            c.put(x, y, z, water);
                        } else if (y <= pour[k]) {
                            c.put(x, y, z, falling);
                            c.wake(wx, y, wz);
                        }
                        depth = 0;
                        continue;
                    }
                    depth++;
                    BlockState skin = depth <= Painter.THICK && y > s.height - 26 - reach ? painter.skin(pen, y, depth, seen && y < s.height - 4) : null;
                    c.put(x, y, z, skin != null ? ink.of(skin) : y <= slate ? Ink.DEEP : y < 20 ? Ink.STONE : ink.of(painter.rock(pen, y)));
                }
            }
        }
        var wonders = relics.near(c);
        for (var w : wonders) {
            relics.ground(c, w);
        }
        map.nooks.ground(c);
        map.deeps.dig(c);
        if (veins != null) {
            veins.get().draw(c, c.peak());
            sculk.draw(c, map.make);
        }
        painter.plants(c, slope);
        flora.draw(c);
        for (var w : wonders) {
            relics.build(c, w);
        }
        map.deeps.build(c);
        map.nooks.build(c);
        heights(c);
        c.finish();
    }

    /** The two height maps world making asks for (vanilla's own way of filling them takes four times as long as all of the above). */
    private static void heights(Canvas c) {
        Heightmap floor = c.chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG), top = c.chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        for (int z = c.z0; z <= c.z1; z++) {
            for (int x = c.x0; x <= c.x1; x++) {
                boolean seen = false;
                for (int y = c.peak(); y >= c.low; y--) {
                    if (c.bare(y)) {
                        y = (y - c.low & ~15) + c.low;
                        continue;
                    }
                    BlockState s = c.get(x, y, z);
                    if (s.isAir() || tree(s)) {
                        continue;
                    }
                    if (!seen) {
                        top.update(x & 15, y, z & 15, s);
                        seen = true;
                    }
                    if (s.blocksMotion()) {
                        floor.update(x & 15, y, z & 15, s);
                        break;
                    }
                }
            }
        }
    }

    /** A house built later stands on the ground, not on the trees over it. */
    private static boolean tree(BlockState s) {
        return s.is(net.minecraft.tags.BlockTags.LEAVES) || s.is(net.minecraft.tags.BlockTags.LOGS) || s.is(net.minecraft.world.level.block.Blocks.VINE);
    }

    /** Below 0 is open: great halls, and winding tunnels between them. */
    private double cave(double x, double y, double z, double h, double wide) {
        double deep = h - y;
        double hallAt = .72 * hall.at(x / 120, y / 62, z / 120) + .3 * hall2.at(x / 42, y / 30, z / 42);
        double limit = .60 - .12 * Atlas.smooth(deep / 90) - .07 * wide;
        double v = (limit - hallAt) * 1.0;
        double p = wormA.at(x / 78, y / 44, z / 78), q = wormB.at(x / 78, y / 44, z / 78);
        double worm = Math.sqrt(p * p + q * q) - .095 - .035 * hall2.at(x / 90 + 50, y / 90, z / 90);
        v = Math.min(v, worm * 1.4);
        if (y < MIN + 8) {
            v += (MIN + 8 - y) * .06;
        }
        return v;
    }

    /** The first open block over the ground (or the water's top) at a spot, without making it. */
    static int surface(Spot s, boolean water) {
        return (water && s.wet() ? s.water : s.top()) + 1;
    }
}
