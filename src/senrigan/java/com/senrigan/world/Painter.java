package com.senrigan.world;

import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Noise2;
import com.senrigan.atlas.Rand;
import com.senrigan.atlas.Terrain;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** What the ground is made of and what small things grow on it, country by country. One per builder; its state is per thread. */
final class Painter {
    static final int THICK = 14;

    private static BlockState b(Block x) {
        return x.defaultBlockState();
    }

    private static final BlockState GRASS = b(Blocks.GRASS_BLOCK), DIRT = b(Blocks.DIRT), COARSE = b(Blocks.COARSE_DIRT), PODZOL = b(Blocks.PODZOL), MOSS = b(Blocks.MOSS_BLOCK),
            ROOTED = b(Blocks.ROOTED_DIRT), MUD = b(Blocks.MUD), PACKED = b(Blocks.PACKED_MUD), CLAY = b(Blocks.CLAY), SAND = b(Blocks.SAND), GRAVEL = b(Blocks.GRAVEL),
            RED_SAND = b(Blocks.RED_SAND), SANDSTONE = b(Blocks.SANDSTONE), SMOOTH_SAND = b(Blocks.SMOOTH_SANDSTONE), RED_SANDSTONE = b(Blocks.RED_SANDSTONE), SMOOTH_RED = b(Blocks.SMOOTH_RED_SANDSTONE),
            STONE = b(Blocks.STONE), ANDESITE = b(Blocks.ANDESITE), DIORITE = b(Blocks.DIORITE), GRANITE = b(Blocks.GRANITE), TUFF = b(Blocks.TUFF), DEEP = b(Blocks.DEEPSLATE),
            COBBLE = b(Blocks.COBBLESTONE), MOSSY = b(Blocks.MOSSY_COBBLESTONE), CALCITE = b(Blocks.CALCITE), DRIP = b(Blocks.DRIPSTONE_BLOCK), BASALT = b(Blocks.SMOOTH_BASALT),
            BLACK = b(Blocks.BLACKSTONE), SNOW = b(Blocks.SNOW_BLOCK), POWDER = b(Blocks.WHITE_CONCRETE_POWDER), TERRA = b(Blocks.TERRACOTTA), ORANGE = b(Blocks.ORANGE_TERRACOTTA),
            YELLOW = b(Blocks.YELLOW_TERRACOTTA), RED = b(Blocks.RED_TERRACOTTA), BROWN = b(Blocks.BROWN_TERRACOTTA), WHITE = b(Blocks.WHITE_TERRACOTTA),
            LIGHT = b(Blocks.LIGHT_GRAY_TERRACOTTA), MAGMA = b(Blocks.MAGMA_BLOCK), ICE = b(Blocks.PACKED_ICE), WATER = b(Blocks.WATER), FARM_MUD = b(Blocks.MUD);
    private static final BlockState SNOWY = GRASS.setValue(SnowyDirtBlock.SNOWY, true);

    private final Noise2 patch, wide, band;
    private final BlockState[] mesa = new BlockState[96], bad = new BlockState[96], fire = new BlockState[96], dark = new BlockState[96], earth = new BlockState[96];

    /** What the column being filled is made of. */
    static final class Pen {
        Spot s;
        Terrain t;
        int x, z;
        double slope, spot, big;
        long rnd;
        int sway;
        boolean cliff, snow, scree;
    }

    private final ThreadLocal<Pen> pens = ThreadLocal.withInitial(Pen::new);

    /** Second make of the land ({@link Atlas#make}). */
    private final boolean second;

    Painter(long seed, int make) {
        second = make >= 2;
        patch = new Noise2(seed);
        wide = new Noise2(seed + 1);
        band = new Noise2(seed + 2);
        bands(mesa, seed + 3, 2, 6, SANDSTONE, SANDSTONE, SMOOTH_SAND, ORANGE, RED_SANDSTONE, SANDSTONE, SMOOTH_RED, SMOOTH_SAND, TERRA);
        bands(bad, seed + 4, 1, 5, TERRA, ORANGE, RED, TERRA, YELLOW, BROWN, WHITE, LIGHT, ORANGE, RED);
        bands(fire, seed + 5, 2, 7, STONE, STONE, ANDESITE, STONE, TUFF, STONE, COBBLE);
        bands(dark, seed + 6, 2, 8, STONE, TUFF, DEEP, ANDESITE, STONE, TUFF, BASALT);
        bands(earth, seed + 7, 2, 7, STONE, DRIP, GRANITE, STONE, PACKED, DRIP, ANDESITE, TERRA);
    }

