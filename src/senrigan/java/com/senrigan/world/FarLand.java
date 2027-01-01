package com.senrigan.world;

import com.noirm.world.lands.LandMap;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Rand;
import com.senrigan.atlas.Terrain;
import com.senrigan.far.FarSource;
import com.senrigan.far.FarTile;
import com.senrigan.far.Mats;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The new land as the far view shows it before anybody has been there. The nearest tiles are the real thing block for block, without its
 * caves and flowers; farther ones ask the map once a step and let the same trees and wonders be drawn on a coarser canvas.
 */
public final class FarLand implements FarSource {
    private static final int RIM = 2;
    /** Up to these levels plants, small places and the wonders are drawn; beyond, a forest is only a rougher, greener ground. */
    private static final int PLANTS = 2, NOOKS = 2, WONDERS = 5, PAINT = 3;
    private static final BlockState WATER = Blocks.WATER.defaultBlockState(), STONE = Blocks.STONE.defaultBlockState();

    private final AtlasMap map;
    private final Builder builder;
    private final int[] biomes;

    /** @param biomeNames the name of every biome {@link SenriganBiomes} knows, in its order */
    public FarLand(AtlasMap map, String[] biomeNames) {
        this.map = map;
        builder = new Builder(map);
        biomes = new int[biomeNames.length];
        for (int i = 0; i < biomes.length; i++) {
            biomes[i] = Mats.biome(biomeNames[i]);
        }
    }

