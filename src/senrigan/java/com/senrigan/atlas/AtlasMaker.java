package com.senrigan.atlas;

import com.noirm.world.lands.LandKind;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Works out one {@link Atlas}: rough idea ({@link Layout}), coast, regions, height, then a few thousand years of rain. The
 * rain is what makes it look like land: water runs down, joins, cuts valleys into the ranges and carries on to the sea, and
 * where enough of it comes together there is a river. About a second for 32 x 32 km.
 */
final class AtlasMaker {
    /** The erosion's grid: half the atlas's. */
    private static final int M = Atlas.N / 2, MC = Atlas.CELL * 2;
    private static final double SEA = Atlas.SEA;

    private final Atlas a;
    private final Rand rand;
    private final Layout layout;
    private final Noise2 coast, hills, veins, wide;

    AtlasMaker(Atlas atlas) {
        a = atlas;
        rand = new Rand(Rand.hash(a.seed, a.tx, a.tz, 1));
        layout = a.tx == 0 && a.tz == 0 ? Layout.known(rand) : Layout.unknown(rand);
        long s = Rand.hash(a.seed, a.tx, a.tz, 2);
        coast = new Noise2(s + 1);
        hills = new Noise2(s + 2);
        veins = new Noise2(s + 3);
        wide = new Noise2(s + 4);
    }

    /** Tile blocks (from the tile's corner) to the layout's 0..1. */
    private static double unit(double block) {
        return .5 + (block - Atlas.SIZE / 2.0) / 30000;
    }

    private static double blocks(double unit) {
        return (unit - .5) * 30000 + Atlas.SIZE / 2.0;
    }

    void make() {
        a.shape = layout.shape;
        double[][] isle = isles();
        // ---- the coast: above 0 is land
        float[] c = new float[M * M];
        java.util.stream.IntStream.range(0, M).parallel().forEach(j -> {
            for (int i = 0; i < M; i++) {
                c[j * M + i] = (float) ground(unit((i + .5) * MC), unit((j + .5) * MC), isle);
            }
        });
        regions(c);
        // ---- the low land: each region's own height, softened into its neighbours, down to the beach
        float[] base = new float[M * M], roll = new float[M * M], wet = new float[M * M];
        java.util.stream.IntStream.range(0, M).parallel().forEach(j -> {
            for (int i = 0; i < M; i++) {
                Region r = a.regions[a.regionAt((i + .5) * MC, (j + .5) * MC)];
                int k = j * M + i;
                base[k] = (float) r.terrain.base;
                roll[k] = (float) r.terrain.roll;
                wet[k] = (float) r.terrain.wet;
            }
        });
        blur(base, 5);
        blur(roll, 5);
        blur(wet, 4);
        if (a.make >= 2) {
            float[] up = new float[M * M];
            java.util.stream.IntStream.range(0, M).parallel().forEach(j -> {
                for (int i = 0; i < M; i++) {
                    int k = j * M + i;
                    up[k] = c[k] <= 0 ? 0 : (float) (uplift(unit((i + .5) * MC), unit((j + .5) * MC)) * Atlas.smooth(c[k] / .12));
                }
            });
            new Carver(a).carve(c, base, roll, up, wet, this::squash);
            finish(a.height, wet);
            return;
        }
        float[] h = new float[M * M], up = new float[M * M];
        java.util.stream.IntStream.range(0, M).parallel().forEach(j -> {
            for (int i = 0; i < M; i++) {
                int k = j * M + i;
                double bx = (i + .5) * MC, bz = (j + .5) * MC;
                if (c[k] <= 0) {
                    double d = -c[k];
                    h[k] = (float) (SEA - 3 - 46 * Atlas.smooth(d / .5) + 3 * hills.fbm(bx / 900, bz / 900, 2));
                    continue;
                }
                double shore = Atlas.smooth(c[k] / (.10 + .10 * wide.at(bx / 5200, bz / 5200)));
                double rolling = .5 + .5 * hills.fbm(bx / 1500, bz / 1500, 3);
                h[k] = (float) (SEA + 1.2 + shore * (base[k] * (.55 + .45 * Atlas.smooth(c[k] / .3)) + roll[k] * (rolling - .25)) + 2.5 * hills.fbm(bx / 260, bz / 260, 2) * shore);
                up[k] = (float) (uplift(unit(bx), unit(bz)) * Atlas.smooth(c[k] / .12));
            }
        });
        // ---- rain
        Flow flow = new Flow(M);
        float[] rain = new float[M * M];
        for (int k = 0; k < rain.length; k++) {
            rain[k] = c[k] > 0 ? wet[k] : 0;
        }
        for (int step = 0; step < 26; step++) {
            for (int k = 0; k < h.length; k++) {
                if (c[k] > 0) {
                    h[k] += up[k] * 19f;
                }
            }
            flow.route(h, SEA);
            flow.gather(rain);
            flow.cut(h, .10f, SEA);
            flow.slump(h, 58f, SEA);
        }
        // ---- finer
        int n = Atlas.N;
        float[] f = a.height;
        java.util.stream.IntStream.range(0, n).parallel().forEach(j -> {
            for (int i = 0; i < n; i++) {
                double x = (i + .5) / 2 - .5, z = (j + .5) / 2 - .5;
                double v = Atlas.cubic(h, M, x, z), cc = Atlas.linear(c, M, x, z), u = Atlas.linear(up, M, x, z);
                double bx = (i + .5) * Atlas.CELL, bz = (j + .5) * Atlas.CELL;
                a.rough[j * n + i] = (float) Math.min(1, u * 1.3);
                if (cc > 0) {
                    v = squash(v, bx, bz);
                    v = Math.max(v, SEA + .6) + Math.min(u, .8) * 74 * (veins.ridged(bx / 700, bz / 700, 4) - .42);
                    // rough enough that water has to look for its way
                    v += Atlas.smooth(cc / .06) * (3.2 * hills.fbm(bx / 190, bz / 190, 3) + 1.6 * (Rand.unit(Rand.hash(a.seed, i, j, 9)) - .5));
                    v = Math.max(v, SEA + .6);
                } else {
                    v = Math.min(v, SEA - 1.5);
                }
                f[j * n + i] = (float) v;
                a.shore[j * n + i] = (float) cc;
            }
        });
        finish(f, wet);
    }