    private static void bands(BlockState[] out, long seed, int thin, int thick, BlockState... from) {
        Rand r = new Rand(seed);
        for (int i = 0; i < out.length; ) {
            BlockState s = from[r.below(from.length)];
            for (int n = thin + r.below(thick - thin + 1); n > 0 && i < out.length; n--) {
                out[i++] = s;
            }
        }
    }

    /** Gets ready for a column; what comes back goes into {@link #rock} and {@link #skin}. */
    Pen start(Spot s, int x, int z, double slope, long rnd) {
        Pen p = pens.get();
        p.s = s;
        p.x = x;
        p.z = z;
        p.slope = slope;
        p.rnd = rnd;
        double u = Rand.unit(Rand.mix(rnd + 9));
        p.t = s.far < 16 && u < .5 - s.far / 32 ? s.next : s.terrain;
        p.spot = patch.fbm(x / 26.0, z / 26.0, 2) + .16 * (Rand.unit(Rand.mix(rnd + 5)) - .5); // ragged edges between soils
        p.big = wide.at(x / 190.0, z / 190.0);
        p.sway = (int) (6 * band.at(x / 90.0, z / 90.0));
        p.cliff = slope > (p.t == Terrain.GREAT_DUNES ? 2.2 : 1.15) + .35 * p.spot;
        p.snow = s.height + 14 * p.spot + 5 * u - 12 * Math.min(2, Math.max(0, slope - .7)) > SenriganBiomes.snow(p.t);
        p.scree = false;
        if (second && p.t != Terrain.IRON_SNOW && p.t != Terrain.FAR_SNOW) {
            // The snow line wanders; under it a belt of bare stones where the last grass gives up. Snow lies on everything but real walls.
            double over = s.height + 14 * p.spot + 5 * u + 24 * p.big - 15 * Math.min(2, Math.max(0, slope - .9)) - SenriganBiomes.snow(p.t);
            p.snow = over > 0;
            p.scree = !p.snow && over > -46 && s.rough > .12 && p.spot * 46 + over > -26;
        }
        if (second && p.snow) {
            p.cliff = slope > 1.75 + .6 * p.spot;
        }
        return p;
    }

    /** This column's own number in [0, 1). */
    private static double u(Pen p) {
        return Rand.unit(Rand.mix(p.rnd + 31));
    }

    private BlockState band(BlockState[] from, int y, Pen p) {
        return from[Math.floorMod(y + p.sway, 96)];
    }

    /** What's inside the hill, below the skin. */
    BlockState rock(Pen p, int y) {
        if (y < 20) {
            return STONE;
        }
        return switch (p.t) {
            case MESAS, WIND_ROCKS, GREAT_DUNES, SALT_FLATS -> p.s.height - y < 60 ? band(mesa, y, p) : STONE;
            case RED_BADLANDS -> p.s.height - y < 50 ? band(bad, y, p) : STONE;
            default -> STONE;
        };
    }

