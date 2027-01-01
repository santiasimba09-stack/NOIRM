package com.senrigan.atlas;

import java.util.Arrays;

/**
 * A tile's rivers as short straight pieces: each has two ends, a width at each and one water level. Level only ever drops
 * downstream; where it drops there is a small step, or a waterfall. Found by square for one column at a time.
 */
public final class Rivers {
    /** Water needed for a river to show (cells of 32 x 32 blocks that drain through). */
    static final float START = 900, SPRING = 420;
    private final float start;
    public static final int REACH = 72;
    private static final int G = Atlas.SIZE / 64;

    public int count;
    public float[] ax = new float[4096], az = new float[4096], bx = new float[4096], bz = new float[4096], wa = new float[4096], wb = new float[4096];
    /** The level of the water's top block, and how far it falls at this piece's upper end. */
    public short[] level = new short[4096], fall = new short[4096];
    private final int[] first = new int[G * G + 1];
    private int[] list;

    /** Still water: middles, radii and levels (its top block). The big ones lie on a river, the ponds alone. */
    public int lakes;
    public float[] lx = new float[1024], lz = new float[1024], lr = new float[1024];
    public short[] ll = new short[1024];
    private int[][] lakeAt;
    /** How a lake of the second make lies: the way it is long (unit), and how much longer than wide. */
    public float[] lc = new float[1024], ls = new float[1024], lo = new float[1024];
    /** While the rivers are laid: where each cell's water runs, once it has stopped running in zigzags. */
    private float[] bedX, bedZ;

    private final Atlas atlas;

    Rivers(Atlas atlas, Flow flow, float[] h, Rand rand) {
        this.atlas = atlas;
        start = atlas.make >= 2 ? SPRING : START;
        int n = Atlas.N;
        long salt = rand.next();
        // The level at each river cell: a little under the ground, never higher than upstream.
        float[] w = new float[n * n];
        Arrays.fill(w, Float.MAX_VALUE);
        int[] main = new int[n * n]; // the biggest branch into each cell
        Arrays.fill(main, -1);
        for (int c = flow.count - 1; c >= 0; c--) {
            int k = flow.order[c];
            if (flow.sum[k] < start || flow.to[k] == k) {
                continue;
            }
            float own = h[k] - 2.2f;
            double u = atlas.rough[k], steep = (h[k] - h[flow.to[k]]) / flow.far[k];
            Terrain here = atlas.regions[atlas.regionAt((k % n + .5) * Atlas.CELL, (k / n + .5) * Atlas.CELL)].terrain;
            // In steep country the water keeps its level as long as it can and then jumps.
            int hold = here == Terrain.CASCADES ? 9 : u > .12 || steep > 2.5 ? 7 : steep > 1.2 ? 4 : 1;
            if (hold > 1) {
                own = (float) (Math.floor((own - Atlas.SEA) / hold) * hold + Atlas.SEA + .3);
            }
            w[k] = Math.max((float) Atlas.SEA - 1, Math.min(w[k], own));
            int t = flow.to[k];
            w[t] = Math.min(w[t], w[k]);
            if (main[t] < 0 || flow.sum[k] > flow.sum[main[t]]) {
                main[t] = k;
            }
        }
        if (atlas.make >= 2) {
            bend(flow, main, salt);
        }
        lakes(flow, h, w, rand, salt);
        for (int c = flow.count - 1; c >= 0; c--) {
            int k = flow.order[c], t = flow.to[k];
            if (flow.sum[k] < start || t == k) {
                continue;
            }
            // From the middle of (this, next) round next to the middle of (next, its next).
            double x0 = px(k, salt), z0 = pz(k, salt), x1 = px(t, salt), z1 = pz(t, salt);
            boolean spring = main[k] < 0;
            double wk = width(flow.sum[k]), wt = Math.max(wk, width(flow.sum[t]));
            double mx = (x0 + x1) / 2, mz = (z0 + z1) / 2;
            if (spring) {
                run(x0, z0, x0, z0, mx, mz, 2.5, wk, w[k], w[k], rand);
            }
            int u = flow.to[t];
            boolean sea = u == t;
            double ex = sea ? x1 : (x1 + px(u, salt)) / 2, ez = sea ? z1 : (z1 + pz(u, salt)) / 2;
            float lt = sea ? (float) Atlas.SEA - 1 : w[t];
            run(mx, mz, x1, z1, ex, ez, wk, main[t] == k ? wt : wk, w[k], lt, rand);
        }
        square();
        bedX = bedZ = null;
    }