    private void finish(float[] f, float[] wet) {
        int n = Atlas.N;
        steps(f);
        float[] fine = new float[n * n];
        java.util.stream.IntStream.range(0, n).parallel().forEach(j -> {
            for (int i = 0; i < n; i++) {
                fine[j * n + i] = a.shore[j * n + i] > 0 ? (float) Atlas.linear(wet, M, (i + .5) / 2 - .5, (j + .5) / 2 - .5) : 0;
            }
        });
        Flow river = new Flow(n);
        for (int step = 0; step < 3; step++) {
            river.route(f, SEA);
            river.gather(fine);
            river.cut(f, .016f, SEA);
            river.slump(f, 40f, SEA);
        }
        river.route(f, SEA);
        river.gather(fine);
        a.rivers = new Rivers(a, river, f, new Rand(Rand.hash(a.seed, a.tx, a.tz, 5)));
    }

    // ================================================================ the coast

    private double[][] isles() {
        List<double[]> out = new ArrayList<>();
        for (Layout.Isles s : layout.isles) {
            for (int i = 0; i < s.n(); i++) {
                double r = s.size() * rand.in(.55, 1.5);
                out.add(new double[] {s.x() + rand.gauss() * s.spread(), s.y() + rand.gauss() * s.spread(), r * rand.in(.7, 1.4), r * rand.in(.7, 1.4)});
            }
        }
        return out.toArray(new double[0][]);
    }

