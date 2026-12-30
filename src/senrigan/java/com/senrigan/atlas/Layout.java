package com.senrigan.atlas;

import com.noirm.world.lands.LandKind;

import java.util.ArrayList;
import java.util.List;

/**
 * The first rough idea of one tile of the world, before any detail: where the ground lies, which straits cut it, where
 * the mountain ranges run and where each land has its heart. Positions run from 0 to 1 over the tile's middle 30 km.
 *
 * <p>The tile in the middle of the world is the known world: the five great lands in shuffled places and the eleven
 * small ones between and around them, either as continents parted by straits or round an inner sea. Every other tile is
 * a place nobody has mapped: one to four pieces of land of any shape, or only islands.
 */
final class Layout {
    /** A piece of ground: its middle and its two radii. */
    record Blob(double x, double y, double rx, double ry) {}

    /** A strait (or an inner sea) cut along a line. */
    record Cut(double ax, double ay, double bx, double by, double w) {}

    /** A handful of islands scattered round a point. */
    record Isles(double x, double y, int n, double spread, double size) {}

    /** The heart of a land; {@code pull} is how far it reaches compared with its neighbours. */
    record Heart(LandKind kind, double x, double y, double pull) {}

    /** A mountain range: its width, its line, and how high it means to be (1 = high). */
    record Range(double w, double high, double[] xs, double[] ys) {}

    final List<Blob> blobs = new ArrayList<>();
    final List<Cut> cuts = new ArrayList<>();
    final List<Isles> isles = new ArrayList<>();
    final List<Heart> hearts = new ArrayList<>();
    final List<Range> ranges = new ArrayList<>();
    /** How the known world was rolled ('B' continents, 'C' inner sea), or 'U' for an unmapped tile. */
    char shape;

    private static final double SHRINK = 0.93;

    static Layout known(Rand r) {
        Layout l = new Layout();
        l.shape = r.chance(0.5) ? 'B' : 'C';
        Turn t = new Turn(r);
        // The places of the five great lands: west coast, north-west, north-east, offshore east, heart.
        double[][] great, small, isle;
        if (l.shape == 'B') {
            l.blob(t, .52, .55, .24, .27);
            l.blob(t, .23, .74, .20, .17);
            l.blob(t, .26, .28, .22, .20);
            l.blob(t, .78, .19, .17, .14);
            l.blob(t, .47, .24, .14, .10);
            l.blob(t, .88, .60, .13, .15);
            l.cut(t, .43, .52, .36, .95, .030);
            l.cut(t, .47, .46, .43, .55, .028);
            l.cut(t, .60, .02, .60, .27, .035);
            l.cut(t, .63, .32, .99, .38, .025);
            l.cut(t, .74, .42, .73, .80, .030);
            l.isle(t, .76, .78, 6, .025, .024);
            l.isle(t, .73, .60, 4, .020, .022);
            l.isle(t, .38, .90, 6, .050, .022);
            l.isle(t, .08, .52, 6, .040, .024);
            l.isle(t, .93, .38, 5, .030, .022);
            great = new double[][] {{.54, .56, 1.25}, {.23, .73, 1.25}, {.27, .27, 1.2}, {.78, .19, 1.1}, {.88, .60, 1.1}};
            small = new double[][] {{.36, .52, .62}, {.40, .40, .6}, {.45, .32, .6}, {.52, .19, .72}, {.60, .35, .62}, {.42, .68, .55}, {.69, .40, .55},
                    {.72, .28, .55}, {.60, .77, .5}};
            isle = new double[][] {{.735, .60, .3}, {.76, .79, .45}};
        } else {
            l.blob(t, .58, .64, .22, .19);
            l.blob(t, .24, .74, .21, .17);
            l.blob(t, .25, .30, .21, .24);
            l.blob(t, .76, .20, .18, .15);
            l.blob(t, .50, .20, .20, .10);
            l.blob(t, .67, .42, .12, .16);
            l.blob(t, .36, .70, .16, .10);
            l.blob(t, .90, .58, .11, .14);
            l.cut(t, .46, .44, .50, .50, .085);
            l.cut(t, .10, .52, .36, .50, .012);
            l.cut(t, .79, .38, .78, .78, .030);
            l.isle(t, .76, .82, 6, .022, .024);
            l.isle(t, .78, .58, 3, .015, .022);
            l.isle(t, .47, .47, 7, .045, .024);
            l.isle(t, .08, .55, 5, .030, .022);
            great = new double[][] {{.58, .65, 1.25}, {.24, .74, 1.25}, {.25, .29, 1.2}, {.77, .20, 1.1}, {.90, .58, 1.1}};
            small = new double[][] {{.33, .50, .6}, {.36, .38, .6}, {.45, .26, .6}, {.54, .18, .72}, {.64, .33, .6}, {.41, .73, .55}, {.71, .42, .5},
                    {.72, .29, .55}, {.66, .80, .5}};
            isle = new double[][] {{.785, .58, .3}, {.76, .82, .45}};
        }
        LandKind[] g = LandKind.GREAT.clone();
        r.shuffle(g);
        LandKind[] s = place(r, g, great, small);
        for (int i = 0; i < 5; i++) {
            l.heart(t, g[i], great[i], r, .02);
        }
        for (int i = 0; i < s.length; i++) {
            l.heart(t, s[i], small[i], r, .015);
        }
        boolean flip = r.chance(0.5);
        l.heart(t, flip ? LandKind.WHIRLPOOL : LandKind.WAVES, isle[0], r, .005);
        l.heart(t, flip ? LandKind.WAVES : LandKind.WHIRLPOOL, isle[1], r, .005);
        // Four or five ranges. The Lightning's is the great one, wherever the Lightning lies.
        double[][][] lines = l.shape == 'B'
                ? new double[][][] {{{.33, .40}, {.36, .30}, {.47, .22}}, {{.14, .40}, {.20, .31}, {.21, .19}}, {{.55, .44}, {.60, .50}, {.61, .57}}, {{.17, .68}, {.24, .63}, {.30, .66}}}
                : new double[][][] {{{.29, .41}, {.33, .30}, {.45, .19}}, {{.12, .40}, {.18, .33}, {.17, .20}}, {{.60, .52}, {.66, .55}, {.68, .63}}, {{.18, .69}, {.27, .64}, {.34, .66}}};
        for (double[][] line : lines) {
            l.range(t, r, line, r.in(.010, .015), r.in(.45, .65));
        }
        for (int i = 0; i < 5; i++) {
            if (g[i] == LandKind.LIGHTNING) {
                double a = r.in(0, Math.PI), len = .075;
                double x = great[i][0], y = great[i][1];
                l.range(t, r, new double[][] {{x - len * Math.cos(a), y - len * Math.sin(a)}, {x + r.in(-.02, .02), y + r.in(-.02, .02)},
                        {x + len * Math.cos(a), y + len * Math.sin(a)}}, .019, 1);
            }
        }
        return l;
    }