    /** The block {@code depth} blocks under the sky (1 is the top one), or null for plain rock. */
    BlockState skin(Pen p, int y, int depth, boolean inside) {
        Spot s = p.s;
        long r = Rand.mix(p.rnd + y);
        int roll = (int) (r >>> 20 & 15);
        if (inside) {
            return null; // under an overhang
        }
        boolean under = s.wet() && y < s.water || s.on(Ground.SEA);
        if (under) {
            return depth > 4 ? null : bed(p, y, roll);
        }
        if (p.cliff && !s.on(Spot.ROAD)) {
            return cliff(p, y, depth, roll);
        }
        int soil = 3 + (int) (p.rnd >>> 30 & 1);
        if (p.scree && !s.on(Spot.ROAD | Ground.BANK)) {
            return depth > 2 ? null : p.slope > .8 && roll < 10 ? STONE : roll < 6 ? GRAVEL : roll < 11 ? ANDESITE : roll < 14 ? COARSE : STONE;
        }
        if (p.snow && !s.on(Spot.ROAD)) {
            return depth == 1 ? SNOW : depth <= 2 + (roll & 1) ? SNOW : depth <= 4 ? p.t.land == com.noirm.world.lands.LandKind.LIGHTNING || s.rough > .3 ? null : DIRT : null;
        }
        if (s.on(Ground.SHORE) && p.t != Terrain.TIDE_MARSH) {
            if (depth > 5) {
                return null;
            }
            boolean stony = p.big + .12 * p.spot + .1 * u(p) > .5;
            return stony ? roll < 9 ? GRAVEL : roll < 13 ? STONE : ANDESITE : depth > 3 ? SANDSTONE : SAND;
        }
        if (s.on(Ground.BANK) && depth <= 2 && p.t.wet > .5) {
            if (p.spot > .1) {
                return depth == 1 && roll < 5 ? MOSS : p.spot > .4 ? GRAVEL : roll < 7 ? MUD : depth == 1 ? GRASS : DIRT;
            }
        }
        double n = p.spot, w = p.big;
        BlockState top = GRASS, below = DIRT;
        switch (p.t) {
            case ELDER_FOREST -> {
                top = n > .35 ? MOSS : n > .05 ? PODZOL : n < -.42 ? ROOTED : roll == 0 ? MOSS : GRASS;
            }
            case LEAF_FOREST, FAR_JUNGLE -> top = n > .48 ? PODZOL : n < -.55 ? COARSE : roll == 0 && w > 0 ? MOSS : GRASS;
            case MAPLE_HILLS -> top = n > .38 ? PODZOL : n < -.5 ? COARSE : GRASS;
            case RIVER_WOODS, RIVER_MEADOWS -> top = n > .55 ? MOSS : GRASS;
            case GREAT_DUNES -> {
                top = SAND;
                below = depth > 5 ? SANDSTONE : SAND;
            }
            case MESAS -> {
                if (s.on(Ground.MESA)) {
                    top = n > .3 ? COARSE : n < -.3 ? SMOOTH_SAND : SAND;
                    below = band(mesa, y, p);
                } else {
                    top = n > .45 ? RED_SAND : n < -.5 ? COARSE : SAND;
                    below = depth > 3 ? band(mesa, y, p) : top;
                }
            }
            case SALT_FLATS -> {
                // cracked plates of salt, brine here and there
                double c = Math.abs(patch.at(p.x / 7.0, p.z / 7.0));
                top = c < .05 ? SAND : n > .3 ? POWDER : roll == 0 ? DIORITE : CALCITE;
                below = depth < 3 ? CALCITE : SANDSTONE;
                if (top == POWDER) {
                    top = b(Blocks.SMOOTH_QUARTZ);
                }
            }
            case WIND_ROCKS -> {
                top = n > .4 ? COARSE : SAND;
                below = depth > 2 ? band(mesa, y, p) : top;
            }
            case THORN_STEPPE, FAR_SAVANNA -> top = n > .25 ? COARSE : n < -.45 ? SAND : GRASS;
            case MIST_ISLES, WAVE_ISLES -> top = n > .5 ? MOSS : GRASS;
            case PINE_STACKS -> top = n > .3 ? MOSS : n < -.4 ? STONE : GRASS;
            case TIDE_MARSH -> {
                top = n > .1 ? MUD : n < -.5 ? CLAY : GRASS;
                below = MUD;
            }
            case STORM_PEAKS -> {
                top = n > .32 ? GRAVEL : n < -.35 ? TUFF : s.height > 170 ? roll < 11 ? STONE : ANDESITE : GRASS;
                below = depth < 3 && top == GRASS ? DIRT : band(dark, y, p);
            }
            case CLOUD_MEADOWS -> top = n > .55 ? COARSE : GRASS;
            case GREY_STEPPE -> top = n > .3 ? GRAVEL : n < -.35 ? COARSE : roll == 0 ? ANDESITE : GRASS;
            case ROCK_WASTES -> {
                top = n > .35 ? GRAVEL : n > .1 ? COARSE : n < -.45 ? STONE : n < -.2 ? PACKED : GRASS;
                below = depth < 3 ? COARSE : band(earth, y, p);
            }
            case STONE_FOREST -> top = s.on(Ground.TOWER) ? n > 0 ? MOSS : GRASS : n > .45 ? COARSE : GRASS;
            case RED_BADLANDS -> {
                top = n > .35 ? COARSE : n < -.2 ? band(bad, y, p) : RED_SAND;
                below = band(bad, y, p);
            }
            case HIGH_GRASS, FAR_PLAINS, GREEN_PLAINS, GRASS_SEA -> top = n > .6 ? COARSE : GRASS;
            case RAIN_LAKES -> top = n > .35 ? MUD : n < -.55 ? CLAY : GRASS;
            case CASCADES -> top = n > .15 ? MOSS : n < -.5 ? MOSSY : GRASS;
            case TERRACES, TEA_HILLS -> top = GRASS;
            case STEAM_SPRINGS -> {
                double c = wide.at(p.x / 60.0 + 9, p.z / 60.0);
                top = c > .62 ? CALCITE : c > .5 ? YELLOW : c > .42 ? ORANGE : n > .4 ? COARSE : n < -.5 ? GRAVEL : GRASS;
                below = c > .42 ? depth < 3 ? CALCITE : TUFF : DIRT;
            }
            case WHIRL_RUINS -> top = n > .4 ? COARSE : n < -.45 ? MOSSY : GRASS;
            case FROST_PINES, FAR_TAIGA -> top = n > .2 ? PODZOL : n < -.5 ? COARSE : GRASS;
            case FAR_ASH -> {
                top = n > .25 ? b(Blocks.BLACK_CONCRETE_POWDER) : n < -.3 ? BASALT : TUFF;
                if (n > .25) {
                    top = GRAVEL;
                }
                below = depth < 4 ? TUFF : BASALT;
            }
            default -> {
            }
        }
        if (depth == 1) {
            return top;
        }
        return depth <= soil || below != DIRT && depth <= 9 ? below : null;
    }