    private double ground(double u, double v, double[][] isle) {
        double x = u + .040 * coast.fbm(u * 5 + 3, v * 5, 4), y = v + .040 * coast.fbm(u * 5 - 40, v * 5 + 9, 4);
        double c = -1.2;
        for (Layout.Blob b : layout.blobs) {
            c = Math.max(c, 1 - Math.hypot((x - b.x()) / b.rx(), (y - b.y()) / b.ry()));
        }
        double rag = coast.fbm(u * 7 + 11, v * 7 + 5, 6, .55);
        c += rag * .34;
        for (Layout.Cut s : layout.cuts) {
            double d = segment(x, y, s.ax(), s.ay(), s.bx(), s.by()) / s.w();
            c -= Math.exp(-d * d) * 1.1;
        }
        // The Water is always islands, whatever ground lay in its place.
        for (Layout.Heart h : layout.hearts) {
            if (h.kind() == LandKind.WATER) {
                double d = Math.hypot(x - h.x(), y - h.y()) / .135;
                double in = Math.exp(-d * d * d * d);
                double islands = .36 * coast.fbm(u * 19 + 70, v * 19 - 20, 4, .5) - .15 + .5 * Math.max(0, 1 - Math.hypot(x - h.x(), y - h.y()) / .042);
                c = c * (1 - in) + islands * in;
            }
        }
        for (double[] b : isle) {
            double e = 1 - Math.hypot((x - b[0]) / b[2], (y - b[1]) / b[3]);
            c = Math.max(c, e * .5 + .22 * coast.fbm(u * 24, v * 24 + 31, 3) - .04);
        }
        double rim = Math.max(Math.abs(u - .5), Math.abs(v - .5));
        c -= 3 * Atlas.smooth((rim - .455 + .05 * coast.fbm(u * 6 - 9, v * 6 + 77, 3)) / .06);
        return c;
    }

