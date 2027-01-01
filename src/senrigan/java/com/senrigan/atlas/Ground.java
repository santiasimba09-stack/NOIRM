package com.senrigan.atlas;

/**
 * The ground of one column, blocks fine: the atlas's height, the shape its country gives it (dunes, stone towers, paddies,
 * jagged peaks), and the rivers and lakes laid into it. Borders between regions blend over a few hundred blocks.
 */
public final class Ground {
    /** What a column is. */
    public static final int RIVER = 1, LAKE = 2, SEA = 4, CANYON = 8, MESA = 16, PEAK = 32, TOWER = 64, SHORE = 128, FALL = 256, PADDY = 512, BANK = 1024;
    /** No still or running water of its own here. */
    public static final int DRY = Integer.MIN_VALUE;

    /** One column's answer (reused by its reader). */
    public static final class Spot {
        public double h, smooth, jag;
        public int flags;
        /** The top water block of the river or lake here, or {@link #DRY}; at a fall, the level it comes down from. */
        public int water, from;
        public Terrain terrain;
        /** The river's direction (unit) and half width where {@link #RIVER} is set. */
        public float flowX, flowZ, half;
        public double rough;
        public final Atlas.Own own = new Atlas.Own();
        final Rivers.Near near = new Rivers.Near();
        // scratch for one country's shape
        double dh, ds, dj;
        int df;
        final double[] slope = new double[3];
    }

    private final Atlas atlas;
    private final Noise2 fine, mid, big, line, odd;
    /** The second make of land ({@link Atlas#make}). */
    private final boolean second;

    public Ground(Atlas atlas) {
        this.atlas = atlas;
        second = atlas.make >= 2;
        long s = Rand.hash(atlas.seed, 77, 78, 4); // the same in every tile, so the grain never changes at sea
        fine = new Noise2(s + 1);
        mid = new Noise2(s + 2);
        big = new Noise2(s + 3);
        line = new Noise2(s + 4);
        odd = new Noise2(s + 5);
    }