    private BlockState bed(Pen p, int y, int roll) {
        Terrain t = p.t;
        if (p.s.on(Ground.RIVER | Ground.LAKE)) {
            if (t.land == com.noirm.world.lands.LandKind.WIND) {
                return p.spot > .3 ? CLAY : SAND;
            }
            return p.spot > .35 ? CLAY : p.spot > 0 ? GRAVEL : p.spot < -.4 ? MUD : roll < 4 ? MOSSY : roll < 7 ? COBBLE : roll < 11 ? SAND : GRAVEL;
        }
        if (t == Terrain.TIDE_MARSH || t == Terrain.RAIN_LAKES) {
            return MUD;
        }
        if (p.cliff) {
            return roll < 8 ? STONE : ANDESITE;
        }
        return p.s.height > 50 ? p.spot > .5 ? CLAY : SAND : p.spot > .2 ? GRAVEL : p.spot < -.45 ? STONE : SAND;
    }

    private BlockState cliff(Pen p, int y, int depth, int roll) {
        Spot s = p.s;
        if (p.snow && depth == 1 && p.slope < 2.4) {
            return SNOW;
        }
        boolean ledge = depth == 1 && p.slope < 2.6;
        return switch (p.t) {
            case GREAT_DUNES -> depth < 4 ? SAND : SANDSTONE;
            case MESAS, WIND_ROCKS, SALT_FLATS -> band(mesa, y, p);
            case RED_BADLANDS -> band(bad, y, p);
            case ROCK_WASTES, HIGH_GRASS, THORN_STEPPE, FAR_SAVANNA -> ledge && roll < 3 ? COARSE : band(earth, y, p);
            case STONE_FOREST -> ledge && roll < 8 ? MOSS : roll < 2 ? MOSSY : band(earth, y, p);
            case STORM_PEAKS, GREY_STEPPE, FAR_ASH -> p.spot > .5 ? BASALT : band(dark, y, p);
            case IRON_SNOW, FROST_PINES, FAR_SNOW -> roll < 2 ? ICE : band(dark, y, p);
            case STEAM_SPRINGS -> roll < 3 ? CALCITE : band(earth, y, p);
            default -> ledge && roll < 7 && p.t.wet > .8 ? p.t == Terrain.CASCADES || p.t == Terrain.ELDER_FOREST ? MOSS : GRASS : roll < 2 && p.t.wet > .8 ? MOSSY : band(fire, y, p);
        };
    }