    @Override
    public FarTile make(int level, int tx, int tz) {
        int step = 1 << level, x0 = (tx * FarTile.SIZE - 1) * step, z0 = (tz * FarTile.SIZE - 1) * step, n = FarTile.SIDE, side = n + 2 * RIM;
        Spot[] spots = new Spot[side * side];
        for (int j = 0; j < side; j++) {
            for (int i = 0; i < side; i++) {
                spots[j * side + i] = map.column(x0 + (i - RIM) * step + step / 2, z0 + (j - RIM) * step + step / 2);
            }
        }
        FarCanvas c = new FarCanvas(map, level, x0, z0, spots, RIM);
        double[] slope = new double[n * n];
        int[] tops = new int[side * side];
        for (int k = 0; k < tops.length; k++) {
            Spot s = spots[k];
            tops[k] = Math.floorDiv(Math.max(s.top(), s.wet() ? s.water : s.top()) + 1 - FarTile.BOTTOM + step / 2, step);
        }
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                column(c, spots, tops, (j + RIM) * side + i + RIM, j * n + i, side, step, level, slope);
            }
        }
        var wonders = level <= WONDERS ? builder.relics().near(c) : java.util.List.<com.senrigan.atlas.Wonder>of();
        if (level <= PAINT) {
            wonders.forEach(w -> builder.relics().ground(c, w));
        }
        if (level <= NOOKS) {
            map.nooks.ground(c);
        }
        if (level <= PLANTS) {
            builder.flora().draw(c);
        }
        wonders.forEach(w -> builder.relics().build(c, w));
        if (level <= NOOKS) {
            map.nooks.build(c);
        }
        return c.tile(tx, tz);
    }

    private void column(FarCanvas c, Spot[] spots, int[] tops, int q, int k, int side, int step, int level, double[] slope) {
        Spot s = spots[q];
        int x = s.x, z = s.z;
        int country = SenriganBiomes.surface(s), freezes = SenriganBiomes.freezes(country);
        c.biome[k] = biomes[country];
        c.white[k] = freezes < 512 ? (short) freezes : 512;
        double sx = Math.abs(spots[q + 2].height - spots[q - 2].height), sz = Math.abs(spots[q + 2 * side].height - spots[q - 2 * side].height);
        double sl = Math.sqrt(sx * sx + sz * sz) / (4 * step);
        if (level == 0) {
            sl = Math.max(sl, Math.max(Math.abs(spots[q + 1].height - s.height), Math.abs(spots[q + side].height - s.height)) * .7);
        } else {
            sl *= 1 + .16 * level; // a step hides the steepest part of a slope
        }
        slope[k] = sl;
        int ground = s.top();
        long rnd = level <= 1 ? Rand.hash(map.seed(), x, z, 3) : 0x51D7L - ground;
        Painter painter = builder.painter();
        Painter.Pen pen = painter.start(s, x, z, sl, rnd);
        // The lowest neighbour decides how deep a side can be seen.
        int seen = Math.min(Math.min(tops[q - 1], tops[q + 1]), Math.min(tops[q - side], tops[q + side]));
        int top = Math.floorDiv(ground + 1 - FarTile.BOTTOM + step / 2, step), low = Math.max(0, Math.min(seen, top) - 2);
        boolean wet = s.wet();
        double reach = 0;
        if (level == 0 && !wet && !s.has(LandMap.SITE) && !s.on(Spot.ROAD | Ground.BANK)) {
            reach = Math.min(7, Math.max(0, sl - .7) * 3.6) + s.jagged * 5 * Math.min(1, sl);
            if (reach > .3) {
                low = Math.max(0, low - (int) reach - 1);
            }
        }
        if (wet) {
            int over = Math.max(top, Math.floorDiv(s.water + 1 - FarTile.BOTTOM + step / 2, step));
            if (s.on(Ground.FALL) || level == 0) { // falling water hangs from the step above
                for (int d : new int[] {-1, 1, -side, side}) {
                    Spot o = spots[q + d];
                    if (o.wet() && !o.on(Ground.SEA) && o.water > s.water) {
                        over = Math.max(over, Math.floorDiv(o.water + 1 - FarTile.BOTTOM + step / 2, step));
                    }
                }
            }
            int bed = over == top ? top - 1 : top;
            for (int y = Math.max(bed, low); y < over; y++) {
                c.ground(k, y, WATER);
            }
            if (s.water >= freezes && !s.on(Ground.FALL)) {
                c.ground(k, over - 1, ICE);
            }
            c.floor[k] = Math.min(Math.max(bed, low), over);
            return;
        }
        c.floor[k] = low;
        if (reach > .3) {
            int depth = 0;
            for (int y = (int) Math.ceil(s.height + reach); y - FarTile.BOTTOM >= low; y--) {
                if (y > s.height + reach * builder.crag(x, y, z)) {
                    depth = 0;
                    continue;
                }
                depth++;
                BlockState skin = depth <= Painter.THICK ? painter.skin(pen, y, depth, false) : null;
                c.ground(k, y - FarTile.BOTTOM, skin != null ? skin : painter.rock(pen, y));
            }
            return;
        }
        if (level > PLANTS) {
            BlockState leaf = canopy(s, step);
            if (leaf != null) {
                int up = (int) Math.round((leaf == ELDER ? 52 : 7.0) / step);
                for (int y = Math.max(low, top - 1); y < top + up; y++) {
                    c.ground(k, y, leaf);
                }
                top--;
            }
        }
        for (int y = top - 1; y >= low; y--) {
            int down = (top - 1 - y) * step;
            BlockState skin = down < Painter.THICK ? painter.skin(pen, ground - down, down + 1, false) : null;
            c.ground(k, y, skin != null ? skin : painter.rock(pen, ground - down));
        }
    }

    private static BlockState leaf(Block b) {
        return b.defaultBlockState();
    }

    private static final BlockState ICE = Blocks.ICE.defaultBlockState(), OAK = leaf(Blocks.OAK_LEAVES), ELDER = leaf(Blocks.DARK_OAK_LEAVES), BIRCH = leaf(Blocks.BIRCH_LEAVES), SPRUCE = leaf(Blocks.SPRUCE_LEAVES),
            ACACIA = leaf(Blocks.ACACIA_LEAVES), JUNGLE = leaf(Blocks.JUNGLE_LEAVES), MANGROVE = leaf(Blocks.MANGROVE_LEAVES), CHERRY = leaf(Blocks.CHERRY_LEAVES);

    /** The leaves over a spot of far ground, or null: one look at who grows there. */
    private BlockState canopy(Spot s, int step) {
        if (s.terrain == Terrain.ELDER_FOREST) {
            return builder.flora().big(Math.floorDiv(s.x, Flora.BIG), Math.floorDiv(s.z, Flora.BIG)) != null ? ELDER : OAK;
        }
        Flora.Plant p = builder.flora().small(Math.floorDiv(s.x, Flora.CELL), Math.floorDiv(s.z, Flora.CELL));
        return p == null ? null : switch (p.kind()) {
            case OAK, TALL, MAPLE, WILLOW -> OAK;
            case PINE, CEDAR, SNOWPINE -> SPRUCE;
            case BIRCH -> BIRCH;
            case ACACIA -> ACACIA;
            case JUNGLE, PALM, BAMBOO -> JUNGLE;
            case MANGROVE -> MANGROVE;
            case CHERRY -> CHERRY;
            case ELDER -> ELDER;
            case DEAD, STORM, BUSH, BOULDER, LOG -> null;
        };
    }
}