    /** Works out the column at tile position (x, z). */
    public Spot at(double x, double z, Spot s) {
        double v, rough = atlas.rough(x, z), inland = atlas.shore(x, z), sand = 1e9; // blocks from the water's edge, near it
        atlas.own(x, z, s.own);
        if (second) {
            atlas.slope(x, z, s.slope);
            v = s.slope[0];
            // the coast in full: small coves, points, here and there a rock
            if (Math.abs(inland) < .09) {
                double gx = atlas.shore(x + 32, z) - atlas.shore(x - 32, z), gz = atlas.shore(x, z + 32) - atlas.shore(x, z - 32), g = Math.sqrt(gx * gx + gz * gz) / 64 + 1e-6;
                double far = Math.abs(inland) / g, much = 26 + 70 * Atlas.smooth(.5 + big.at(x / 1700 - 9, z / 1700));
                inland += g * much * mid.fbm(x / 190, z / 190, 4, .6) * (1 - Atlas.smooth((far - 40) / 110));
                sand = inland / g;
            }
            v = inland <= 0 ? Math.min(v, Atlas.SEA - 1.5) : Math.max(v, Atlas.SEA + .6);
            s.own.edge += 46 * mid.fbm(x / 130, z / 130, 2);
        } else {
            v = atlas.height(x, z);
        }
        Terrain t = atlas.regions[s.own.region].terrain;
        s.terrain = t;
        s.rough = rough;
        s.flags = 0;
        s.water = DRY;
        s.from = 0;
        shape(t, x, z, v, rough, inland, s);
        double dh = s.dh, ds = s.ds, dj = s.dj;
        int df = s.df;
        double blend = second ? 250 : 170;
        if (s.own.edge < blend && s.own.next >= 0) {
            Terrain o = atlas.regions[s.own.next].terrain;
            if (o != t) {
                double w = .5 + .5 * Atlas.smooth(Math.max(0, s.own.edge) / blend);
                shape(o, x, z, v, rough, inland, s);
                dh = s.dh + (dh - s.dh) * w;
                ds = s.ds + (ds - s.ds) * w;
                dj = s.dj + (dj - s.dj) * w;
            }
        }
        // Mountains, whatever the country: broken faces and sharp crests.
        if (second) {
            double g = gullies(x, z, s), m = Math.min(1, rough * 1.4);
            if (t != Terrain.GREAT_DUNES && t != Terrain.SALT_FLATS && t != Terrain.TERRACES || rough > .1) {
                dh += g;
            }
            if (m > .02) {
                dh += m * (11 * (line.ridged(x / 150, z / 150, 2) - .42) + 3.5 * fine.fbm(x / 34, z / 34, 2));
                double st = 11 + 4 * big.at(x / 240, z / 240), over = (v + dh) / st + .6 * mid.at(x / 110, z / 110), q = over - Math.floor(over);
                double ledge = .55 * Atlas.smooth((odd.fbm(x / 260, z / 260, 2) + .25) / .5); // some faces break in ledges, others are smooth
                dh += st * (step(q, .38, .72) - q) * m * ledge;
                ds = ds + (2.8 - ds) * m;
                dj = Math.max(dj, .35 * m);
                if (rough > .3) {
                    df |= PEAK;
                }
            }
        } else if (rough > .02) {
            double m = Math.min(1, rough * 1.4);
            dh += m * (30 * (line.ridged(x / 210, z / 210, 3) - .42) + 5 * fine.fbm(x / 40, z / 40, 2));
            // rock breaks in ledges: walls, then somewhere to stand
            double st = 9 + 3 * big.at(x / 240, z / 240), over = (v + dh) / st + .6 * mid.at(x / 110, z / 110), q = over - Math.floor(over);
            dh += st * (step(q, .38, .72) - q) * Math.min(1, m * 1.6) * .85;
            ds = ds + (2.6 - ds) * m;
            dj = Math.max(dj, .5 * m);
            if (rough > .3) {
                df |= PEAK;
            }
        }
        s.flags |= df;
        double h;
        boolean beach = inland <= 0;
        if ((df & TOWER) != 0) {
            h = Math.max(v, Atlas.SEA - 12) + dh; // stone towers stand in the sea too
        } else if (inland <= 0) {
            h = v + .8 * fine.fbm(x / 60, z / 60, 2);
        } else {
            // The beach: whatever the country wants, land meets the sea low and quiet, except where there are cliffs.
            double cliff = Atlas.smooth((big.at(x / 1300 + 5, z / 1300) - .25) / .2);
            double wide = second ? 30 + 34 * Atlas.smooth(.5 + big.at(x / 900 + 3, z / 900 - 8)) : 0; // blocks
            double k = second ? Atlas.smooth(sand / (wide * 1.7)) : Atlas.smooth(inland / (.05 + .025 * mid.at(x / 300, z / 300)));
            beach = second ? sand < wide * (.75 + .5 * mid.at(x / 60, z / 60)) : inland < .05;
            double low = Math.min(v, Atlas.SEA + .5 + 2.5 * k);
            h = low + (v + dh + 1.4 * fine.fbm(x / 60, z / 60, 2) - low) * Math.max(k, cliff * Atlas.smooth(inland / .01));
            // Only wet countries lie below the sea's level.
            if (t != Terrain.RAIN_LAKES && t != Terrain.TIDE_MARSH && t.land != com.noirm.world.lands.LandKind.WATER && h < Atlas.SEA + 2) {
                double dry = Atlas.SEA + 2 - 1.6 / (1 + (Atlas.SEA + 2 - h) * .8);
                h = Math.max(h, Math.min(dry, low + 2 * k));
            }
        }
        if (h < Atlas.SEA - .5) {
            s.flags |= SEA;
            ds = Math.max(ds, 3.5);
            dj = 0;
        } else if (beach && h < Atlas.SEA + 3) {
            s.flags |= SHORE;
        }
        s.h = h;
        s.smooth = ds;
        s.jag = dj;
        water(x, z, s);
        return s;
    }