    /** From cell to cell water could only turn in corners of 45 degrees. Here it finds its curves, and wanders where the land is flat. */
    private void bend(Flow flow, int[] main, long salt) {
        int n = Atlas.N;
        float[] x = new float[n * n], z = new float[n * n], x2 = new float[n * n], z2 = new float[n * n];
        Noise2 a = new Noise2(salt + 1), b = new Noise2(salt + 2);
        for (int k = 0; k < x.length; k++) {
            x2[k] = x[k] = (float) px(k, salt);
            z2[k] = z[k] = (float) pz(k, salt);
        }
        for (int pass = 0; pass < 4; pass++) {
            for (int c = 0; c < flow.count; c++) {
                int k = flow.order[c], t = flow.to[k], m = main[k];
                if (m >= 0 && t != k) {
                    x2[k] = x[k] * .4f + (x[m] + x[t]) * .3f;
                    z2[k] = z[k] * .4f + (z[m] + z[t]) * .3f;
                }
            }
            float[] o = x;
            x = x2;
            x2 = o;
            o = z;
            z = z2;
            z2 = o;
        }
        for (int c = 0; c < flow.count; c++) {
            int k = flow.order[c];
            if (flow.sum[k] >= start && flow.to[k] != k) {
                double much = 17 * (1 - Math.min(1, atlas.rough[k] * 4)), px = x[k], pz = z[k];
                x[k] += (float) (much * a.fbm(px / 210, pz / 210, 2));
                z[k] += (float) (much * b.fbm(px / 210, pz / 210, 2));
            }
        }
        bedX = x;
        bedZ = z;
    }

    // ================================================================ lakes

    private static double lakeChance(Terrain t) {
        return switch (t) {
            case RAIN_LAKES -> .8;
            case RIVER_WOODS, RIVER_MEADOWS, CLOUD_MEADOWS -> .30;
            case IRON_SNOW, LEAF_FOREST, FROST_PINES, FAR_TAIGA, CASCADES -> .14;
            case GREAT_DUNES, SALT_FLATS, MESAS, WIND_ROCKS, RED_BADLANDS -> .01;
            default -> .07;
        };
    }

