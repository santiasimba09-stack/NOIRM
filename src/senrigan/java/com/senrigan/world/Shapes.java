package com.senrigan.world;

import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Noise2;
import com.senrigan.atlas.Rand;
import com.senrigan.atlas.Wonder;

/**
 * How each one-time place bends the ground it stands on: pits, cliffs, lakes, a hole in the sea. What stands on that ground
 * is built by {@link Relics}. Both work from the wonder alone, so any column can be asked for by itself.
 */
final class Shapes {
    /** Mount Myoboku's ground; ground made by a wonder that must stay dry though it lies below the sea. */
    static final int MYOBOKU = 1 << 22, HOLLOW = 1 << 23;
    private static final Noise2 GRAIN = new Noise2(0x5E21L), WAVE = new Noise2(0x5E22L);

    private Shapes() {}

    static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    static double smooth(double t) {
        return Atlas.smooth(t);
    }

    static double grain(double x, double z, double size) {
        return GRAIN.fbm(x / size, z / size, 2);
    }

    private static double bell(double v) {
        return Math.exp(-v * v);
    }

    private static void dry(Ground.Spot g) {
        g.water = Ground.DRY;
        g.flags &= ~(Ground.RIVER | Ground.LAKE | Ground.FALL | Ground.BANK | Ground.PADDY);
    }

    private static void wet(Ground.Spot g, int level) {
        g.water = level;
        g.flags = g.flags & ~(Ground.RIVER | Ground.FALL | Ground.SEA) | Ground.LAKE | HOLLOW;
    }

    private static void to(double[] out, double h, double k) {
        out[0] = lerp(out[0], h, k);
        out[1] = lerp(out[1], 6, k);
        out[2] *= 1 - k;
    }

    /** Shapes a column {@code dx, dz} from the wonder's middle: {@code out} is height, smoothness and jaggedness; {@code g} takes water and flags. */
    static void shape(Wonder w, double dx, double dz, double[] out, Ground.Spot g) {
        double d = Math.hypot(dx, dz);
        if (d >= w.radius) {
            return;
        }
        double c = Math.cos(w.turn), s = Math.sin(w.turn), u = dx * c + dz * s, v = dz * c - dx * s;
        switch (w.kind) {
            case STUMP -> stump(w, dx, dz, d, out, g);
            case CRATER -> crater(w, dx, dz, d, out, g);
            case STATUES -> statues(w, u, v, d, out, g);
            case SPIRAL -> spiral(dx, dz, d, out, g);
            case SKYFALL -> skyfall(w, u, v, d, out, g);
            case FROZEN -> frozen(w, dx, dz, d, out, g);
            case MYOBOKU -> myoboku(w, dx, dz, d, out, g);
            case SCAR -> scar(w, dx, dz, u, v, d, out, g);
        }
    }

    private static void stump(Wonder w, double dx, double dz, double d, double[] out, Ground.Spot g) {
        double k = smooth((w.radius - d) / 60);
        to(out, w.y + 9 * smooth((112 - d) / 60) + 2.4 * grain(w.x + dx, w.z + dz, 34), k);
        if (k > 0) {
            dry(g);
        }
        if (d < 88) {
            g.flags |= Spot.WONDER;
        }
    }

    // ---------------------------------------------------------------- the crater

    static final double PIT = 238, PIT_DEEP = 60;

    static int craterLake(Wonder w) {
        return (int) Math.max(12, w.y - PIT_DEEP + 9);
    }

    private static void crater(Wonder w, double dx, double dz, double d, double[] out, Ground.Spot g) {
        double a = Math.atan2(dz, dx), n = grain(w.x + dx, w.z + dz, 46);
        double edge = PIT + 9 * Math.sin(3 * a + w.seed % 7) + 14 * GRAIN.at(3 * Math.cos(a), 3 * Math.sin(a) + 40), t = d / edge;
        double rim = 15 * bell((d - edge - 4) / 26) * (1 + .5 * n);
        double h;
        if (t < 1) {
            double deep = PIT_DEEP * (1 - Math.pow(t, 2.3));
            // broken shelves: the ground sank in rings
            double step = 11, q = deep / step, whole = Math.floor(q), part = q - whole;
            deep = lerp(deep, (whole + smooth((part - .55) / .45)) * step, .75 * smooth((t - .2) / .2));
            double ray = Math.abs(Math.sin(a * 5.5 + 2.2 * GRAIN.at(dx / 90, dz / 90)));
            h = w.y - deep + 3.4 * n + 3 * (1 - ray) * t;
        } else {
            h = lerp(w.y + 2 * n, out[0], smooth((d - edge) / Math.max(30, w.radius - edge)));
        }
        double k = t < 1 ? 1 : smooth((w.radius - d) / 40);
        to(out, h + rim, k);
        if (k > 0) {
            dry(g);
            g.flags |= HOLLOW;
        }
        if (d < edge + 14) {
            g.flags |= Spot.WONDER;
        }
        int lake = craterLake(w);
        if (t < .8 && out[0] < lake) {
            wet(g, lake);
        }
    }

