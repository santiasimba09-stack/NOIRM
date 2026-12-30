package com.senrigan.world;

import com.noirm.world.lands.LandMap;
import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Noise2;
import com.senrigan.atlas.Rand;
import com.senrigan.atlas.Terrain;

import java.util.function.Consumer;

/**
 * Where every tree, bush and boulder of the new land stands. It is decided from the map alone (a jittered grid, thinned by
 * each country's taste), so any chunk can draw its share of a tree that stands in the next one, and the far view can know a
 * forest without making it. The shapes are in {@link Trees}.
 */
public final class Flora {
    public enum Kind {
        OAK(8), TALL(13), BIRCH(6), MAPLE(9), WILLOW(9), PINE(11), CEDAR(7), SNOWPINE(6), DEAD(7), STORM(8), ACACIA(9), PALM(8), MANGROVE(9), BAMBOO(4),
        CHERRY(10), JUNGLE(13), BUSH(3), BOULDER(7), LOG(8), ELDER(38);

        /** How far from its foot it may reach. */
        public final int reach;

        Kind(int reach) {
            this.reach = reach;
        }
    }

    /** One of them: its foot (the first block over the ground), its size (1 is usual) and its own randomness. */
    public record Plant(Kind kind, int x, int y, int z, double size, long seed, Terrain terrain) {}

    static final int CELL = 6, BIG = 27;

    private final AtlasMap map;
    private final long seed;
    private final Noise2 glade, grove;

    Flora(AtlasMap map, long seed) {
        this.map = map;
        this.seed = seed;
        glade = new Noise2(seed + 1);
        grove = new Noise2(seed + 2);
    }

    void draw(Canvas c) {
        each(c.x0, c.z0, c.x1, c.z1, p -> Trees.draw(c, p));
    }

    /** Calls {@code out} with everything that may reach into a box. */
    public void each(int ax, int az, int bx, int bz, Consumer<Plant> out) {
        int r = Kind.ELDER.reach;
        for (int j = Math.floorDiv(az - r, BIG); j <= Math.floorDiv(bz + r, BIG); j++) {
            for (int i = Math.floorDiv(ax - r, BIG); i <= Math.floorDiv(bx + r, BIG); i++) {
                Plant p = big(i, j);
                if (p != null) {
                    out.accept(p);
                }
            }
        }
        r = 13;
        for (int j = Math.floorDiv(az - r, CELL); j <= Math.floorDiv(bz + r, CELL); j++) {
            for (int i = Math.floorDiv(ax - r, CELL); i <= Math.floorDiv(bx + r, CELL); i++) {
                Plant p = small(i, j);
                if (p != null && p.x + p.kind.reach >= ax && p.x - p.kind.reach <= bx && p.z + p.kind.reach >= az && p.z - p.kind.reach <= bz) {
                    out.accept(p);
                }
            }
        }
    }

    /** The giant of a big cell, if one stands there. */
    Plant big(int i, int j) {
        long h = Rand.hash(seed, i, j, 21);
        int x = i * BIG + 4 + (int) (Rand.unit(h) * (BIG - 8)), z = j * BIG + 4 + (int) (Rand.unit(Rand.mix(h + 1)) * (BIG - 8));
        Spot s = map.column(x, z);
        if (s.terrain != Terrain.ELDER_FOREST || s.far < 30 && Rand.unit(Rand.mix(h + 2)) > s.far / 30) {
            return null;
        }
        if (s.wet() || s.has(LandMap.SITE) || s.on(Ground.BANK | Ground.SHORE | Shapes.MYOBOKU | Spot.WONDER) || glade.at(x / 160.0, z / 160.0) > .62 || steep(s) > 1.2 || map.tileAt(x, z).toRoad(x, z) < 11) {
            return null;
        }
        double heart = Math.min(1, s.far / 500);
        return new Plant(Kind.ELDER, x, s.top() + 1, z, .55 + .3 * heart + .28 * Rand.unit(Rand.mix(h + 3)), Rand.mix(h + 4), s.terrain);
    }

    private double steep(Spot s) {
        return Math.max(Math.abs(map.column(s.x + 2, s.z).height - s.height), Math.abs(map.column(s.x, s.z + 2).height - s.height)) / 2;
    }