    /**
     * The small valleys rain cuts into a slope, finer than the atlas can hold: furrows that run down the way the ground falls, and into each of
     * them smaller ones from both sides. Nothing on flat ground.
     */
    private double gullies(double x, double z, Spot s) {
        double ex = s.slope[1], ez = s.slope[2], sum = 0, size = 118, steep = Math.sqrt(ex * ex + ez * ez);
        if (steep < .035) {
            return 0;
        }
        double much = Atlas.smooth((steep - .035) / .16);
        for (int o = 0; o < 3; o++) {
            double len = Math.sqrt(ex * ex + ez * ez) + 1e-9, sx = -ez / len, sz = ex / len; // across the slope
            double gx = x / size, gz = z / size;
            int ci = Noise2.floor(gx), cj = Noise2.floor(gz);
            double c = 0, n = 0, w = 0;
            for (int j = -1; j <= 1; j++) {
                for (int i = -1; i <= 1; i++) {
                    long k = Rand.hash(atlas.seed, ci + i, cj + j, 140 + o);
                    double px = gx - (ci + i + .2 + .6 * ((k & 0xFFFF) / 65536.0)), pz = gz - (cj + j + .2 + .6 * ((k >>> 16 & 0xFFFF) / 65536.0));
                    double d = 1 - (px * px + pz * pz) / 1.9;
                    if (d <= 0) {
                        continue;
                    }
                    d *= d * d;
                    double a = (px * sx + pz * sz) * 6.2832 * .8 + (k >>> 32 & 0xFF) / 255.0 * 1.6;
                    c += d * Math.cos(a);
                    n += d * Math.sin(a);
                    w += d;
                }
            }
            double strong = Math.sqrt(c * c + n * n) / w, keep = strong < .25 ? strong / .25 : 1, cos = c / (strong * w + 1e-9) * keep, sin = n / (strong * w + 1e-9) * keep;
            double high = size * .115 * Math.min(.9, len) * much;
            sum += high * (cos - .25);
            double turn = -high * sin * 6.2832 * .8 / size;
            ex += turn * sx;
            ez += turn * sz;
            size *= .46;
        }
        return sum;
    }

    // ================================================================ rivers and lakes

    private void water(double x, double z, Spot s) {
        Rivers r = atlas.rivers;
        for (int i : r.lakesNear(x, z)) {
            double d, size = r.lr[i], rag;
            if (second) {
                double dx = x - r.lx[i], dz = z - r.lz[i], lx = dx * r.lc[i] + dz * r.ls[i], lz = dz * r.lc[i] - dx * r.ls[i];
                d = Math.hypot(lx / r.lo[i], lz * r.lo[i]);
                rag = size * (1 + .42 * mid.fbm(x / (size * 1.5) + i * 7.3, z / (size * 1.5), 3) + .03 * fine.at(x / 40, z / 40));
            } else {
                d = Math.hypot(x - r.lx[i], z - r.lz[i]);
                rag = size * (1 + .30 * mid.at(x / (size * 1.1) + i * 7.3, z / (size * 1.1)) + .08 * fine.at(x / 40, z / 40));
            }
            double off = d - rag;
            if (off > 60) {
                continue;
            }
            int l = r.ll[i];
            if (off < 0) {
                double in = Math.min(1, -off / Math.min(size * .6, 45));
                double bed = l - 1.2 - (size > 45 ? 9 : 3.5) * in * (1 + .3 * mid.at(x / 50, z / 50));
                // an island now and then
                if (second) {
                    // (one in a third of the big lakes, off the middle, with a ragged shore)
                    if (size > 120 && i % 3 == 0 && off < -25) {
                        double ix = x - r.lx[i] - size * .34 * Math.cos(i * 2.4), iz = z - r.lz[i] - size * .34 * Math.sin(i * 2.4);
                        double isle = size * (.17 + .08 * mid.fbm(x / 70 + i, z / 70, 3)) - Math.sqrt(ix * ix + iz * iz);
                        if (isle > -14) {
                            bed = Math.max(bed, Math.min(l + 2 + isle * .22, l - 1 + isle * .3));
                        }
                    }
                } else if (size > 110 && mid.at(x / 85 + i, z / 85) > .62 && off < -25) {
                    bed = l + 1 + 9 * (mid.at(x / 85 + i, z / 85) - .62) * 4;
                }
                s.h = bed;
                s.flags = s.flags & ~(SEA | SHORE | TOWER) | LAKE;
                s.water = l;
                s.smooth = 12;
                s.jag = 0;
                return;
            }
            double bank = Math.min(60, 10 + Math.abs(s.h - l) * 1.3), k = Atlas.smooth(off / bank);
            if (k < 1) {
                s.h = l + 1.6 + (s.h - l - 1.6) * k;
                s.smooth += (10 - s.smooth) * (1 - k);
                s.jag *= k;
                if (off < 6) {
                    s.flags = s.flags & ~SEA | BANK;
                }
            }
        }
        if (!r.near(x, z, s.near)) {
            return;
        }
        int p = s.near.piece, l = r.level[p];
        double off = s.near.off + 1.6 * fine.at(x / 17, z / 17) + 1.2 * mid.at(x / 45, z / 45), half = s.near.half;
        if (l < Atlas.SEA && s.h < Atlas.SEA - .5 || s.water != DRY) {
            return;
        }
        double depth = Math.min(6, 1.6 + half * .22);
        if (off < 0) {
            double in = Math.min(1, -off / Math.max(2, half * .8));
            s.h = Math.min(l - 1, l - depth * Math.sqrt(in));
            s.flags = s.flags & ~(SHORE | SEA | TOWER) | RIVER;
            s.water = l;
            s.smooth = 14;
            s.jag = 0;
            double dx = r.bx[p] - r.ax[p], dz = r.bz[p] - r.az[p], len = Math.hypot(dx, dz);
            if (len > 0) {
                s.flowX = (float) (dx / len);
                s.flowZ = (float) (dz / len);
            }
            s.half = (float) half;
            if (r.fall[p] > 0 && s.near.t * len < 1.3 && s.near.t > 0) {
                s.flags |= FALL;
                s.from = l + r.fall[p];
            }
            return;
        }
        // A gorge here and there, a wide valley elsewhere.
        double deep = s.h - l - 1, gorge = Atlas.smooth((big.at(x / 900 - 40, z / 900) - .1) / .25);
        double bank = Math.max(5, Math.min(Rivers.REACH - 4, Math.abs(deep) * (1.5 - 1.25 * gorge) + 5));
        double k = Atlas.smooth(off / bank);
        if (k < 1) {
            s.h = l + 1.5 + (s.h - l - 1.5) * k;
            s.smooth += (9 - s.smooth) * (1 - k);
            s.jag *= k;
            if (off < 5) {
                s.flags = s.flags & ~SEA | BANK;
            }
        }
    }

