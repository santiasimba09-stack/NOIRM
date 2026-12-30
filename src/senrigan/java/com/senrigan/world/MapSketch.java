package com.senrigan.world;

import com.noirm.world.lands.LandKind;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;
import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Planner;
import com.senrigan.atlas.Rand;
import com.senrigan.atlas.Terrain;

import java.util.stream.IntStream;

/**
 * The world drawn by hand on paper, for the Create World screen: height lines, washes of colour, waters, borders, roads, and small
 * drawings for forests, mountains, dunes, towns and the great villages. What nobody should know yet (the wonders) is not on it.
 */
public final class MapSketch {
    public static final int SIZE = 1024;
    private static final double STEP = Atlas.SIZE / (double) SIZE;
    private static final int PAPER = 0xEBDDB9, INK = 0x3B2A1B, WATER = 0xAFC0BC, DEEP = 0x8FA8AA, WATER_INK = 0x3F6272, SEAL = 0xA8281C;

    private final float[] r = new float[SIZE * SIZE], g = new float[SIZE * SIZE], b = new float[SIZE * SIZE];
    private final float[] high = new float[SIZE * SIZE];
    private final boolean[] wet = new boolean[SIZE * SIZE];
    private final Terrain[] kind = new Terrain[SIZE * SIZE];
    private final short[] land = new short[SIZE * SIZE];
    private final Tile tile;

    /** The finished picture, with which land and region each pixel is (-1: the sea) and where the names go. */
    public record Picture(int[] pixels, short[] lands, short[] regions, java.util.List<Label> labels, Tile tile) {}

    /** A land's name (peak -1), or a peak's (its number); pixels. */
    public record Label(int land, int peak, float x, float y, float room) {}

    private final short[] region = new short[SIZE * SIZE];

    private MapSketch(Tile tile) {
        this.tile = tile;
    }

    /** {@link #SIZE} squared pixels, red green blue. */
    public static Picture draw(Tile tile) {
        MapSketch m = new MapSketch(tile);
        m.survey();
        m.sizes();
        m.wash();
        m.lines();
        m.rivers();
        m.roads();
        m.signs();
        m.waves();
        m.places();
        int[] out = new int[SIZE * SIZE];
        for (int i = 0; i < out.length; i++) {
            out[i] = part(m.r[i]) << 16 | part(m.g[i]) << 8 | part(m.b[i]);
        }
        for (int i = 0; i < out.length; i++) {
            if (m.wet[i] && m.off[i] > 4) {
                m.land[i] = m.region[i] = -1;
            }
        }
        return new Picture(out, m.land, m.region, m.labels(), tile);
    }

    /** Lands are named near their middle, clear of the villages; the highest mountains get their own names. */
    private java.util.List<Label> labels() {
        java.util.List<Label> out = new java.util.ArrayList<>();
        int lands = tile.atlas.lands;
        double[] x = new double[lands], y = new double[lands], n = new double[lands];
        for (int k = 0; k < land.length; k += 3) {
            int l = land[k];
            if (l >= 0 && !wet[k]) {
                x[l] += k % SIZE;
                y[l] += k / SIZE;
                n[l]++;
            }
        }
        for (int l = 0; l < lands; l++) {
            if (n[l] < 60) {
                continue;
            }
            double cx = x[l] / n[l], cy = y[l] / n[l], best = 1e9, bx = cx, by = cy;
            for (int j = 24; j < SIZE - 24; j += 6) {
                for (int i = 40; i < SIZE - 40; i += 6) {
                    if (land[j * SIZE + i] != l) {
                        continue;
                    }
                    double d = Math.hypot(i - cx, (j - cy) * 1.4);
                    for (int q = -30; q <= 30; q += 10) { // room to the left and right
                        d += land[j * SIZE + i + q] == l ? 0 : 14;
                    }
                    for (Settlement s : tile.plan.capitals) {
                        if (s != null) {
                            double dx = Math.abs((s.x() - tile.ox) / STEP - i), dy = Math.abs((s.z() - tile.oz) / STEP - j);
                            d += dx < 70 && dy < 28 ? 400 : 0;
                        }
                    }
                    for (Label o : out) {
                        d += Math.abs(o.x - i) < 110 && Math.abs(o.y - j) < 26 ? 300 : 0;
                    }
                    if (d < best) {
                        best = d;
                        bx = i;
                        by = j;
                    }
                }
            }
            out.add(new Label(l, -1, (float) bx, (float) by, (float) Math.sqrt(n[l] * 3)));
        }
        for (int p = 0; p < 6; p++) {
            int top = -1;
            float up = 215;
            for (int k = 0; k < high.length; k++) {
                if (high[k] > up && k / SIZE > 12) {
                    boolean free = true;
                    for (Label o : out) {
                        free &= o.peak < 0 ? Math.abs(o.x - k % SIZE) > 60 || Math.abs(o.y - k / SIZE) > 16 : Math.hypot(o.x - k % SIZE, o.y - k / SIZE) > 105;
                    }
                    if (free) {
                        top = k;
                        up = high[k];
                    }
                }
            }
            if (top < 0) {
                break;
            }
            out.add(new Label(land[top], p, top % SIZE, top / SIZE, up));
        }
        return out;
    }