    /** The plant of a small cell, if one stands there. */
    Plant small(int i, int j) {
        long h = Rand.hash(seed, i, j, 22);
        double u = Rand.unit(h), v = Rand.unit(Rand.mix(h + 1)), w = Rand.unit(Rand.mix(h + 2));
        if (u > .8) {
            return null; // nowhere is denser than this
        }
        int x = i * CELL + (int) (Rand.unit(Rand.mix(h + 3)) * CELL), z = j * CELL + (int) (Rand.unit(Rand.mix(h + 4)) * CELL);
        Spot s = map.column(x, z);
        if (s.has(LandMap.SITE) || s.on(Spot.ROAD | Shapes.MYOBOKU | Spot.WONDER | Ground.PADDY)) {
            return null;
        }
        Terrain t = s.terrain;
        boolean wet = s.wet();
        if (wet && (t != Terrain.TIDE_MARSH || s.water - s.top() > 3 || s.on(Ground.RIVER))) {
            return null;
        }
        double steep = steep(s), open = glade.fbm(x / 95.0, z / 95.0, 2), g = grove.at(x / 240.0, z / 240.0);
        if (steep > 1.7 || s.on(Ground.SHORE) && t != Terrain.WAVE_ISLES && t != Terrain.TIDE_MARSH && t != Terrain.FAR_JUNGLE) {
            return null;
        }
        if (s.height > SenriganBiomes.snow(t) + 40 && t != Terrain.IRON_SNOW && t != Terrain.FROST_PINES && t != Terrain.FAR_SNOW || s.rough > .5 && s.height > 150) {
            return null; // above the tree line
        }
        Kind k = pick(s, t, u, v, w, open, g, steep);
        if (k == null || map.tileAt(x, z).toRoad(x, z) < (k == Kind.BUSH || k == Kind.BAMBOO ? 2 : 4)) {
            return null;
        }
        if (t == Terrain.ELDER_FOREST || s.next == Terrain.ELDER_FOREST && s.far < 40) {
            // keep off the giants' roots
            int bi = Math.floorDiv(x, BIG), bj = Math.floorDiv(z, BIG);
            for (int b = -1; b <= 1; b++) {
                for (int a = -1; a <= 1; a++) {
                    Plant p = big(bi + a, bj + b);
                    if (p != null && Math.hypot(p.x - x, p.z - z) < 9 * p.size + 2) {
                        return null;
                    }
                }
            }
        }
        return new Plant(k, x, s.top() + 1, z, .8 + .45 * Rand.unit(Rand.mix(h + 5)), Rand.mix(h + 6), t);
    }

