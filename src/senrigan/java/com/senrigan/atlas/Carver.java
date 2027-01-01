package com.senrigan.atlas;

import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * The second make of the land ({@link Atlas#make} 2): every country, not only the ranges, is pushed up slowly while rain wears it down, until
 * the two hold each other. That is how real hills come by their look: ridges that branch, valleys that join, wide floors where the water is big.
 */
final class Carver {
    private static final int N = Atlas.N, M = N / 2;
    private static final double SEA = Atlas.SEA;

    private final Atlas a;
    private final Noise2 wide, hard, hills, veins;

    Carver(Atlas atlas) {
        a = atlas;
        long s = Rand.hash(a.seed, a.tx, a.tz, 12);
        wide = new Noise2(s + 1);
        hard = new Noise2(s + 2);
        hills = new Noise2(s + 3);
        veins = new Noise2(s + 4);
    }

    /** How much each country is cut up: blocks that a slope with hardly any water drops over one cell (32 blocks). */
    static double relief(Terrain t) {
        return switch (t) {
            case SALT_FLATS, TIDE_MARSH, RAIN_LAKES -> 0;
            case GREAT_DUNES -> .8;
            case GREEN_PLAINS, RIVER_MEADOWS, FAR_PLAINS, MESAS -> 4;
            case GRASS_SEA, FAR_SAVANNA, WIND_ROCKS, RIVER_WOODS -> 6;
            case STONE_FOREST, THORN_STEPPE, RED_BADLANDS, PINE_STACKS, ELDER_FOREST -> 8;
            case LEAF_FOREST, ROCK_WASTES, CASCADES, STEAM_SPRINGS, WAVE_ISLES, WHIRL_RUINS, FAR_ASH, FAR_SNOW -> 11;
            case GREY_STEPPE, CLOUD_MEADOWS, HIGH_GRASS, IRON_SNOW, FROST_PINES, FAR_JUNGLE, FAR_TAIGA, MIST_ISLES -> 14;
            case MAPLE_HILLS, TEA_HILLS, TERRACES -> 18;
            case STORM_PEAKS -> 22;
        };
    }

    /**
     * @param c    above 0 is land (M x M)
     * @param base each country's own height over the sea there, already softened, and {@code roll} how much it swells
     * @param up   how hard the ranges are pushed up (0 to about 1)
     * @param wet  how much rain falls
     * @return the height of every cell of the atlas
     */
    void carve(float[] c, float[] base, float[] roll, float[] up, float[] wet, Squash squash) {
        float[] lift = new float[M * M], h = new float[M * M], rain = new float[M * M];
        IntStream.range(0, M).parallel().forEach(j -> {
            for (int i = 0; i < M; i++) {
                lift[j * M + i] = (float) relief(a.regions[a.regionAt((i + .5) * 64, (j + .5) * 64)].terrain);
            }
        });
        AtlasMaker.blur(lift, 4);
        float[] soft = new float[M * M];
        IntStream.range(0, M).parallel().forEach(j -> {
            for (int i = 0; i < M; i++) {
                int k = j * M + i;
                double x = (i + .5) * 64, z = (j + .5) * 64;
                if (c[k] <= 0) {
                    h[k] = (float) SEA - 5;
                    continue;
                }
                // whole districts lie quiet, others are all hills
                double much = .25 + 1.35 * Atlas.smooth(.5 + .9 * wide.fbm(x / 2600, z / 2600, 2));
                lift[k] = (float) (lift[k] * much * Atlas.smooth(c[k] / .05) + 190 * up[k]);
                soft[k] = (float) Math.exp(.75 * hard.fbm(x / 1100, z / 1100, 3)); // soft ground wears faster
                h[k] = (float) (SEA + 1 + 3 * hills.fbm(x / 420, z / 420, 3) + Rand.unit(Rand.hash(a.seed, i, j, 21)));
                rain[k] = wet[k];
            }
        });
        Flow flow = new Flow(M);
        float[] worn = new float[M * M];
        for (int k = 0; k < worn.length; k++) {
            worn[k] = .11f * soft[k];
        }
        for (int step = 0; step < 26; step++) {
            IntStream.range(0, M).parallel().forEach(j -> {
                for (int k = j * M; k < (j + 1) * M; k++) {
                    if (c[k] > 0) {
                        h[k] += lift[k] * .11f;
                    }
                }
            });
            flow.route(h, SEA);
            flow.gather(rain);
            flow.cut(h, worn, SEA);
            flow.slump(h, 62f, SEA);
        }
        // ---- finer, on top of what the country itself is like
        float[] f = a.height, fine = new float[N * N], lifted = new float[N * N], wears = new float[N * N];
        IntStream.range(0, N).parallel().forEach(j -> {
            for (int i = 0; i < N; i++) {
                double x = (i + .5) / 2 - .5, z = (j + .5) / 2 - .5, bx = (i + .5) * 32, bz = (j + .5) * 32;
                double cc = Atlas.linear(c, M, x, z), u = Atlas.linear(up, M, x, z);
                int k = j * N + i;
                a.shore[k] = (float) cc;
                a.rough[k] = (float) Math.min(1, u * 1.3);
                if (cc <= 0) {
                    f[k] = (float) Math.min(SEA - 1.5, SEA - 3 - 46 * Atlas.smooth(-cc / .5) + 3 * hills.fbm(bx / 900, bz / 900, 2));
                    continue;
                }
                double in = Atlas.smooth(cc / (.10 + .10 * wide.at(bx / 5200, bz / 5200)));
                double own = in * (Atlas.linear(base, M, x, z) * (.55 + .45 * Atlas.smooth(cc / .3)) + Atlas.linear(roll, M, x, z) * .5 * hills.fbm(bx / 1900, bz / 1900, 2));
                double cut = Math.max(0, Atlas.cubic(h, M, x, z) - SEA - 1);
                double v = SEA + 1.2 + own + cut + Math.min(u, .8) * 46 * (veins.ridged(bx / 620, bz / 620, 3) - .42);
                v = squash.at(v, bx, bz) + Atlas.smooth(cc / .06) * (2.4 * hills.fbm(bx / 170, bz / 170, 2) + 1.2 * (Rand.unit(Rand.hash(a.seed, i, j, 9)) - .5));
                f[k] = (float) Math.max(v, SEA + .6);
                fine[k] = (float) Atlas.linear(wet, M, x, z);
                lifted[k] = (float) (Atlas.linear(lift, M, x, z) * .5);
                wears[k] = (float) (.10 * Atlas.linear(soft, M, x, z));
            }
        });
        Flow river = new Flow(N);
        for (int step = 0; step < 7; step++) {
            IntStream.range(0, N).parallel().forEach(j -> {
                for (int k = j * N; k < (j + 1) * N; k++) {
                    f[k] += lifted[k] * .10f;
                }
            });
            river.route(f, SEA);
            river.gather(fine);
            river.cut(f, wears, SEA);
            river.slump(f, 36f, SEA);
        }
        // High land stands higher still and steeper, up to what fits under the sky (a rising curve, so water still runs the same way).
        IntStream.range(0, f.length).parallel().forEach(k -> {
            double over = f[k] - 170;
            if (over > 0) {
                double want = over * (1 + .5 * Atlas.smooth(over / 90));
                f[k] = (float) (170 + want / Math.pow(1 + Math.pow(want / 292, 5), .2));
            }
        });
        floors(river, f);
    }

    interface Squash {
        double at(double v, double x, double z);
    }

    /** Big water wanders, so its valley gets a floor: the ground beside it comes down, wider the more water there is, but not in the gorges. */
    private void floors(Flow flow, float[] f) {
        float[] to = f.clone();
        for (int c = 0; c < flow.count; c++) {
            int k = flow.order[c];
            float sum = flow.sum[k];
            if (sum < Rivers.SPRING || flow.to[k] == k) {
                continue;
            }
            int x = k % N, z = k / N;
            double gorge = Atlas.smooth((hard.at(x / 34.0 - 40, z / 34.0) - .15) / .25);
            double wide = Math.min(7, .9 + .045 * Math.sqrt(sum)) * (1 - .85 * gorge) * (1 - .7 * Math.min(1, a.rough[k] * 2));
            int r = (int) Math.ceil(wide + 2);
            for (int j = -r; j <= r; j++) {
                for (int i = -r; i <= r; i++) {
                    int q = (z + j) * N + x + i;
                    if (x + i < 0 || x + i >= N || z + j < 0 || z + j >= N || a.shore[q] <= 0) {
                        continue;
                    }
                    double d = Math.sqrt(i * i + j * j) - wide;
                    float most = (float) (f[k] + .8 + (d <= 0 ? 0 : d * d * 3.5 + d * 2));
                    if (to[q] > most) {
                        to[q] = most;
                    }
                }
            }
        }
        System.arraycopy(to, 0, f, 0, f.length);
    }
}