    /** Which small land takes which place: the best of many tries (cold beside the peaks, the Rain in the middle of things). */
    private static LandKind[] place(Rand r, LandKind[] g, double[][] great, double[][] small) {
        LandKind[] s = {LandKind.RAIN, LandKind.GRASS, LandKind.WATERFALL, LandKind.IRON, LandKind.SOUND, LandKind.RIVERS, LandKind.HOT_WATER, LandKind.FROST,
                LandKind.TEA};
        LandKind[] best = null;
        double top = -1e9;
        for (int n = 0; n < 160; n++) {
            r.shuffle(s);
            double score = r.in(0, .8);
            for (int i = 0; i < s.length; i++) {
                for (int j = 0; j < 5; j++) {
                    double d = Math.hypot(small[i][0] - great[j][0], small[i][1] - great[j][1]);
                    score += like(s[i], g[j]) * Math.max(0, 1 - d / .34);
                }
                if (s[i] == LandKind.RAIN) {
                    score += 1 - 3 * Math.hypot(small[i][0] - .42, small[i][1] - .45);
                }
                for (int j = 0; j < i; j++) {
                    if (cold(s[i]) && cold(s[j])) {
                        score += Math.max(0, .8 - 3 * Math.hypot(small[i][0] - small[j][0], small[i][1] - small[j][1]));
                    }
                }
            }
            if (score > top) {
                top = score;
                best = s.clone();
            }
        }
        return best;
    }

    static boolean cold(LandKind k) {
        return k == LandKind.IRON || k == LandKind.FROST;
    }