    // ================================================================ each country's own shape

    /** Second make: what makes a wall's line ragged instead of one smooth curve. */
    private double ragged(double x, double z, double much) {
        return second ? much * mid.fbm(x / 90 + 3, z / 90, 3) : 0;
    }

    /** Second make: a wall is high in one place and runs out in another. */
    private double some(double x, double z, int which) {
        return second ? Atlas.smooth((big.at(x / 760 + which, z / 760 - which) + .35) / .6) * 1.25 : 1;
    }

    private static double step(double v, double a, double b) {
        return Atlas.smooth((v - a) / (b - a));
    }

    private void shape(Terrain t, double x, double z, double v, double rough, double inland, Spot s) {
        double dh = 0, ds = 5, dj = 0, grain = second ? .45 : 1; // the second make has hills of its own; lumps on them would hide them
        int f = 0;
        double calm = 1 - Math.min(1, rough * 3); // the country's own shape gives way to mountains
        switch (t) {
            case LEAF_FOREST, FAR_JUNGLE -> {
                double c = mid.fbm(x / 820, z / 820, 2);
                c += ragged(x, z, .05);
                dh = 9 * some(x, z, 0) * step(c, .235, .247) + 8 * some(x, z, 5) * step(c, .43, .442) + 3 * grain * mid.fbm(x / 130, z / 130, 2);
                ds = 4.5;
            }
            case ELDER_FOREST -> dh = 6 * grain * mid.fbm(x / 170, z / 170, 2) - 9 * step(line.at(x / 420, z / 420) + ragged(x, z, .12), .55, .62);
            case MAPLE_HILLS, TEA_HILLS -> {
                double d = mid.at(x / 150, z / 150);
                dh = grain * (13 * d * Math.abs(d) + 9 * mid.at(x / 320 + 4, z / 320));
                ds = 7;
            }
            case GREEN_PLAINS, GRASS_SEA, FAR_PLAINS -> {
                dh = 3.5 * grain * mid.fbm(x / 240, z / 240, 2);
                ds = 8;
            }
            case RIVER_WOODS, RIVER_MEADOWS -> {
                dh = 3 * grain * mid.fbm(x / 160, z / 160, 2) - 2;
                ds = 6;
            }
            case GREAT_DUNES -> {
                // long crests across the wind, steep on the lee, with small ones on their backs
                double w = x * .6 + z * .8 + 70 * mid.at(x / 420, z / 420) + 24 * mid.at(x / 120, z / 120);
                double p = w / 150 - Math.floor(w / 150), up = p < .74 ? p / .74 : (1 - p) / .26;
                double tall = 8 + 22 * step(big.fbm(x / 1000, z / 1000, 2), -.35, .45);
                double q = w / 31 + 2 * mid.at(x / 60, z / 60);
                dh = tall * (up * up * (3 - 2 * up) - .35) * (.75 + .5 * mid.at(x / 260 + 8, z / 260)) + 1.6 * (1 - Math.abs(Math.sin(q))) * up;
                ds = 11;
            }
            case MESAS -> {
                double m = big.fbm(x / 900, z / 900, 2);
                if (m > .02) {
                    double k = step(m, .03, .047), top = 34 + 14 * step(m, .245, .258) + 4 * mid.fbm(x / 300, z / 300, 2);
                    double c = Math.min(Math.abs(line.fbm(x / 430, z / 430, 2)), 1.3 * Math.abs(mid.fbm(x / 260, z / 260, 2)));
                    if (c < .09) {
                        top *= step(c, .052, .068);
                        if (c < .06) {
                            f |= CANYON;
                        }
                    }
                    dh = top * k;
                    if (k > .5) {
                        f |= MESA;
                    }
                    ds = 5 - 2 * k;
                }
            }
            case SALT_FLATS -> {
                double flat = Atlas.SEA + 4 + 2.5 * big.at(x / 900, z / 900);
                dh = (flat - v) * .85 * Atlas.smooth(inland / .1);
                ds = 16;
            }
            case WIND_ROCKS -> {
                double a = x * .8 - z * .6, b = x * .6 + z * .8; // long along the wind, thin across it
                double r = 1 - Math.abs(line.at(a / 120, b / 520));
                if (second) { // ridges of all sizes, steep at the top and worn round at the foot, sinking into the plain at their ends
                    double many = step(big.at(x / 500, z / 500), -.3, .25), tall = .35 + .65 * step(mid.at(a / 210 + 7, b / 420), -.45, .5);
                    dh = many * tall * (9 * step(r, .58, .84) + 25 * step(r, .76, .9)) + 2 * mid.at(x / 100, z / 100);
                } else {
                    dh = 26 * step(r, .77, .84) * step(big.at(x / 500, z / 500), -.3, .1) + 3 * mid.at(x / 100, z / 100);
                }
                ds = 4;
            }
            case THORN_STEPPE, FAR_SAVANNA -> {
                double b = mid.fbm(x / 520, z / 520, 2);
                dh = 4 * mid.fbm(x / 180, z / 180, 2) + 12 * some(x, z, 0) * step(b + ragged(x, z, .05), .41, .422);
                ds = 6;
            }
            case MIST_ISLES, WAVE_ISLES, WHIRL_RUINS -> {
                dh = 7 * grain * mid.fbm(x / 210, z / 210, 3);
                ds = 4;
            }
            case PINE_STACKS -> {
                double w = tower(x, z, 118, .62, 16, 34, 34, 74) * shoal(inland);
                dh = w + 4 * mid.at(x / 160, z / 160);
                if (w > 5) {
                    f |= TOWER;
                }
                ds = 5;
            }
            case TIDE_MARSH -> {
                double c = Math.abs(line.fbm(x / 170, z / 170, 2));
                dh = (Atlas.SEA + .9 - v) * .8 * calm + 1.6 * mid.at(x / 70, z / 70) - 3.4 * (1 - step(c, .03, .11));
                ds = 10;
            }
            case STORM_PEAKS -> {
                double r = line.ridged(x / 460, z / 460, 3);
                dh = (second ? 46 : 74) * Math.pow(r, 1.7) - 12 + 7 * fine.fbm(x / 60 + 3, z / 60, 2);
                ds = 2.6;
                dj = .15 + .5 * r;
                calm = 1 - Math.min(.6, rough);
                if (r > .55) {
                    f |= PEAK;
                }
            }
            case CLOUD_MEADOWS -> {
                double b = mid.fbm(x / 620, z / 620, 2);
                b += ragged(x, z, .06);
                dh = 17 * some(x, z, 0) * step(b, .1, .118) + 15 * some(x, z, 5) * step(b, .34, .357) + 3 * mid.at(x / 120, z / 120);
                ds = 5;
            }
            case GREY_STEPPE, HIGH_GRASS, FAR_TAIGA -> {
                dh = 7 * grain * mid.fbm(x / 260, z / 260, 2);
                ds = 5.5;
            }
            case ROCK_WASTES -> {
                double b = mid.fbm(x / 260, z / 260, 2);
                b += ragged(x, z, .05);
                dh = 22 * some(x, z, 0) * step(b, .31, .325) + 13 * some(x, z, 5) * step(b, .485, .496) + 3 * fine.fbm(x / 80, z / 80, 2);
                ds = 3.6;
                dj = .12;
                if (b > .3) {
                    f |= MESA;
                }
            }
            case STONE_FOREST -> {
                double w = tower(x, z, 62, .5 + .4 * step(big.at(x / 700, z / 700), -.2, .3), 7, 15, 22, 58) * shoal(inland);
                dh = w + 3 * mid.at(x / 120, z / 120);
                if (w > 5) {
                    f |= TOWER;
                }
                ds = 6;
            }
            case RED_BADLANDS, FAR_ASH -> {
                double r = Math.abs(line.fbm(x / 130, z / 130, 3)), over = v + 20 * step(r, .02, .30) + 6 * mid.at(x / 200, z / 200);
                double st = 7, k = Math.floor(over / st), q = over / st - k;
                dh = st * (k + step(q, .55, .9)) - v - 8;
                ds = 5;
                if (r < .05) {
                    f |= CANYON;
                }
            }
            case RAIN_LAKES -> {
                double n = big.fbm(x / 330, z / 330, 2), low = Atlas.SEA + 1.5 + 5 * n;
                dh = ((n < -.12 ? low - 5 * step(-n, .12, .3) : low + 2) - v) * .85 * Atlas.smooth(inland / .1);
                ds = 8;
            }
            case IRON_SNOW, FROST_PINES, FAR_SNOW -> {
                dh = 6 * grain * mid.fbm(x / 300, z / 300, 2) + 9 * some(x, z, 0) * step(mid.at(x / 540, z / 540) + ragged(x, z, .12), .5, .54);
                ds = 6;
            }
            case CASCADES -> {
                dh = 3 * mid.fbm(x / 150, z / 150, 2);
                ds = 4;
            }
            case TERRACES -> {
                // paddies: the hill in even steps, each wide and level
                double over = v + 4 * mid.at(x / 230, z / 230), st = 3, k = Math.floor(over / st), q = over / st - k;
                double wide = step(big.at(x / 640, z / 640), -.45, -.2);
                dh = (st * (k + step(q, .8, .95)) + .55 - v) * wide;
                ds = 5 + 11 * wide;
                if (wide > .95 && q < .74 && inland > .03) {
                    f |= PADDY;
                }
            }
            case STEAM_SPRINGS -> {
                double b = mid.fbm(x / 210, z / 210, 2);
                dh = 8 * b - 7 * step(mid.at(x / 95 + 31, z / 95), .55, .68);
                ds = 7;
            }
            default -> {
            }
        }
        s.dh = dh * calm;
        s.ds = ds;
        s.dj = dj;
        s.df = calm < .5 && t != Terrain.STORM_PEAKS ? 0 : f;
    }