    // ---------------------------------------------------------------- the two giants' valley (u runs with the water)

    static final double GAP = 55;

    static int pool(Wonder w) {
        return (int) Math.max(Atlas.SEA + 1, w.y - 3);
    }

    static int brim(Wonder w) {
        return pool(w) + 37;
    }

    private static void statues(Wonder w, double u, double v, double d, double[] out, Ground.Spot g) {
        double x = w.x + u, z = w.z + v, n = grain(x, z, 38), av = Math.abs(v) + 3.5 * grain(x + 90, z, 17);
        int low = pool(w), high = brim(w);
        double k = smooth((w.radius - d) / 62);
        // how far into the valley this is: below 0 inside
        double open = lerp(GAP, 20, smooth((u - 105) / 70)), wall = Math.max(av - open, -u - 1.5 * n);
        double lip = u < 0 ? 0 : 9 * bell((av - open - 9) / 16);
        double top = high + 3 + 3 * n + 12 * smooth((av - 40) / 90) * (u > -60 ? 1 : smooth((u + 170) / 110)) + lip;
        double floor = low - 9 + 2 * n + (u > 70 ? 7.5 * smooth((u - 90) / 75) : 0) + 12 * smooth((u - 172) / 26);
        double h = wall < 0 ? floor : lerp(floor, top, smooth((wall + .5) / 5.5));
        to(out, h, k);
        if (k > 0) {
            dry(g);
        }
        if (k > .4 && wall < 6 && u > -4 && u < 185) {
            g.flags |= Spot.WONDER;
        }
        if (wall < 7 && u > 0 && out[0] < low) {
            wet(g, low);
            return;
        }
        // the river above: from a tarn to the lip
        double bed = Math.max(av - 15 - 2 * n, u - .5), tarn = Math.hypot(u + 128, v) - 38 - 6 * n, in = Math.min(tarn, u < 1 && u > -128 ? bed : 1e9);
        if (in < 10 && u < 1) {
            out[0] = lerp(Math.min(out[0], high - 5 + 2 * n), Math.max(out[0], high + 1.5), smooth((in + 3) / 5));
            if (in < 3) {
                g.flags |= Spot.WONDER;
            }
            if (in < 1 && out[0] < high) {
                wet(g, high);
            } else {
                out[0] = Math.max(out[0], high + 1);
            }
        }
    }

    // ---------------------------------------------------------------- the spiral sea

    static final double HOLE = 33;
    static final int SPIRAL_FLOOR = 13;

    /** The sea's top water block {@code d} blocks from the middle. */
    static int funnel(double dx, double dz, double d) {
        double t = Math.max(0, (205 - d) / (205 - HOLE));
        double arm = Math.sin(2 * Math.atan2(dz, dx) + 5.2 * Math.log(d + 6));
        return (int) Math.round(Atlas.SEA - 1 - 35 * Math.pow(t, 1.8) - 1.3 * t * (arm > 0 ? 1 : 0));
    }

    private static void spiral(double dx, double dz, double d, double[] out, Ground.Spot g) {
        double k = smooth((210 - d) / 60);
        double h = SPIRAL_FLOOR - .4 + (d > HOLE ? Math.min(16, (d - HOLE) * .13) * (d < 150 ? 1 : 1) : 0) + (d > HOLE + 2 ? 2 * grain(dx, dz, 22) : 0);
        to(out, h, k);
        dry(g);
        if (d < HOLE) {
            g.flags = g.flags & ~Ground.SEA | HOLLOW | Spot.WONDER;
            return;
        }
        int level = funnel(dx, dz, d);
        out[0] = Math.min(out[0], level - 4);
        g.water = level;
        g.flags |= Ground.SEA | HOLLOW;
        // which way it turns
        g.flowX = (float) (-dz / d);
        g.flowZ = (float) (dx / d);
    }

    // ---------------------------------------------------------------- the waterfall higher than the clouds

    static final double FALL_EDGE = 58, FALL_HALF = 13;

    static int summit(Wonder w) {
        return (int) Math.min(318, w.y + 214);
    }