    private static double like(LandKind small, LandKind great) {
        return switch (small) {
            case FROST -> great == LandKind.LIGHTNING ? 1.5 : great == LandKind.WIND ? -2 : 0;
            case IRON -> great == LandKind.LIGHTNING ? 1 : great == LandKind.EARTH ? .7 : great == LandKind.WIND ? -2 : 0;
            case WATERFALL -> great == LandKind.EARTH ? .7 : great == LandKind.FIRE ? .5 : 0;
            case GRASS -> great == LandKind.EARTH || great == LandKind.FIRE ? .5 : 0;
            case RIVERS -> great == LandKind.FIRE || great == LandKind.WIND ? .5 : 0;
            case TEA, HOT_WATER, SOUND -> great == LandKind.FIRE ? .6 : great == LandKind.WIND ? -.5 : 0;
            case RAIN -> great == LandKind.WIND || great == LandKind.EARTH || great == LandKind.FIRE ? .3 : 0;
            default -> 0;
        };
    }

    static Layout unknown(Rand r) {
        Layout l = new Layout();
        l.shape = 'U';
        Turn t = new Turn(r);
        int pieces = r.chance(.25) ? 0 : 1 + r.below(4);
        for (int i = 0; i < pieces; i++) {
            double size = r.in(.10, pieces < 3 ? .30 : .2);
            double a = r.in(0, 2 * Math.PI), d = pieces == 1 ? r.in(0, .1) : r.in(.12, .3);
            double x = .5 + d * Math.cos(a), y = .5 + d * Math.sin(a);
            l.blob(t, x, y, size * r.in(.7, 1.3), size * r.in(.7, 1.3));
            if (r.chance(.7)) {
                double b = r.in(0, Math.PI);
                l.range(t, r, new double[][] {{x - size * .6 * Math.cos(b), y - size * .6 * Math.sin(b)}, {x + r.in(-.03, .03), y + r.in(-.03, .03)},
                        {x + size * .6 * Math.cos(b), y + size * .6 * Math.sin(b)}}, r.in(.01, .017), r.in(.4, .85));
            }
        }
        if (pieces > 0 && r.chance(.6)) {
            l.cut(t, r.in(.2, .8), r.in(.1, .4), r.in(.2, .8), r.in(.6, .9), r.in(.015, .04));
        }
        for (int i = 0, n = pieces == 0 ? 6 + r.below(6) : 2 + r.below(5); i < n; i++) {
            l.isle(t, r.in(.1, .9), r.in(.1, .9), 2 + r.below(7), r.in(.02, .06), r.in(.015, .035));
        }
        for (int i = 0; i < 9; i++) {
            l.heart(t, LandKind.UNKNOWN, new double[] {.5 + r.in(-.4, .4), .5 + r.in(-.4, .4), 1}, r, 0);
        }
        return l;
    }

    // ---------------------------------------------------------------- turned and mirrored, so no two worlds lie alike

    private record Turn(int quarter, boolean mirror) {
        Turn(Rand r) {
            this(r.below(4), r.chance(.5));
        }

        double[] at(double x, double y) {
            double a = (x - .5) * SHRINK, b = (y - .5) * SHRINK;
            if (mirror) {
                a = -a;
            }
            for (int i = 0; i < quarter; i++) {
                double c = a;
                a = -b;
                b = c;
            }
            return new double[] {.5 + a, .5 + b};
        }

        boolean sideways() {
            return (quarter & 1) == 1;
        }
    }

    private void blob(Turn t, double x, double y, double rx, double ry) {
        double[] p = t.at(x, y);
        blobs.add(t.sideways() ? new Blob(p[0], p[1], ry * SHRINK, rx * SHRINK) : new Blob(p[0], p[1], rx * SHRINK, ry * SHRINK));
    }

    private void cut(Turn t, double ax, double ay, double bx, double by, double w) {
        double[] a = t.at(ax, ay), b = t.at(bx, by);
        cuts.add(new Cut(a[0], a[1], b[0], b[1], w));
    }

    private void isle(Turn t, double x, double y, int n, double spread, double size) {
        double[] p = t.at(x, y);
        isles.add(new Isles(p[0], p[1], n, spread, size));
    }

    private void heart(Turn t, LandKind kind, double[] at, Rand r, double shake) {
        double[] p = t.at(at[0] + r.in(-shake, shake), at[1] + r.in(-shake, shake));
        hearts.add(new Heart(kind, p[0], p[1], at[2]));
    }

    private void range(Turn t, Rand r, double[][] line, double w, double high) {
        double[] xs = new double[line.length], ys = new double[line.length];
        for (int i = 0; i < line.length; i++) {
            double[] p = t.at(line[i][0] + r.in(-.015, .015), line[i][1] + r.in(-.015, .015));
            xs[i] = p[0];
            ys[i] = p[1];
        }
        ranges.add(new Range(w, high, xs, ys));
    }
}