    /** What grows on a spot, or null: {@code u} against how thick the country's woods are here, {@code v} to choose. */
    private static Kind pick(Spot s, Terrain t, double u, double v, double w, double open, double g, double steep) {
        if (w < .03 && steep < 1.4 && rocky(t) > u) {
            return Kind.BOULDER;
        }
        boolean bank = s.on(Ground.BANK);
        switch (t) {
            case LEAF_FOREST -> {
                double d = .42 - .5 * Atlas.smooth((open - .25) / .3);
                return u > d ? u < d + .07 ? Kind.BUSH : null : v < .34 + .3 * g ? Kind.TALL : v < .86 ? Kind.OAK : v < .95 ? Kind.BIRCH : w < .5 ? Kind.LOG : Kind.BUSH;
            }
            case ELDER_FOREST -> {
                return u > .16 ? null : v < .35 ? Kind.TALL : v < .55 ? Kind.OAK : v < .85 ? Kind.BUSH : Kind.LOG;
            }
            case MAPLE_HILLS -> {
                double d = .34 - .4 * Atlas.smooth((open - .1) / .3);
                return u > d ? null : v < .72 ? Kind.MAPLE : v < .85 ? Kind.BIRCH : v < .95 ? Kind.OAK : Kind.BUSH;
            }
            case GREEN_PLAINS, FAR_PLAINS -> {
                double d = open > .42 ? .3 : .012;
                return u > d ? null : v < .7 ? Kind.OAK : v < .86 ? Kind.BUSH : v < .94 ? Kind.BIRCH : Kind.CHERRY;
            }
            case GRASS_SEA -> {
                return u > (open > .55 ? .25 : .006) ? null : v < .75 ? Kind.OAK : Kind.BUSH;
            }
            case RIVER_WOODS, RIVER_MEADOWS -> {
                double d = bank ? .3 : (t == Terrain.RIVER_WOODS ? .3 : .07) - .3 * Atlas.smooth((open - .2) / .3);
                return u > d ? null : bank ? v < .7 ? Kind.WILLOW : Kind.BUSH : v < .3 ? Kind.WILLOW : v < .7 ? Kind.OAK : v < .85 ? Kind.TALL : Kind.BUSH;
            }
            case THORN_STEPPE, FAR_SAVANNA -> {
                return u > (open > .2 ? .11 : .035) ? null : v < .6 ? Kind.ACACIA : v < .85 ? Kind.BUSH : Kind.DEAD;
            }
            case GREAT_DUNES, SALT_FLATS, RED_BADLANDS -> {
                return u < .0025 && w < .5 ? Kind.DEAD : null;
            }
            case MESAS, WIND_ROCKS -> {
                return u < .012 ? v < .5 ? Kind.DEAD : Kind.ACACIA : null;
            }
            case MIST_ISLES -> {
                double d = .36 - .4 * Atlas.smooth((open - .2) / .3);
                return u > d ? null : v < .45 + .3 * g ? Kind.CEDAR : v < .7 ? Kind.PINE : v < .85 ? Kind.WILLOW : Kind.BUSH;
            }
            case PINE_STACKS -> {
                return u > .3 - .25 * Atlas.smooth((open - .2) / .3) ? null : v < .8 ? Kind.PINE : Kind.BUSH;
            }
            case TIDE_MARSH -> {
                return u > .2 + .3 * open ? null : v < .85 ? Kind.MANGROVE : Kind.BUSH;
            }
            case STORM_PEAKS -> {
                return s.height > 210 || u > .05 + .1 * open ? null : v < .55 ? Kind.STORM : Kind.PINE;
            }
            case CLOUD_MEADOWS -> {
                return u > (open > .25 ? .22 : .01) ? null : v < .6 ? Kind.CEDAR : v < .85 ? Kind.PINE : Kind.BUSH;
            }
            case GREY_STEPPE -> {
                return u > (open > .4 ? .12 : .008) ? null : v < .5 ? Kind.STORM : Kind.PINE;
            }
            case ROCK_WASTES -> {
                return u > (open > .35 ? .08 : .012) ? null : v < .45 ? Kind.PINE : v < .7 ? Kind.DEAD : Kind.BUSH;
            }
            case STONE_FOREST -> {
                return u > .2 + .2 * open ? null : v < .6 ? Kind.PINE : v < .8 ? Kind.OAK : Kind.BUSH;
            }
            case HIGH_GRASS -> {
                return u > (open > .45 ? .16 : .008) ? null : v < .6 ? Kind.OAK : v < .8 ? Kind.PINE : Kind.BUSH;
            }
            case RAIN_LAKES -> {
                return u > .17 + .3 * open ? null : v < .5 ? Kind.WILLOW : v < .75 ? Kind.TALL : v < .85 ? Kind.DEAD : Kind.BUSH;
            }
            case IRON_SNOW, FAR_SNOW -> {
                return u > (open > .1 ? .28 : .015) ? null : v < .9 ? Kind.SNOWPINE : Kind.DEAD;
            }
            case FROST_PINES, FAR_TAIGA -> {
                return u > .42 - .5 * Atlas.smooth((open - .2) / .3) ? null : v < .75 ? Kind.SNOWPINE : v < .93 ? Kind.CEDAR : Kind.LOG;
            }
            case CASCADES -> {
                return u > .36 - .4 * Atlas.smooth((open - .3) / .3) ? null : v < .3 ? Kind.TALL : v < .6 ? Kind.WILLOW : v < .8 ? Kind.OAK : Kind.BUSH;
            }
            case TERRACES -> {
                return u > (open > .35 ? .3 : .01) ? null : v < .5 ? Kind.BAMBOO : v < .8 ? Kind.OAK : Kind.PINE;
            }
            case STEAM_SPRINGS -> {
                return u > (open > .1 ? .2 : .03) ? null : v < .5 ? Kind.PINE : v < .75 ? Kind.MAPLE : v < .85 ? Kind.DEAD : Kind.BUSH;
            }
            case TEA_HILLS -> {
                return g > .25 ? u < .75 ? Kind.BAMBOO : null : u > (open > .35 ? .25 : .012) ? null : v < .55 ? Kind.CHERRY : Kind.OAK;
            }
            case WAVE_ISLES -> {
                if (s.on(Ground.SHORE) || s.height < Atlas.SEA + 5) {
                    return u < .1 ? Kind.PALM : null;
                }
                return u > .26 - .3 * Atlas.smooth((open - .2) / .3) ? null : v < .3 ? Kind.PALM : v < .6 ? Kind.OAK : v < .8 ? Kind.PINE : Kind.BUSH;
            }
            case WHIRL_RUINS -> {
                return u > .24 - .3 * Atlas.smooth((open - .2) / .3) ? null : v < .5 ? Kind.MAPLE : v < .8 ? Kind.PINE : Kind.BUSH;
            }
            case FAR_JUNGLE -> {
                return u > .62 - .4 * Atlas.smooth((open - .4) / .3) ? null : s.on(Ground.SHORE) ? Kind.PALM : v < .4 ? Kind.JUNGLE : v < .7 ? Kind.BUSH : v < .85 ? Kind.BAMBOO : Kind.PALM;
            }
            case FAR_ASH -> {
                return u < .06 ? v < .8 ? Kind.STORM : Kind.DEAD : null;
            }
        }
        return null;
    }

    private static double rocky(Terrain t) {
        return switch (t) {
            case ROCK_WASTES, STORM_PEAKS, GREY_STEPPE, WIND_ROCKS, FAR_ASH -> 1;
            case HIGH_GRASS, STONE_FOREST, CASCADES, PINE_STACKS, IRON_SNOW, STEAM_SPRINGS -> .6;
            case GREAT_DUNES, SALT_FLATS, TIDE_MARSH, TERRACES, TEA_HILLS -> 0;
            default -> .3;
        };
    }
}