    static int plunge(Wonder w) {
        return (int) Math.max(Atlas.SEA + 1, w.y - 2);
    }

    private static void skyfall(Wonder w, double u, double v, double d, double[] out, Ground.Spot g) {
        double x = w.x + u, z = w.z + v, n = grain(x, z, 60), m = grain(x + 300, z, 21);
        int high = summit(w), low = plunge(w);
        double ex = (u + 72) / 130, ez = v / 158, e = Math.sqrt(ex * ex + ez * ez), sd = (e - 1) * 140 + 17 * n + 6 * m;
        // the face the water falls from is one clean cliff
        double face = u - FALL_EDGE + 3.5 * m * smooth((Math.abs(v) - 14) / 6), plain = 1 - smooth((Math.abs(v) - 17) / 34);
        sd = lerp(sd, face, plain * smooth((u + 40) / 60));
        double tall = high - w.y, h;
        if (sd < 0) {
            h = high + 3 + 7 * n + 10 * smooth(-sd / 90) - 7 * smooth((sd + 9) / 9);
        } else {
            // three great steps down, then scree
            double a = 1 - smooth(sd / 5), b = 1 - smooth((sd - 9 - 7 * m) / 7), c = 1 - smooth((sd - 22 - 9 * n) / 9), f = 1 - smooth((sd - 34) / 66);
            h = w.y + tall * (.36 * a + .34 * b + .2 * c + .10 * f * f) + 4 * m * c;
            double sheer = w.y + tall * (1 - smooth(sd / 2.2));
            h = lerp(h, sheer, plain * smooth((u - 20) / 30));
        }
        double k = smooth((w.radius - d) / 50);
        to(out, h, sd < 40 ? Math.max(k, sd < 0 ? 1 : 0) : k);
        out[2] = sd > 0 && sd < 40 ? .5 * (1 - plain) : 0;
        if (k > 0) {
            dry(g);
        }
        double pool = Math.hypot((u - FALL_EDGE - 27) / 1.0, v * .8) - 40 - 4 * m;
        if (u > FALL_EDGE && pool < 14) {
            out[0] = lerp(low - 11 + 2 * m, Math.max(out[0], low + 2), smooth((pool + 9) / 14));
            g.flags |= Spot.WONDER;
            if (out[0] < low) {
                wet(g, low);
            }
            return;
        }
        double lake = Math.hypot(u + 105, v * .85) - 36 - 7 * n, run = u > -105 && u <= FALL_EDGE ? Math.abs(v + 5 * Math.sin(u / 26) * smooth((30 - u) / 30)) - FALL_HALF - 1.5 * m * smooth((40 - u) / 20) : 1e9;
        double in = Math.min(lake, run);
        if (in < 9 && u <= FALL_EDGE) {
            out[0] = lerp(high - 4 + m, Math.max(out[0], high + 2), smooth((in + 3) / 5));
            if (in < 1 && out[0] < high) {
                g.flags |= Spot.WONDER;
                wet(g, high);
            } else {
                out[0] = Math.max(out[0], high + 1);
            }
        }
    }

    // ---------------------------------------------------------------- the frozen battlefield, the toads' mountain

    private static void frozen(Wonder w, double dx, double dz, double d, double[] out, Ground.Spot g) {
        double x = w.x + dx, z = w.z + dz, n = grain(x, z, 70), k = smooth((w.radius - d) / 80);
        to(out, w.y + 5 * n + 1.5 * grain(x, z, 18) + 9 * smooth((d - 150) / 60) * (.5 + n), k);
        if (k > 0) {
            dry(g);
        }
        if (d < 170) {
            g.flags |= Spot.WONDER;
        }
    }

    private static void myoboku(Wonder w, double dx, double dz, double d, double[] out, Ground.Spot g) {
        double x = w.x + dx, z = w.z + dz, r = w.radius * (.86 + .1 * WAVE.at(x / 480, z / 480));
        double k = smooth((r + 30 - d) / 170);
        if (k <= 0) {
            return;
        }
        int lake = w.y - 4;
        double h = w.y + 7 * grain(x, z, 200) + 2 * grain(x + 70, z, 50) + 1.5, dip = WAVE.fbm(x / 230 + 40, z / 230 - 40, 2) - .3 * smooth((170 - d) / 80);
        // round stone hills like toads' backs
        double hill = WAVE.at(x / 130 - 9, z / 130 + 77);
        h += 34 * smooth((hill - .38) / .3) * smooth((d - 130) / 80);
        h = lerp(h, lake - 7, smooth((dip - .2) / .16));
        to(out, h, k);
        dry(g);
        if (k > .85 && out[0] < lake) {
            wet(g, lake);
        } else if (k > .85) {
            out[0] = Math.max(out[0], lake + .2);
        }
        if (d < r) {
            g.flags |= MYOBOKU;
        }
    }