    static double segment(double x, double y, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay, len = dx * dx + dy * dy;
        double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / len));
        return Math.hypot(x - ax - t * dx, y - ay - t * dy);
    }

    // ================================================================ regions

    /** Scatters the regions over the land, gives each to the land whose heart pulls most, and chooses its country. */
    private void regions(float[] c) {
        List<Region> all = new ArrayList<>();
        boolean known = layout.shape != 'U';
        for (int i = 0; i < layout.hearts.size(); i++) {
            Layout.Heart h = layout.hearts.get(i);
            all.add(new Region(i, h.kind(), blocks(h.x()), blocks(h.y())));
        }
        for (int i = 0; i < 9000; i++) {
            double x = rand.in(.05, .95) * Atlas.SIZE, z = rand.in(.05, .95) * Atlas.SIZE;
            double cc = c[(int) (z / MC) * M + (int) (x / MC)];
            int land = heart(unit(x), unit(z));
            Layout.Heart h = layout.hearts.get(land);
            if (cc < (h.kind() == LandKind.WATER ? -.2 : -.02)) {
                continue;
            }
            double gap = known && !h.kind().great() ? 1500 : 2150;
            boolean free = true;
            for (Region r : all) {
                if (Math.hypot(r.x - x, r.z - z) < gap) {
                    free = false;
                    break;
                }
            }
            if (free) {
                all.add(new Region(land, h.kind(), x, z));
            }
        }
        a.regions = all.toArray(new Region[0]);
        a.lands = layout.hearts.size();
        a.index();
        // The country of each region: every kind of a land's countries once first, then by share.
        for (int land = 0; land < a.lands; land++) {
            LandKind kind = layout.hearts.get(land).kind();
            List<Terrain> of = new ArrayList<>();
            for (Terrain t : Terrain.values()) {
                if (t.land == kind && t.share > 0) {
                    of.add(t);
                }
            }
            double[] used = new double[of.size()];
            for (Region r : a.regions) {
                if (r.land != land) {
                    continue;
                }
                int best = 0;
                double low = 1e9;
                for (int i = 0; i < used.length; i++) {
                    double u = (used[i] + rand.unit() * .9) / of.get(i).share;
                    if (u < low) {
                        low = u;
                        best = i;
                    }
                }
                used[best]++;
                r.terrain = of.get(best);
            }
        }
        // The giant forest: the Fire's region that lies furthest from any sea and other land, but not its heart.
        Region elder = null;
        double most = -1;
        for (Region r : a.regions) {
            if (r.kind == LandKind.FIRE && r != a.regions[r.land]) {
                double in = Math.min(.35, c[(int) (r.z / MC) * M + (int) (r.x / MC)]) + rand.unit() * .08;
                if (in > most) {
                    most = in;
                    elder = r;
                }
            }
        }
        if (elder != null) {
            elder.terrain = Terrain.ELDER_FOREST;
        }
        for (int i = 0; i < a.regions.length; i++) {
            a.regions[i].id = i;
        }
    }

    private int heart(double u, double v) {
        int best = 0;
        double low = 1e9;
        for (int i = 0; i < layout.hearts.size(); i++) {
            Layout.Heart h = layout.hearts.get(i);
            double d = Math.hypot(u - h.x(), v - h.y()) / h.pull();
            if (d < low) {
                low = d;
                best = i;
            }
        }
        return best;
    }

    // ================================================================ height

    /** How hard the ground is pushed up here: the ranges, with foothills, lower at their passes. */
    private double uplift(double u, double v) {
        double x = u + .010 * wide.fbm(u * 14, v * 14, 3), y = v + .010 * wide.fbm(u * 14 + 50, v * 14, 3), most = 0;
        for (Layout.Range r : layout.ranges) {
            double d = 1e9;
            for (int i = 0; i + 1 < r.xs().length; i++) {
                d = Math.min(d, segment(x, y, r.xs()[i], r.ys()[i], r.xs()[i + 1], r.ys()[i + 1]));
            }
            double k = d / r.w();
            double along = .72 + .5 * wide.at(u * 11 + r.w() * 999, v * 11);
            most = Math.max(most, r.high() * along * (.66 * Math.exp(-k * k) + .34 * Math.exp(-(k / 2.6) * (k / 2.6))));
        }
        return Math.max(0, most - .015);
    }

    /** Peaks bend over below the sky: 260 in most lands, 470 in the Lightning's. */
    private double squash(double v, double bx, double bz) {
        if (v < 130) {
            return v;
        }
        Atlas.Own o = a.own(bx, bz, new Atlas.Own());
        double t = .5 + .5 * Atlas.smooth(o.border / 700);
        double mine = cap(a.regions[o.region].kind), theirs = o.other < 0 ? mine : cap(a.regions[o.other].kind);
        double room = theirs + (mine - theirs) * t - 130;
        return 130 + room * (1 - Math.exp(-(v - 130) / room));
    }

    private static double cap(LandKind k) {
        return k == LandKind.LIGHTNING ? 560 : k == LandKind.IRON || k == LandKind.UNKNOWN ? 300 : 260;
    }

    /** The Waterfall's land goes down to the plain in great steps, so its rivers have to jump. */
    private void steps(float[] f) {
        int n = Atlas.N;
        java.util.stream.IntStream.range(0, n).parallel().forEach(j -> {
            for (int i = 0; i < n; i++) {
                int k = j * n + i;
                if (a.shore[k] <= 0) {
                    continue;
                }
                Region r = a.regions[a.regionAt((i + .5) * Atlas.CELL, (j + .5) * Atlas.CELL)];
                if (r.terrain != Terrain.CASCADES) {
                    continue;
                }
                double in = Atlas.smooth(a.edgeAt((i + .5) * Atlas.CELL, (j + .5) * Atlas.CELL) / 260);
                double step = 27, over = f[k] - SEA - 4, s = Math.floor(over / step), t = over / step - s;
                double flat = SEA + 4 + step * (s + Atlas.smooth((t - .62) / .2)) + 3 * t;
                f[k] = (float) (f[k] + (flat - f[k]) * in);
            }
        });
    }

    static void blur(float[] v, int r) {
        float[] t = new float[v.length];
        for (int pass = 0; pass < 2; pass++) {
            line(v, t, r, 1, M);
            line(t, v, r, M, 1);
        }
    }

    private static void line(float[] from, float[] to, int r, int step, int next) {
        java.util.stream.IntStream.range(0, M).parallel().forEach(j -> {
            int o = j * next;
            double sum = 0;
            for (int i = -r; i <= r; i++) {
                sum += from[o + step * Math.max(0, Math.min(M - 1, i))];
            }
            for (int i = 0; i < M; i++) {
                to[o + step * i] = (float) (sum / (2 * r + 1));
                sum += from[o + step * Math.min(M - 1, i + r + 1)] - from[o + step * Math.max(0, i - r)];
            }
        });
    }
}