    private void lakes(Flow flow, float[] h, float[] w, Rand rand, long salt) {
        int n = Atlas.N;
        for (int c = 0; c < flow.count && lakes < 220; c++) {
            int k = flow.order[c];
            if (flow.sum[k] < start || flow.to[k] == k || atlas.shore[k] < .03 || atlas.rough[k] > .3 || w[k] < Atlas.SEA) {
                continue;
            }
            Terrain t = atlas.regions[atlas.regionAt((k % n + .5) * Atlas.CELL, (k / n + .5) * Atlas.CELL)].terrain;
            if (rand.unit() > lakeChance(t) * .12) {
                continue;
            }
            double r = t == Terrain.RAIN_LAKES ? rand.in(110, 330) : rand.in(60, 210) * (rand.chance(.12) ? 1.7 : 1);
            double x = px(k, salt), z = pz(k, salt);
            if (crowded(x, z, r, 420)) {
                continue;
            }
            // The outlet: where the river leaves the circle. The whole lake lies at its level.
            int out = k;
            while (flow.to[out] != out && Math.hypot(px(out, salt) - x, pz(out, salt) - z) < r * .8) {
                out = flow.to[out];
            }
            float level = w[out];
            if (level < Atlas.SEA || w[k] - level > 9) {
                continue;
            }
            int reach = (int) (r * 1.1 / Atlas.CELL) + 1, cx = k % n, cz = k / n;
            boolean flat = true;
            for (int j = -reach; j <= reach && flat; j++) {
                for (int i = -reach; i <= reach; i++) {
                    int q = Math.max(0, Math.min(n - 1, cz + j)) * n + Math.max(0, Math.min(n - 1, cx + i));
                    if (Math.hypot(i, j) <= reach && (h[q] < level - 7 || h[q] > level + 46 || atlas.shore[q] <= 0)) {
                        flat = false;
                        break;
                    }
                }
            }
            if (!flat) {
                continue;
            }
            for (int j = -reach; j <= reach; j++) {
                for (int i = -reach; i <= reach; i++) {
                    int q = (cz + j) * n + cx + i;
                    if (flow.sum[q] >= start && Math.hypot(px(q, salt) - x, pz(q, salt) - z) < r) {
                        w[q] = Math.min(w[q], level);
                    }
                }
            }
            lake(x, z, r, (int) Math.floor(level));
            int from = k;
            for (int i = 0; i < 4 && flow.to[from] != from; i++) {
                from = flow.to[from];
            }
            lie(px(from, salt) - x, pz(from, salt) - z, rand);
        }
        // Whatever runs out of a lowered stretch runs lower too.
        for (int c = flow.count - 1; c >= 0; c--) {
            int k = flow.order[c];
            if (flow.sum[k] >= start && flow.to[k] != k) {
                w[flow.to[k]] = Math.min(w[flow.to[k]], w[k]);
            }
        }
        // Ponds, on flat ground away from rivers.
        for (int i = 0; i < 6000 && lakes < 900; i++) {
            double x = rand.in(.05, .95) * Atlas.SIZE, z = rand.in(.05, .95) * Atlas.SIZE, r = rand.in(11, 34);
            int k = (int) (z / Atlas.CELL) * n + (int) (x / Atlas.CELL);
            if (atlas.shore[k] < .05 || atlas.rough[k] > .15) {
                continue;
            }
            Terrain t = atlas.regions[atlas.regionAt(x, z)].terrain;
            if (rand.unit() > lakeChance(t) * 3 || crowded(x, z, r, 160)) {
                continue;
            }
            double lo = 1e9, hi = -1e9;
            boolean wet = false;
            for (int j = -2; j <= 2; j++) {
                for (int q = -2; q <= 2; q++) {
                    float v = h[k + j * n + q];
                    lo = Math.min(lo, v);
                    hi = Math.max(hi, v);
                    wet |= flow.sum[k + j * n + q] >= start;
                }
            }
            if (!wet && hi - lo < 7 && lo > Atlas.SEA + 1) {
                lake(x, z, r, (int) Math.floor(h[k] - 1.6));
                lie(1, 0, rand);
            }
        }
        lakeAt = new int[(Atlas.SIZE / 512) * (Atlas.SIZE / 512)][];
        int g = Atlas.SIZE / 512;
        for (int j = 0; j < g; j++) {
            for (int i = 0; i < g; i++) {
                int[] found = new int[lakes];
                int m = 0;
                for (int q = 0; q < lakes; q++) {
                    double dx = Math.max(0, Math.max(i * 512 - lx[q], lx[q] - i * 512 - 512)), dz = Math.max(0, Math.max(j * 512 - lz[q], lz[q] - j * 512 - 512));
                    if (Math.hypot(dx, dz) < lr[q] * (atlas.make >= 2 ? 2 : 1.35) + 50) {
                        found[m++] = q;
                    }
                }
                lakeAt[j * g + i] = Arrays.copyOf(found, m);
            }
        }
    }

    private boolean crowded(double x, double z, double r, double gap) {
        for (int i = 0; i < lakes; i++) {
            if (Math.hypot(lx[i] - x, lz[i] - z) < lr[i] + r + gap) {
                return true;
            }
        }
        return false;
    }

    /** Lays the newest lake along its river. */
    private void lie(double dx, double dz, Rand rand) {
        if (atlas.make < 2) {
            return;
        }
        double turn = Math.atan2(dz, dx) + rand.in(-.5, .5) + (lr[lakes - 1] < 40 ? rand.in(0, 3) : 0);
        lc[lakes - 1] = (float) Math.cos(turn);
        ls[lakes - 1] = (float) Math.sin(turn);
        lo[lakes - 1] = (float) rand.in(1, 1.45);
    }

    private void lake(double x, double z, double r, int level) {
        lx[lakes] = (float) x;
        lz[lakes] = (float) z;
        lr[lakes] = (float) r;
        ll[lakes++] = (short) level;
    }

    /** The lakes that may reach (x, z). */
    public int[] lakesNear(double x, double z) {
        int g = Atlas.SIZE / 512;
        return lakeAt[Math.max(0, Math.min(g - 1, (int) (z / 512))) * g + Math.max(0, Math.min(g - 1, (int) (x / 512)))];
    }

    private double px(int k, long salt) {
        return bedX != null ? bedX[k] : (k % Atlas.N + .5 + .72 * (Rand.unit(Rand.hash(salt, k, 0, 1)) - .5)) * Atlas.CELL;
    }

    private double pz(int k, long salt) {
        return bedZ != null ? bedZ[k] : (k / Atlas.N + .5 + .72 * (Rand.unit(Rand.hash(salt, k, 0, 2)) - .5)) * Atlas.CELL;
    }

    double width(double water) {
        return Math.min(58, 3.5 + .13 * Math.sqrt(water - start * .7));
    }