    private static int part(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    // ---------------------------------------------------------------- the ground

    private void survey() {
        IntStream.range(0, SIZE).parallel().forEach(j -> {
            Ground.Spot s = new Ground.Spot();
            for (int i = 0; i < SIZE; i++) {
                int k = j * SIZE + i;
                tile.ground.at((i + .5) * STEP, (j + .5) * STEP, s);
                high[k] = (float) s.h;
                wet[k] = s.h < Atlas.SEA - .5 || (s.flags & Ground.LAKE) != 0 && s.water != Ground.DRY && s.water > s.h;
                kind[k] = tile.atlas.regions[s.own.region].terrain;
                region[k] = (short) s.own.region;
                land[k] = (short) tile.atlas.regions[s.own.region].land;
            }
        });
    }

    /** Ponds and rocks too small for the pen: a touch of colour is enough. */
    private final boolean[] tiny = new boolean[SIZE * SIZE];
    /** Pixels to the nearest shore, over water. */
    private final float[] off = new float[SIZE * SIZE];

    private void sizes() {
        boolean[] seen = new boolean[SIZE * SIZE];
        int[] list = new int[SIZE * SIZE];
        for (int start = 0; start < list.length; start++) {
            if (seen[start]) {
                continue;
            }
            int n = 1;
            list[0] = start;
            seen[start] = true;
            for (int q = 0; q < n; q++) {
                int k = list[q], x = k % SIZE;
                for (int d = 0; d < 4; d++) {
                    int o = d == 0 ? k + 1 : d == 1 ? k - 1 : d == 2 ? k + SIZE : k - SIZE;
                    if (o >= 0 && o < seen.length && !(d == 0 && x == SIZE - 1) && !(d == 1 && x == 0) && !seen[o] && wet[o] == wet[k]) {
                        seen[o] = true;
                        list[n++] = o;
                    }
                }
            }
            if (n < 26) {
                for (int q = 0; q < n; q++) {
                    tiny[list[q]] = true;
                }
            }
        }
        for (int k = 0; k < off.length; k++) {
            off[k] = wet[k] || tiny[k] ? 999 : 0;
        }
        for (int j = 1; j < SIZE - 1; j++) {
            for (int i = 1; i < SIZE - 1; i++) {
                int k = j * SIZE + i;
                off[k] = Math.min(off[k], Math.min(Math.min(off[k - 1], off[k - SIZE]) + 1, Math.min(off[k - SIZE - 1], off[k - SIZE + 1]) + 1.414f));
            }
        }
        for (int j = SIZE - 2; j > 0; j--) {
            for (int i = SIZE - 2; i > 0; i--) {
                int k = j * SIZE + i;
                off[k] = Math.min(off[k], Math.min(Math.min(off[k + 1], off[k + SIZE]) + 1, Math.min(off[k + SIZE + 1], off[k + SIZE - 1]) + 1.414f));
            }
        }
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private void over(int k, int colour, float a) {
        r[k] = mix(r[k], colour >> 16 & 255, a);
        g[k] = mix(g[k], colour >> 8 & 255, a);
        b[k] = mix(b[k], colour & 255, a);
    }

    /** Paper with its grain, then colour laid on wet: the country's own, warmer and paler the higher it lies. */
    private void wash() {
        IntStream.range(0, SIZE).parallel().forEach(j -> {
            for (int i = 0; i < SIZE; i++) {
                int k = j * SIZE + i;
                float grain = (float) (Rand.unit(Rand.hash(7, i, j, 1)) - .5) * 7 + (float) (Rand.unit(Rand.hash(7, i >> 2, j >> 1, 2)) - .5) * 5;
                r[k] = (PAPER >> 16) + grain;
                g[k] = (PAPER >> 8 & 255) + grain;
                b[k] = (PAPER & 255) + grain;
                if (wet[k]) {
                    float d = Math.min(off[k], 90);
                    over(k, WATER, tiny[k] ? .5f : .6f);
                    over(k, DEEP, d < 1 ? 0 : (d / 90) * .75f + (float) Math.sin(i * .021 + Math.sin(j * .017) * 2) * .05f);
                    over(k, 0x6F8C92, Math.max(0, .34f - d * .03f) * (tiny[k] ? 0 : 1));
                } else {
                    over(k, kind[k].colour, .42f);
                    float up = Math.max(0, Math.min(1, (high[k] - 90) / 200));
                    over(k, 0xB98C5C, up * .35f);
                    over(k, 0xFBF7EC, Math.max(0, Math.min(.8f, (high[k] - 235) / 90)));
                    int e = i + 2 < SIZE ? k + 2 : k, s = j + 2 < SIZE ? k + 2 * SIZE : k;
                    float light = (high[e] + high[s] - 2 * high[k]) / 46;
                    over(k, light > 0 ? INK : 0xFFFAEA, Math.min(.38f, Math.abs(light)));
                }
            }
        });
    }

    /** Coasts, height lines every 20 blocks (every fifth one strong), waves along the shores, borders in dashes. */
    private void lines() {
        for (int j = 0; j < SIZE - 1; j++) {
            for (int i = 0; i < SIZE - 1; i++) {
                int k = j * SIZE + i, e = k + 1, s = k + SIZE;
                if (wet[k] != wet[e] || wet[k] != wet[s]) {
                    boolean small = tiny[k] || wet[k] != wet[e] && tiny[e] || wet[k] != wet[s] && tiny[s];
                    boolean lakes = kind[k] == Terrain.RAIN_LAKES || kind[k] == Terrain.TIDE_MARSH;
                    over(k, small || lakes ? WATER_INK : INK, small ? .28f : lakes ? .5f : .9f);
                    continue;
                }
                if (wet[k]) {
                    for (int n = 0; n < 4; n++) {
                        float at = 3.2f + n * 3.1f + n * n * .7f;
                        if (((off[k] < at) != (off[e] < at) || (off[k] < at) != (off[s] < at)) && Rand.unit(Rand.hash(3, i / 5, j / 5, n)) > .12 + n * .14) {
                            over(k, WATER_INK, .5f - n * .1f);
                        }
                    }
                    continue;
                }
                int h = (int) Math.floor(high[k] / 20), he = (int) Math.floor(high[e] / 20), hs = (int) Math.floor(high[s] / 20);
                if (h != he || h != hs) {
                    int top = Math.max(h, Math.max(he, hs));
                    over(k, 0x7A5432, top % 5 == 0 ? .62f : .26f);
                }
                if (land[k] != land[e] && !wet[e] || land[k] != land[s] && !wet[s]) {
                    if ((i + j) % 14 < 9) {
                        blot(i, j, .9, SEAL, .55f);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- pens

    /** A round touch of the brush with a soft edge. */
    private void blot(double x, double y, double radius, int colour, float a) {
        for (int j = (int) Math.floor(y - radius - 1); j <= y + radius + 1; j++) {
            for (int i = (int) Math.floor(x - radius - 1); i <= x + radius + 1; i++) {
                if (i >= 0 && j >= 0 && i < SIZE && j < SIZE) {
                    double d = Math.hypot(i + .5 - x, j + .5 - y);
                    float c = (float) Math.max(0, Math.min(1, radius + .5 - d)) * a;
                    if (c > 0) {
                        over(j * SIZE + i, colour, c);
                    }
                }
            }
        }
    }

    private void line(double x0, double y0, double x1, double y1, double w0, double w1, int colour, float a) {
        int lowX = (int) Math.floor(Math.min(x0, x1) - Math.max(w0, w1) - 1), highX = (int) Math.ceil(Math.max(x0, x1) + Math.max(w0, w1) + 1);
        int lowY = (int) Math.floor(Math.min(y0, y1) - Math.max(w0, w1) - 1), highY = (int) Math.ceil(Math.max(y0, y1) + Math.max(w0, w1) + 1);
        double dx = x1 - x0, dy = y1 - y0, len = dx * dx + dy * dy;
        for (int j = Math.max(0, lowY); j <= Math.min(SIZE - 1, highY); j++) {
            for (int i = Math.max(0, lowX); i <= Math.min(SIZE - 1, highX); i++) {
                double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((i + .5 - x0) * dx + (j + .5 - y0) * dy) / len));
                double d = Math.hypot(i + .5 - x0 - dx * t, j + .5 - y0 - dy * t), w = (w0 + (w1 - w0) * t) / 2;
                float c = (float) Math.max(0, Math.min(1, w + .5 - d)) * a;
                if (c > 0) {
                    over(j * SIZE + i, colour, c);
                }
            }
        }
    }

    private void fill(double x0, double y0, double x1, double y1, int colour, float a) {
        for (int j = Math.max(0, (int) Math.round(y0)); j < Math.min(SIZE, Math.round(y1)); j++) {
            for (int i = Math.max(0, (int) Math.round(x0)); i < Math.min(SIZE, Math.round(x1)); i++) {
                over(j * SIZE + i, colour, a);
            }
        }
    }

    // ---------------------------------------------------------------- waters and roads

    private void rivers() {
        var v = tile.atlas.rivers;
        for (int i = 0; i < v.count; i++) {
            double wide = Math.max(1.1, Math.min(3.4, (v.wa[i] + v.wb[i]) / STEP * .8));
            line(v.ax[i] / STEP, v.az[i] / STEP, v.bx[i] / STEP, v.bz[i] / STEP, wide + .8, wide + .8, WATER_INK, .55f);
        }
        for (int i = 0; i < v.count; i++) {
            double wide = Math.max(.5, Math.min(2.6, (v.wa[i] + v.wb[i]) / STEP * .8 - .4));
            line(v.ax[i] / STEP, v.az[i] / STEP, v.bx[i] / STEP, v.bz[i] / STEP, wide, wide, WATER, .7f);
        }
    }

    private void roads() {
        for (Planner.Way w : tile.plan.ways) {
            double run = 0;
            for (int i = 0; i + 1 < w.xs.length; i++) {
                double x0 = (w.xs[i] - tile.ox) / STEP, y0 = (w.zs[i] - tile.oz) / STEP, x1 = (w.xs[i + 1] - tile.ox) / STEP, y1 = (w.zs[i + 1] - tile.oz) / STEP;
                double len = Math.hypot(x1 - x0, y1 - y0);
                for (double d = 0; d < len; d += .5, run += .5) {
                    if (run % 5 < 3) {
                        blot(x0 + (x1 - x0) * d / len, y0 + (y1 - y0) * d / len, .45, 0x6B3F24, .30f);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- drawings

    /** Trees, peaks, dunes, reeds: one small drawing every so often, back to front. */
    private void signs() {
        for (int j = 8; j < SIZE - 8; j += 7) {
            for (int i = 8; i < SIZE - 8; i += 9) {
                long h = Rand.hash(tile.atlas.seed, i, j, 91);
                double x = i + (Rand.unit(h) - .5) * 7, y = j + (Rand.unit(Rand.mix(h)) - .5) * 5, roll = Rand.unit(Rand.mix(h + 5));
                int k = (int) y * SIZE + (int) x;
                if (wet[k] || wet[k + 5] || wet[k - 5] || near(x, y)) {
                    continue;
                }
                double up = high[k] - low(x, y, 7);
                if (high[k] > 165 && up > 26 && roll < .55) {
                    peak(x, y, Math.min(9, 4 + (high[k] - 150) / 26));
                    continue;
                }
                switch (kind[k]) {
                    case ELDER_FOREST -> tree(x, y, roll < .85 ? 3.4 : 0, 0x2C4F2E);
                    case LEAF_FOREST, RIVER_WOODS, FAR_JUNGLE -> tree(x, y, roll < .42 ? 2.1 : 0, 0x4A6B34);
                    case MAPLE_HILLS -> tree(x, y, roll < .36 ? 2.1 : 0, 0x9A4A28);
                    case FROST_PINES, PINE_STACKS, FAR_TAIGA -> pine(x, y, roll < .36 ? 4.6 : 0);
                    case GREAT_DUNES -> dune(x, y, roll < .34 ? 4.5 : 0);
                    case TIDE_MARSH, RAIN_LAKES -> reeds(x, y, roll < .22);
                    case MESAS, RED_BADLANDS -> mesa(x, y, roll < .14 ? 4 : 0);
                    case GRASS_SEA, HIGH_GRASS, GREEN_PLAINS -> reeds(x, y, roll < .06);
                    default -> { }
                }
            }
        }
    }

    /** Small brush waves on the open sea. */
    private void waves() {
        for (int j = 20; j < SIZE - 20; j += 34) {
            for (int i = 20; i < SIZE - 20; i += 46) {
                long h = Rand.hash(tile.atlas.seed, i, j, 92);
                double x = i + (Rand.unit(h) - .5) * 40, y = j + (Rand.unit(Rand.mix(h)) - .5) * 28;
                int k = Math.max(0, Math.min(SIZE - 1, (int) y)) * SIZE + Math.max(0, Math.min(SIZE - 1, (int) x));
                if (off[k] < 24 || Rand.unit(Rand.mix(h + 9)) < .45) {
                    continue;
                }
                for (int n = 0; n < 2; n++) {
                    double cx = x + n * 7, cy = y + n * 2.6;
                    line(cx - 5, cy + 1, cx - 2, cy - 1.4, .5, 1.1, WATER_INK, .55f);
                    line(cx - 2, cy - 1.4, cx + 1, cy + 1, 1.1, .9, WATER_INK, .55f);
                    line(cx + 1, cy + 1, cx + 4.5, cy - .6, .9, .4, WATER_INK, .5f);
                }
            }
        }
    }

    private double low(double x, double y, int r) {
        double low = 999;
        for (int q = 0; q < 8; q++) {
            int i = (int) (x + Math.cos(q * Math.PI / 4) * r), j = (int) (y + Math.sin(q * Math.PI / 4) * r);
            low = Math.min(low, high[Math.max(0, Math.min(SIZE - 1, j)) * SIZE + Math.max(0, Math.min(SIZE - 1, i))]);
        }
        return low;
    }

    /** Room is left round the villages' drawings. */
    private boolean near(double x, double y) {
        for (Settlement s : tile.plan.places) {
            double d = Math.hypot((s.x() - tile.ox) / STEP - x, (s.z() - tile.oz) / STEP - y);
            if (d < (s.role() == SettlementRole.CAPITAL ? 21 : s.role() == SettlementRole.TOWN ? 9 : 0)) {
                return true;
            }
        }
        return false;
    }

    private void tree(double x, double y, double s, int colour) {
        if (s > 0) {
            line(x, y, x, y + s * 1.3, 1, 1, INK, .8f);
            blot(x, y - s * .4, s + .7, INK, .75f);
            blot(x, y - s * .4, s - .1, colour, .95f);
            blot(x - s * .35, y - s * .8, s * .42, 0xDCD9A0, .35f);
        }
    }

    private void pine(double x, double y, double s) {
        if (s > 0) {
            line(x, y - s, x, y + 1.5, .8, 1, INK, .8f);
            line(x, y - s, x, y, .6, s * 1.05, 0x3E5B4A, .9f);
            line(x, y - s, x - s * .5, y, .8, .8, INK, .7f);
            line(x, y - s, x + s * .5, y, .8, .8, INK, .7f);
        }
    }

    private void peak(double x, double y, double s) {
        line(x, y - s, x - s * .8, y + s * .3, .8, 1.3, INK, .8f);
        line(x, y - s, x + s * .8, y + s * .3, 1.1, 1.5, INK, .85f);
        for (int i = 1; i < 5; i++) {
            double t = i / 5.0;
            line(x + s * .8 * t, y - s + s * 1.3 * t, x + s * (.8 * t - .32), y - s + s * (1.3 * t + .28), .9, .4, INK, .55f);
        }
    }

    private void dune(double x, double y, double s) {
        if (s > 0) {
            line(x - s, y + 1, x - s * .2, y - s * .35, .5, 1, 0x8A5B2C, .7f);
            line(x - s * .2, y - s * .35, x + s, y + 1, 1, .5, 0x8A5B2C, .7f);
        }
    }

    private void mesa(double x, double y, double s) {
        if (s > 0) {
            line(x - s, y + 2, x - s * .7, y - s * .6, 1, 1, INK, .7f);
            line(x - s * .7, y - s * .6, x + s * .7, y - s * .6, 1.2, 1.2, INK, .75f);
            line(x + s * .7, y - s * .6, x + s, y + 2, 1, 1.3, INK, .75f);
        }
    }

    private void reeds(double x, double y, boolean here) {
        if (here) {
            line(x - 1.6, y - 2, x - .6, y + 1, .7, .7, 0x4F5B2C, .7f);
            line(x, y - 3, x, y + 1, .7, .7, 0x4F5B2C, .7f);
            line(x + 1.7, y - 2, x + .6, y + 1, .7, .7, 0x4F5B2C, .7f);
        }
    }

    /** A gate for the towns; for each great village its own small drawing. */
    private void places() {
        for (Settlement s : tile.plan.places) {
            double x = (s.x() - tile.ox) / STEP, y = (s.z() - tile.oz) / STEP;
            if (s.role() == SettlementRole.TOWN) {
                house(x, y + 1, 3.2, 0x8C4A2A);
            }
        }
        for (Settlement s : tile.plan.capitals) {
            if (s == null) {
                continue;
            }
            double x = (s.x() - tile.ox) / STEP, y = (s.z() - tile.oz) / STEP;
            LandKind k = s.kind();
            blot(x, y, 18, PAPER, .72f);
            for (int q = 0; q < 40; q++) { // the wall round it
                double a = q * Math.PI / 20;
                line(x + Math.cos(a) * 16.5, y + Math.sin(a) * 12.5, x + Math.cos(a + Math.PI / 20) * 16.5, y + Math.sin(a + Math.PI / 20) * 12.5, 1.7, 1.7, INK, .9f);
            }
            switch (k) {
                case FIRE -> { // under a carved cliff
                    line(x - 11, y - 3, x - 8, y - 12, 1.4, 1.4, INK, .9f);
                    line(x - 8, y - 12, x + 8, y - 12, 1.4, 1.4, INK, .9f);
                    line(x + 8, y - 12, x + 11, y - 3, 1.4, 1.4, INK, .9f);
                    for (int i = 0; i < 4; i++) {
                        blot(x - 5.7 + i * 3.8, y - 8, 1.3, INK, .8f);
                    }
                    house(x - 5, y + 4, 4, SEAL);
                    house(x + 5, y + 5, 3.4, SEAL);
                }
                case WIND -> { // round houses
                    for (int i = -1; i <= 1; i++) {
                        double w = i == 0 ? 5 : 3.4, cx = x + i * 7.4, cy = y + (i == 0 ? 0 : 3);
                        blot(cx, cy, w + .8, INK, .95f);
                        blot(cx, cy, w - .4, 0xDDB878, 1);
                        fill(cx - w - 1, cy + w * .55, cx + w + 1, cy + w + 2, PAPER, .95f);
                        line(cx - w, cy + w * .55, cx + w, cy + w * .55, 1.2, 1.2, INK, .9f);
                    }
                }
                case WATER -> { // tall houses in the mist
                    for (int i = 0; i < 4; i++) {
                        double cx = x - 8.5 + i * 5.7, top = y - 8 + (i % 2) * 4;
                        fill(cx - 1.8, top, cx + 1.8, y + 5, 0x5C7F86, .9f);
                        line(cx - 2.2, y + 5, cx - 2.2, top, 1, 1, INK, .85f);
                        line(cx + 2.2, y + 5, cx + 2.2, top, 1, 1, INK, .85f);
                        line(cx - 2.2, top, cx + 2.2, top, 1.4, 1.4, INK, .9f);
                    }
                    for (int i = 0; i < 3; i++) {
                        line(x - 12 + i * 2, y + 2 + i * 2.6, x + 11 - i * 2, y + 2 + i * 2.6, 1.5, 1.5, PAPER, .85f);
                    }
                }
                case LIGHTNING -> { // on the peaks, over clouds
                    peak(x - 5, y, 10);
                    peak(x + 5, y + 1, 8);
                    house(x - 5, y - 9, 2.6, SEAL);
                    for (int i = 0; i < 5; i++) {
                        blot(x - 9 + i * 4.5, y + 6 + i % 2, 3, INK, .7f);
                    }
                    for (int i = 0; i < 5; i++) {
                        blot(x - 9 + i * 4.5, y + 6.4 + i % 2, 2.4, 0xF7F2E2, 1);
                    }
                }
                default -> { // between rock towers
                    for (int i = 0; i < 3; i++) {
                        double cx = x - 8 + i * 8, top = y - (i == 1 ? 12 : 7);
                        line(cx, top, cx, y + 5, 3.4, 6.4, INK, .95f);
                        line(cx, top + 1.2, cx, y + 4, 1.9, 4.6, 0xA9886A, 1);
                    }
                    house(x - 4, y + 6, 2.6, SEAL);
                    house(x + 4, y + 6, 2.6, SEAL);
                }
            }
        }
    }

    private void house(double x, double y, double s, int roof) {
        fill(x - s * .7, y - s * .2, x + s * .7, y + s * .8, 0xF3E7C8, 1);
        line(x - s * .7, y - s * .2, x - s * .7, y + s * .8, .9, .9, INK, .85f);
        line(x + s * .7, y - s * .2, x + s * .7, y + s * .8, .9, .9, INK, .85f);
        line(x - s * .7, y + s * .8, x + s * .7, y + s * .8, .9, .9, INK, .85f);
        line(x, y - s * 1.1, x - s * 1.25, y - s * .1, 1.7, 1.5, roof, 1);
        line(x, y - s * 1.1, x + s * 1.25, y - s * .1, 1.7, 1.5, roof, 1);
        line(x - s, y - s * .35, x + s, y - s * .35, 1.5, 1.5, roof, 1);
    }
}