    /** Towers stand in the shallows, not out at sea. */
    private double shoal(double inland) {
        return second ? Atlas.smooth((inland + .11) / .05) : 1;
    }

    /** Stone towers: one now and then in each square of {@code cell}, sheer sides, uneven tops. */
    private double tower(double x, double z, double cell, double chance, double r0, double r1, double h0, double h1) {
        int ci = Noise2.floor(x / cell), cj = Noise2.floor(z / cell);
        double most = 0;
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                long k = Rand.hash(atlas.seed, ci + i, cj + j, 91);
                if (Rand.unit(k) >= chance) {
                    continue;
                }
                double cx = (ci + i + .2 + .6 * Rand.unit(Rand.mix(k + 1))) * cell, cz = (cj + j + .2 + .6 * Rand.unit(Rand.mix(k + 2))) * cell;
                double r = r0 + (r1 - r0) * Rand.unit(Rand.mix(k + 3)), high = h0 + (h1 - h0) * Rand.unit(Rand.mix(k + 4));
                double d = Math.hypot(x - cx, z - cz) * (1 + .15 * mid.at(x / 38, z / 38) + .05 * fine.at(x / 12, z / 12));
                if (d < r * 1.45) {
                    double w = high * (1 - step(d, r * .82, r * 1.15)) * (1 - .18 * (d / r) * (d / r)) + high * .14 * (1 - step(d, r, r * 1.45));
                    most = Math.max(most, w);
                }
            }
        }
        return most;
    }
}