    // ================================================================ small plants

    private static final BlockState SHORT = b(Blocks.GRASS), FERN = b(Blocks.FERN), TALL = b(Blocks.TALL_GRASS), BIG_FERN = b(Blocks.LARGE_FERN), DEAD = b(Blocks.DEAD_BUSH),
            CARPET = b(Blocks.MOSS_CARPET), AZALEA = b(Blocks.AZALEA), LILY = b(Blocks.LILY_PAD), CANE = b(Blocks.SUGAR_CANE), CACTUS = b(Blocks.CACTUS),
            PETALS = b(Blocks.PINK_PETALS), SNOW_LAYER = b(Blocks.SNOW), BERRY = b(Blocks.SWEET_BERRY_BUSH).setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE, 3);
    private static final BlockState[] MEADOW = {b(Blocks.POPPY), b(Blocks.DANDELION), b(Blocks.CORNFLOWER), b(Blocks.OXEYE_DAISY), b(Blocks.AZURE_BLUET), b(Blocks.ALLIUM)},
            HIGH = {b(Blocks.CORNFLOWER), b(Blocks.ALLIUM), b(Blocks.OXEYE_DAISY), b(Blocks.WHITE_TULIP), b(Blocks.PINK_TULIP)},
            WOOD = {b(Blocks.LILY_OF_THE_VALLEY), b(Blocks.AZURE_BLUET), b(Blocks.BROWN_MUSHROOM), b(Blocks.RED_MUSHROOM)},
            WET = {b(Blocks.BLUE_ORCHID), b(Blocks.BLUE_ORCHID), b(Blocks.WHITE_TULIP), b(Blocks.BROWN_MUSHROOM)},
            TULIPS = {b(Blocks.RED_TULIP), b(Blocks.ORANGE_TULIP), b(Blocks.WHITE_TULIP), b(Blocks.PINK_TULIP)};

    /** Grass, flowers, reeds and the like over one chunk. */
    void plants(Canvas c, double[] slope) {
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                Spot s = c.spot(c.x0 + x, c.z0 + z);
                if (s.on(Spot.ROAD) || s.has(com.noirm.world.lands.LandMap.SITE)) {
                    continue;
                }
                int wx = c.x0 + x, wz = c.z0 + z;
                long r = Rand.hash(s.x * 31L, s.z, 5, 17);
                double u = Rand.unit(r), v = Rand.unit(Rand.mix(r + 1)), n = patch.fbm(wx / 26.0, wz / 26.0, 2), w = wide.at(wx / 70.0 + 50, wz / 70.0);
                if (s.on(Ground.PADDY) && !s.wet() && paddy(c, s, wx, wz, w) || s.terrain == Terrain.TEA_HILLS && !s.wet() && slope[z * 16 + x] < 1.1 && tea(c, s, wx, wz, u)) {
                    continue;
                }
                if (s.wet()) {
                    if ((s.terrain == Terrain.RAIN_LAKES || s.terrain == Terrain.RIVER_WOODS || s.terrain == Terrain.RIVER_MEADOWS || s.terrain == Terrain.TIDE_MARSH)
                            && s.water - s.top() < 5 && w > .1 && u < .16 && (!s.on(Ground.RIVER) || s.half < 3)) {
                        c.leaf(wx, s.water + 1, wz, LILY);
                    }
                    continue;
                }
                int y = s.top() + 1;
                BlockState under = c.get(wx, y - 1, wz);
                if (under.isAir() || !c.get(wx, y, wz).isAir()) {
                    continue;
                }
                boolean soil = Canvas.soil(under), sand = under == SAND || under == RED_SAND;
                if (under == SNOW || !soil && !sand) {
                    continue;
                }
                plant(c, s, wx, y, wz, u, v, n, w, soil, sand);
            }
        }
    }

    private static BlockState[] rice;

    private static BlockState rice(int age) {
        if (rice == null) {
            BlockState[] r = new BlockState[4];
            Block crop = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(com.noirm.Noirm.id("rice_crop"));
            for (int i = 0; i < 4; i++) {
                r[i] = crop instanceof com.noirm.pills.HerbBlock ? b(crop).setValue(com.noirm.pills.HerbBlock.AGE, i) : b(Blocks.WHEAT).setValue(net.minecraft.world.level.block.CropBlock.AGE, i * 2 + 1);
            }
            rice = r;
        }
        return rice[age];
    }

    /** One column of a rice terrace: water in channels, rows of rice between, each step at one age. False where the step ends. */
    private boolean paddy(Canvas c, Spot s, int x, int z, double w) {
        int y = s.top();
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            if (c.spot(x + d[0], z + d[1]).top() < y || c.spot(x + d[0], z + d[1]).wet()) {
                return false; // the little wall that keeps the water in
            }
        }
        long field = Rand.hash(y, Math.floorDiv(x, 48), Math.floorDiv(z, 48), 77);
        boolean ew = (field & 1) == 0;
        int row = Math.floorMod(ew ? z : x, 5);
        if (row == 0 || (field >>> 3 & 3) == 0) {
            c.set(x, y, z, WATER);
            c.set(x, y - 1, z, MUD);
            return true;
        }
        c.set(x, y, z, MUD);
        c.set(x, y - 1, z, DIRT);
        BlockState crop = rice(1 + (int) (field >>> 5 & 1) + (int) (Rand.hash(x, z, 1, 1) & 1));
        c.set(x, y + 1, z, crop);
        return true;
    }

    /** Hedges of tea in rows along the hill. False where there's no tea field. */
    private boolean tea(Canvas c, Spot s, int x, int z, double u) {
        double field = wide.at(x / 85.0 - 20, z / 85.0 + 20);
        if (field < -.05 || s.on(Ground.BANK | Spot.WONDER) || Math.abs(patch.at(x / 60.0, z / 60.0)) < .05) {
            return false;
        }
        int y = s.top();
        BlockState under = c.get(x, y, z);
        if (!Canvas.soil(under) || !c.get(x, y + 1, z).isAir()) {
            return false;
        }
        int row = Math.floorMod((int) Math.floor(s.height * 1.6 + (x + z) * .22), 4);
        if (row < 2) {
            c.set(x, y + 1, z, TEA);
        } else if (u < .3) {
            c.set(x, y, z, COARSE);
        }
        return true;
    }

    private static final BlockState TEA = b(Blocks.AZALEA_LEAVES).setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);

    private void tall(Canvas c, int x, int y, int z, BlockState s) {
        c.set(x, y, z, s);
        c.set(x, y + 1, z, s.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static BlockState of(BlockState[] a, double n) {
        return a[Math.min(a.length - 1, (int) (Math.max(0, Math.min(.999, n)) * a.length))];
    }

    private void plant(Canvas c, Spot s, int x, int y, int z, double u, double v, double n, double w, boolean soil, boolean sand) {
        // Reeds at the water's edge.
        if (s.on(Ground.BANK | Ground.SHORE) && u < .3 && w > -.1) {
            boolean wet = false;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                Spot q = c.spot(x + d[0], z + d[1]);
                wet |= q.wet() && q.water == y - 1;
            }
            if (wet && s.terrain != Terrain.IRON_SNOW) {
                for (int i = 0; i < 1 + (int) (v * 4); i++) {
                    c.set(x, y + i, z, CANE);
                }
                return;
            }
        }
        Terrain t = s.terrain;
        double grass = .3, tallGrass = .03, fern = 0, flower = .012;
        BlockState[] flowers = MEADOW;
        switch (t) {
            case LEAF_FOREST -> {
                grass = .24 + .2 * n;
                fern = .12;
                tallGrass = .04;
                flowers = WOOD;
            }
            case ELDER_FOREST -> {
                grass = .1;
                fern = .3 + .3 * n;
                tallGrass = .07;
                flowers = WOOD;
                flower = .02;
                if (u > .97) {
                    c.set(x, y, z, v < .6 ? CARPET : v < .8 ? AZALEA : BERRY);
                    return;
                }
            }
            case MAPLE_HILLS -> {
                grass = .18;
                fern = .05;
                flowers = HIGH;
            }
            case GREEN_PLAINS, FAR_PLAINS -> {
                grass = .45 + .3 * w;
                tallGrass = .1;
                flower = w > .4 ? .16 : .015;
            }
            case GRASS_SEA -> {
                grass = .5;
                tallGrass = .5 + .35 * w; // taller than a crouching ninja
                flower = .01;
            }
            case HIGH_GRASS, CLOUD_MEADOWS -> {
                grass = .5;
                tallGrass = .3 + .3 * w;
                flower = w > .35 ? .14 : .02;
                flowers = HIGH;
            }
            case RIVER_WOODS, RIVER_MEADOWS -> {
                grass = .4;
                fern = .08;
                flower = w > .3 ? .12 : .02;
                flowers = t == Terrain.RIVER_MEADOWS ? TULIPS : WET;
            }
            case TEA_HILLS -> {
                grass = .1;
                flower = .01;
            }
            case TERRACES -> grass = .2;
            case CASCADES, FAR_JUNGLE -> {
                grass = .3;
                fern = .3;
                tallGrass = .12;
                flowers = WET;
                if (u > .985) {
                    c.set(x, y, z, AZALEA);
                    return;
                }
            }
            case MIST_ISLES, WAVE_ISLES, PINE_STACKS, WHIRL_RUINS -> {
                grass = .3;
                fern = .1;
                flowers = t == Terrain.WHIRL_RUINS ? TULIPS : WET;
            }
            case TIDE_MARSH, RAIN_LAKES -> {
                grass = .35;
                fern = .12;
                tallGrass = .1;
                flowers = WET;
                flower = .03;
            }
            case GREY_STEPPE, STORM_PEAKS -> {
                grass = .3;
                tallGrass = .05;
                flowers = HIGH;
            }
            case ROCK_WASTES, STEAM_SPRINGS -> {
                grass = .18;
                flower = .004;
            }
            case STONE_FOREST -> {
                grass = .3;
                fern = .1;
            }
            case THORN_STEPPE, FAR_SAVANNA -> {
                grass = .5;
                tallGrass = .15;
                flower = 0;
                if (u > .985 && soil) {
                    c.set(x, y, z, DEAD);
                    return;
                }
            }
            case FROST_PINES, FAR_TAIGA -> {
                grass = .1;
                fern = .3;
                tallGrass = .06;
                if (u > .99) {
                    c.set(x, y, z, BERRY);
                    return;
                }
            }
            case GREAT_DUNES, SALT_FLATS, MESAS, WIND_ROCKS, RED_BADLANDS, FAR_ASH -> {
                grass = soil ? .1 : 0;
                fern = tallGrass = flower = 0;
            }
            case IRON_SNOW, FAR_SNOW -> grass = fern = tallGrass = flower = 0;
        }
        if (sand) {
            double many = t.land == com.noirm.world.lands.LandKind.WIND ? t == Terrain.GREAT_DUNES || t == Terrain.SALT_FLATS ? .002 : .008 : 0;
            if (u < many) {
                c.set(x, y, z, DEAD);
            } else if (u < many * 1.5 && t != Terrain.SALT_FLATS && free(c, x, y, z)) {
                for (int i = 0; i < 1 + (int) (v * 4); i++) {
                    c.set(x, y + i, z, CACTUS);
                }
            }
            return;
        }
        if (u < flower) {
            c.set(x, y, z, of(flowers, .5 + .5 * wide.at(x / 38.0, z / 38.0 + 90) + .18 * (v - .5)));
        } else if (u < flower + grass + fern) {
            boolean f = u > flower + grass;
            if (v < tallGrass) {
                tall(c, x, y, z, f ? BIG_FERN : TALL);
            } else {
                c.set(x, y, z, f ? FERN : SHORT);
            }
        }
    }

    private static boolean free(Canvas c, int x, int y, int z) {
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            if (!c.holds(x + d[0], y, z + d[1])) {
                return false;
            }
            for (int i = 0; i < 4; i++) {
                if (!c.get(x + d[0], y + i, z + d[1]).isAir()) {
                    return false;
                }
            }
        }
        return true;
    }
}
