package com.senrigan.atlas;

import com.noirm.world.lands.LandKind;

/** Finds the places for the wonders: one of each in the known world, far from each other, each in country that suits it. */
final class Wonders {
    private final Atlas a;
    private final Planner p;
    private final Rand r;

    Wonders(Atlas atlas, Planner planner, Rand rand) {
        a = atlas;
        p = planner;
        r = rand;
    }

    private interface Taste {
        /** How well a spot suits (higher is better), or below 0 for not at all. */
        double of(double x, double z, Terrain t);
    }

    void place() {
        put(Wonder.Kind.SKYFALL, 9000, (x, z, t) -> {
            double rough = a.rough(x, z);
            return a.shore(x, z) < .06 ? -1 : 30 + (t == Terrain.CASCADES ? 40 : 0) + 60 * Math.min(rough, .5) - (t.land == LandKind.WIND ? 60 : 0) - .1 * p.uneven(x, z, 200, true);
        });
        put(Wonder.Kind.STATUES, 9000, (x, z, t) -> a.shore(x, z) < .06 || t.land == LandKind.WIND ? -1 : 40 + 40 * Math.min(.4, a.rough(x, z)) - .3 * p.uneven(x, z, 230, true)
                + (t.land == LandKind.FIRE || t.land == LandKind.SOUND || t.land == LandKind.WATERFALL ? 15 : 0));
        put(Wonder.Kind.STUMP, 9000, (x, z, t) -> a.shore(x, z) < .08 || a.rough(x, z) > .1 ? -1 : 60 - p.uneven(x, z, 170, true) + 10 * t.wet - (t.land == LandKind.WIND ? 20 : 0));
        put(Wonder.Kind.CRATER, 9000, (x, z, t) -> a.shore(x, z) < .08 || a.rough(x, z) > .15 ? -1 : 60 - p.uneven(x, z, 340, true) + (t.wet < .6 ? 15 : 0));
        put(Wonder.Kind.FROZEN, 9000, (x, z, t) -> a.shore(x, z) < .05 || t.land != LandKind.IRON && t.land != LandKind.FROST ? -1 : 80 - p.uneven(x, z, 220, true));
        put(Wonder.Kind.SPIRAL, 20000, (x, z, t) -> {
            double s = a.shore(x, z);
            if (s > -.35 || s < -1.6 || x < 2600 || z < 2600 || x > Atlas.SIZE - 2600 || z > Atlas.SIZE - 2600) {
                return -1;
            }
            double d = 1e9;
            for (Region q : a.regions) {
                if (q.kind == LandKind.WHIRLPOOL) {
                    d = Math.min(d, Math.hypot(q.x - x, q.z - z));
                }
            }
            return 200 - d * .01;
        });
        for (int i = 0; i < 2; i++) {
            put(Wonder.Kind.MYOBOKU, 6000, (x, z, t) -> a.shore(x, z) < .1 || a.rough(x, z) > .12 || t == Terrain.ELDER_FOREST ? -1 : 200 - p.uneven(x, z, 600, false));
        }
        for (int i = 0; i < 9; i++) {
            put(Wonder.Kind.SCAR, 500, (x, z, t) -> a.shore(x, z) < .05 || a.rough(x, z) > .3 ? -1 : 120 - p.uneven(x, z, 200, true) + r.in(0, 60));
        }
    }

    private void put(Wonder.Kind kind, int tries, Taste taste) {
        double best = 0, bx = 0, bz = 0;
        for (int i = 0; i < tries; i++) {
            double x = r.in(1800, Atlas.SIZE - 1800), z = r.in(1800, Atlas.SIZE - 1800);
            int k = (int) (z / Atlas.CELL) * Atlas.N + (int) (x / Atlas.CELL);
            if (kind != Wonder.Kind.SPIRAL && a.shore[k] < .04 || p.free(x, z) < (kind == Wonder.Kind.SCAR ? 900 : 3200)) {
                continue;
            }
            double s = taste.of(x, z, a.regions[a.regionAt(x, z)].terrain);
            if (s > best) {
                best = s;
                bx = x;
                bz = z;
            }
        }
        if (best > 0) {
            double size = kind.radius * (kind == Wonder.Kind.SCAR || kind == Wonder.Kind.MYOBOKU ? r.in(.8, 1.2) : 1);
            // Which way the ground falls: cliffs and valleys face it.
            double gx = a.height(bx + 200, bz) - a.height(bx - 200, bz), gz = a.height(bx, bz + 200) - a.height(bx, bz - 200);
            double turn = Math.hypot(gx, gz) < 2 ? r.in(0, 2 * Math.PI) : Math.atan2(-gz, -gx);
            p.wonders.add(new Wonder(kind, bx, bz, size, kind == Wonder.Kind.SPIRAL ? 62 : p.level(bx, bz, size * .6), turn, r.next()));
        }
    }
}