    /** A curved run from (ax, az) to (cx, cz), pulled toward (bx, bz), while the level goes from {@code from} to {@code to}. */
    private void run(double ax, double az, double bx, double bz, double cx, double cz, double w0, double w1, float from, float to, Rand rand) {
        int hi = (int) Math.floor(from), lo = Math.min(hi, (int) Math.floor(to)), drop = hi - lo;
        double[] cut = new double[drop > 3 ? 1 : drop];
        for (int i = 0; i < cut.length; i++) {
            cut[i] = drop > 3 ? .5 : (i + .5) / drop;
        }
        int pieces = 5, next = 0;
        double t = 0, x = ax, z = az;
        int level = hi, fell = 0;
        while (t < 1) {
            double e = (Math.floor(t * pieces + 1e-6) + 1) / pieces;
            boolean step = next < cut.length && cut[next] <= e + 1e-9;
            if (step) {
                e = cut[next];
            }
            e = Math.min(1, e);
            double u = 1 - e, nx = u * u * ax + 2 * u * e * bx + e * e * cx, nz = u * u * az + 2 * u * e * bz + e * e * cz;
            if (e > t) {
                add(x, z, nx, nz, w0 + (w1 - w0) * t, w0 + (w1 - w0) * e, level, fell);
                fell = 0;
            }
            x = nx;
            z = nz;
            t = e;
            if (step) {
                int d = drop > 3 ? drop : 1;
                level -= d;
                fell = d;
                next++;
            }
            if (t >= 1 - 1e-9) {
                break;
            }
        }
    }

    private void add(double x0, double z0, double x1, double z1, double w0, double w1, int l, int f) {
        if (count == ax.length) {
            int s = count * 2;
            ax = Arrays.copyOf(ax, s);
            az = Arrays.copyOf(az, s);
            bx = Arrays.copyOf(bx, s);
            bz = Arrays.copyOf(bz, s);
            wa = Arrays.copyOf(wa, s);
            wb = Arrays.copyOf(wb, s);
            level = Arrays.copyOf(level, s);
            fall = Arrays.copyOf(fall, s);
        }
        ax[count] = (float) x0;
        az[count] = (float) z0;
        bx[count] = (float) x1;
        bz[count] = (float) z1;
        wa[count] = (float) w0;
        wb[count] = (float) w1;
        level[count] = (short) l;
        fall[count++] = (short) f;
    }

    /** Lists the pieces near each square of 64 blocks. */
    private void square() {
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < count; i++) {
                double r = REACH + Math.max(wa[i], wb[i]) / 2;
                int x0 = sq(Math.min(ax[i], bx[i]) - r), x1 = sq(Math.max(ax[i], bx[i]) + r), z0 = sq(Math.min(az[i], bz[i]) - r), z1 = sq(Math.max(az[i], bz[i]) + r);
                for (int z = z0; z <= z1; z++) {
                    for (int x = x0; x <= x1; x++) {
                        if (pass == 0) {
                            first[z * G + x + 1]++;
                        } else {
                            list[first[z * G + x]++] = i;
                        }
                    }
                }
            }
            if (pass == 0) {
                for (int i = 0; i < G * G; i++) {
                    first[i + 1] += first[i];
                }
                list = new int[first[G * G]];
            } else {
                System.arraycopy(first, 0, first, 1, G * G);
                first[0] = 0;
            }
        }
    }

    private static int sq(double v) {
        return Math.max(0, Math.min(G - 1, (int) Math.floor(v / 64)));
    }

    /** What the nearest river is to a spot. */
    public static final class Near {
        public int piece;
        /** Blocks from the water's edge (negative: in it), half the width there, and how far along the piece. */
        public double off, half, t;
    }

    /** The nearest river to (x, z), or false when none is within reach. */
    public boolean near(double x, double z, Near out) {
        out.piece = -1;
        double best = REACH;
        int c = sq(z) * G + sq(x);
        for (int i = first[c]; i < first[c + 1]; i++) {
            int p = list[i];
            double dx = bx[p] - ax[p], dz = bz[p] - az[p], len = dx * dx + dz * dz;
            double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax[p]) * dx + (z - az[p]) * dz) / len));
            double ex = x - ax[p] - t * dx, ez = z - az[p] - t * dz, half = (wa[p] + (wb[p] - wa[p]) * t) / 2;
            double off = Math.sqrt(ex * ex + ez * ez) - half;
            if (off < best) {
                best = off;
                out.piece = p;
                out.off = off;
                out.half = half;
                out.t = t;
            }
        }
        return out.piece >= 0;
    }
}