    // ---------------------------------------------------------------- scars

    /** What made a scar: 0 a blade, 1 a rain of blasts, 2 a field of stone spears, 3 a great fire, 4 a turning sphere, 5 a giant's steps. */
    static int scarOf(Wonder w) {
        return Math.floorMod((int) (w.seed >>> 7), 6);
    }

    /** The {@code i}th hole of a scar: x, z from the middle, and its radius. */
    static double[] hole(Wonder w, int i) {
        long h = Rand.hash(w.seed, i, 3, 8);
        double a = 2 * Math.PI * Rand.unit(h), r = w.radius * .74 * Math.sqrt(Rand.unit(Rand.mix(h + 1))), size = 10 + 26 * Math.pow(Rand.unit(Rand.mix(h + 2)), 2);
        return i == 0 ? new double[] {0, 0, 42} : new double[] {r * Math.cos(a), r * Math.sin(a), size};
    }

    private static void scar(Wonder w, double dx, double dz, double u, double v, double d, double[] out, Ground.Spot g) {
        double k = smooth((w.radius - d) / 90), x = w.x + dx, z = w.z + dz, cut = 0;
        out[2] *= 1 - k;
        switch (scarOf(w)) {
            case 0 -> {
                for (int i = 0; i < 3; i++) {
                    long h = Rand.hash(w.seed, i, 5, 9);
                    double a = i * .5 - .5 + .3 * Rand.unit(h), off = (i - 1) * 46 + 30 * (Rand.unit(Rand.mix(h)) - .5), p = u * Math.cos(a) + v * Math.sin(a), q = v * Math.cos(a) - u * Math.sin(a) - off;
                    double along = 1 - Math.pow(Math.min(1, Math.abs(p) / (w.radius * (.62 + .3 * Rand.unit(Rand.mix(h + 1))))), 4), half = 5.5 * along + .8 * grain(x, z, 9);
                    if (along > 0) {
                        cut = Math.min(cut, -30 * along * (1 - smooth((Math.abs(q) - half) / 2.6)));
                        out[0] += 4 * along * bell((Math.abs(q) - half - 6) / 4) * k;
                    }
                }
            }
            case 1 -> {
                for (int i = 0; i < 15; i++) {
                    double[] o = hole(w, i);
                    double t = Math.hypot(dx - o[0], dz - o[1]) / o[2];
                    if (t < 1.7) {
                        cut = Math.min(cut, t < 1 ? -o[2] * .42 * (1 - t * t) : 0);
                        out[0] += o[2] * .13 * bell((t - 1.08) / .2) * k;
                    }
                }
            }
            case 3 -> cut = -5 * (1 - smooth((d - w.radius * .55) / (w.radius * .3)));
            case 4 -> {
                double r = w.radius * .52, t = d / r, turn = Math.sin(3 * Math.atan2(dz, dx) + 7 * Math.log(d + 4));
                cut = t < 1 ? -44 * (1 - Math.pow(t, 1.35)) + 3.4 * turn * Math.min(1, t * 2) * (1 - t * t) : 0;
                out[0] += 8 * bell((t - 1.06) / .13) * k;
            }
            case 5 -> {
                for (int i = 0; i < 6; i++) {
                    double p = u + w.radius * .72 - i * w.radius * .29, q = v - (i % 2 == 0 ? 21 : -21);
                    double sole = Math.pow(Math.abs(p) / 27, 2.6) + Math.pow(Math.abs(q) / (p > 0 ? 14.5 : 11), 2.6), toe = 1e9;
                    for (int j = 0; j < 4; j++) {
                        toe = Math.min(toe, Math.hypot(p - 31 + Math.abs(j - 1.3) * 2.6, q - (j - 1.5) * 8.2) / 4.6);
                    }
                    double t = Math.min(sole, toe * toe);
                    cut = Math.min(cut, -9.5 * (1 - smooth((t - .75) / .4)));
                    out[0] += 1.8 * bell((sole - 1.5) / .5) * k;
                }
            }
            default -> {
            }
        }
        out[0] += cut * k;
        if (cut < -1.5) {
            dry(g);
            g.flags |= HOLLOW;
        }
        if (cut < -1 || d < w.radius * .55) {
            g.flags |= Spot.WONDER;
        }
    }
}
