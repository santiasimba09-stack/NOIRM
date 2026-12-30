package com.noirm.world.lands;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The map of the NOIRM world: which land every column belongs to, and the shape of the ground there.
 *
 * <h2>How the world is laid out</h2>
 * <ul>
 *   <li>The world is a grid of {@link #CELL}-block squares. Each square holds one <b>great land</b>
 *   around a point placed somewhere near its middle; every column belongs to the nearest point
 *   (a Voronoi map), with the coordinates gently warped first so borders wind instead of running
 *   straight.</li>
 *   <li>A great land's kind (Fire, Wind, Water, Lightning, Earth) follows a pattern that never puts
 *   two lands of the same kind side by side, shuffled differently for every world seed.</li>
 *   <li>Where four squares meet, there's often a small round <b>neutral land</b>.</li>
 *   <li>Between two great lands lies a <b>border</b>: a mountain range, a river or a strip of sea
 *   (chosen per pair of lands). Roads cross mountain borders at a pass, sea borders on a sand bar and
 *   rivers on a bridge.</li>
 *   <li>Each land's ground has its own shape ({@link #shape}). Near a border the two lands' shapes
 *   blend, so there are no seams.</li>
 *   <li>The {@link LandPlanner settlement plan} levels the ground under every planned village, and
 *   some lands hold a Mount Myōboku region.</li>
 * </ul>
 *
 * <p>Everything is worked out from the seed alone, for one column at a time, on demand: nothing scans
 * the world. Columns are remembered per thread (world generation asks for the same column several
 * times), plans per land.
 */
public class LandMap {
    /** A great land's square (blocks): about 4,000 blocks across. */
    public static final int CELL = 4096;
    /** How far a land's point may sit from its square's middle (share of the square). */
    public static final double JITTER = 0.22;
    /** How far borders wind (blocks). */
    public static final double WARP = 520;
    /** Two lands' grounds blend over this far either side of their border (blocks). */
    public static final double BLEND = 320;
    /** A neutral land's ground blends in over this far inside its rim (blocks). */
    public static final double NEUTRAL_BLEND = 240;
    /** Share of the corners between four lands that hold a neutral land. */
    public static final double NEUTRAL_CHANCE = 0.75;
    public static final int NEUTRAL_MIN_RADIUS = 700, NEUTRAL_MAX_RADIUS = 1050;
    /** How wide each border is (blocks from the border line). */
    public static final double RIDGE_WIDTH = 260, RIVER_BANK = 60, SEA_WIDTH = 190;
    public static final int SEA_LEVEL = 63;
    /** How smooth a levelled site's ground is (vanilla's 3D noise barely moves it). */
    public static final double SITE_FACTOR = 18;
    /** Peaks above this are squashed (they'd reach the world's top slide at y 240). */
    public static final double PEAK_SOFT = 200;

    /** Column flags. */
    public static final int RIVER = 1, SEA = 2, CANYON = 4, MESA = 8, MYOBOKU = 16, SITE = 32, PEAK = 64, LAKE = 128, RIDGE = 256;

    private final long seed;
    private final LandKind[] order = new LandKind[5];
    private final int offset;
    private final SimplexNoise warpX, warpZ, hills, detail, cliff, river, special, ridge, rim, sub;
    final LandPlanner planner;

    public LandMap(long seed) {
        this.seed = seed;
        RandomSource random = new XoroshiroRandomSource(seed);
        LandKind[] kinds = LandKind.GREAT.clone();
        for (int i = kinds.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            LandKind t = kinds[i];
            kinds[i] = kinds[j];
            kinds[j] = t;
        }
        System.arraycopy(kinds, 0, order, 0, 5);
        offset = random.nextInt(5);
        warpX = new SimplexNoise(random);
        warpZ = new SimplexNoise(random);
        hills = new SimplexNoise(random);
        detail = new SimplexNoise(random);
        cliff = new SimplexNoise(random);
        river = new SimplexNoise(random);
        special = new SimplexNoise(random);
        ridge = new SimplexNoise(random);
        rim = new SimplexNoise(random);
        sub = new SimplexNoise(random);
        planner = new LandPlanner(this);
    }

    public long seed() {
        return seed;
    }

    // ================================================================ lands and their ids

    /** A great land's id (bit 63 clear) from its square. */
    public static long greatId(int gx, int gz) {
        return ((gx + 0x40000000L) << 32) | ((gz + 0x40000000L) & 0xFFFFFFFFL);
    }

    /** A neutral land's id (bit 63 set) from its corner. */
    public static long neutralId(int cx, int cz) {
        return greatId(cx, cz) | Long.MIN_VALUE;
    }

    public static boolean isNeutral(long land) {
        return land < 0;
    }

    public static int idX(long land) {
        return (int) (((land & Long.MAX_VALUE) >>> 32) - 0x40000000L);
    }

    public static int idZ(long land) {
        return (int) ((land & 0xFFFFFFFFL) - 0x40000000L);
    }

    /** A great land's kind. No two neighbours (sides or corners) share one: (x + 2z) mod 5 differs for all eight. */
    public LandKind kindOf(int gx, int gz) {
        return order[Math.floorMod(gx + 2 * gz + offset, 5)];
    }

    public LandKind kindOf(long land) {
        return isNeutral(land) ? LandKind.NEUTRAL : kindOf(idX(land), idZ(land));
    }

    /** A great land's point (block x). */
    public double siteX(int gx, int gz) {
        return (gx + 0.5 + JITTER * 2 * (unit(hash(gx, gz, 11)) - 0.5)) * CELL;
    }

    public double siteZ(int gx, int gz) {
        return (gz + 0.5 + JITTER * 2 * (unit(hash(gx, gz, 12)) - 0.5)) * CELL;
    }

    /** The neutral land at the corner (cx, cz) (where squares cx-1..cx and cz-1..cz meet), or null. */
    public Neutral neutral(int cx, int cz) {
        if (unit(hash(cx, cz, 21)) >= NEUTRAL_CHANCE) {
            return null;
        }
        double x = cx * (double) CELL + (unit(hash(cx, cz, 22)) - 0.5) * 500;
        double z = cz * (double) CELL + (unit(hash(cx, cz, 23)) - 0.5) * 500;
        int radius = NEUTRAL_MIN_RADIUS + (int) (unit(hash(cx, cz, 24)) * (NEUTRAL_MAX_RADIUS - NEUTRAL_MIN_RADIUS));
        return new Neutral(cx, cz, x, z, radius);
    }

    /** A neutral land: its corner, middle and radius. */
    public record Neutral(int cx, int cz, double x, double z, int radius) {
        public long id() {
            return neutralId(cx, cz);
        }
    }

    /** What lies between great lands a and b (the same answer whichever way round). */
    public BorderKind borderOf(long a, long b) {
        long lo = Math.min(a, b), hi = Math.max(a, b);
        double u = unit(hash(lo, hi, 31));
        LandKind ka = kindOf(a), kb = kindOf(b);
        if (ka == LandKind.WATER || kb == LandKind.WATER) {
            return u < 0.6 ? BorderKind.SEA : u < 0.8 ? BorderKind.RIVER : BorderKind.MOUNTAINS;
        }
        if (ka == LandKind.LIGHTNING || kb == LandKind.LIGHTNING || ka == LandKind.EARTH || kb == LandKind.EARTH) {
            return u < 0.6 ? BorderKind.MOUNTAINS : u < 0.85 ? BorderKind.RIVER : BorderKind.SEA;
        }
        return u < 0.45 ? BorderKind.MOUNTAINS : u < 0.8 ? BorderKind.RIVER : BorderKind.SEA;
    }

    // ================================================================ columns

    /** One column of the map. */
    public static class Column {
        public final int x, z;
        /** The ground's height (the land's own shape, its border and any levelled site). */
        public final double height;
        /** How smooth the ground is (bigger = flatter, fewer overhangs) and how spiky its peaks. */
        public final double factor, jagged;
        /** The land here: a neutral land's id and NEUTRAL, or the great land's. */
        public final long land;
        public final LandKind kind;
        /** The nearest great land and the next nearest, the distance to the border between them and its kind. */
        public final long great, other;
        public final double edge;
        public final BorderKind border;
        public final int flags;
        /** How far inside the nearest neutral land's rim (negative outside it). */
        public final double toNeutral;

        public Column(int x, int z, double height, double factor, double jagged, long land, LandKind kind, long great, long other,
               double edge, BorderKind border, int flags, double toNeutral) {
            this.x = x;
            this.z = z;
            this.height = height;
            this.factor = factor;
            this.jagged = jagged;
            this.land = land;
            this.kind = kind;
            this.great = great;
            this.other = other;
            this.edge = edge;
            this.border = border;
            this.flags = flags;
            this.toNeutral = toNeutral;
        }

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }

        public boolean neutral() {
            return isNeutral(land);
        }
    }

    private static final int CACHE = 2048;
    private final ThreadLocal<Column[]> columns = ThreadLocal.withInitial(() -> new Column[CACHE]);
    private final ThreadLocal<Column[]> bases = ThreadLocal.withInitial(() -> new Column[CACHE]);

    private static int slot(int x, int z) {
        int h = x * 0x9E3779B1 ^ z * 0x85EBCA77;
        return (h ^ (h >>> 15)) & (CACHE - 1);
    }

    /** The finished column at (x, z): what the terrain, the biomes and the roads use. */
    public Column column(int x, int z) {
        Column[] cache = columns.get();
        int s = slot(x, z);
        Column c = cache[s];
        if (c != null && c.x == x && c.z == z) {
            return c;
        }
        c = finish(base(x, z));
        cache[s] = c;
        return c;
    }

    /**
     * The column before borders, Mount Myōboku and the planned sites shape it: which land it is in and
     * the land's own ground. The planner chooses sites from this (so the plans never depend on themselves).
     */
    public Column base(int x, int z) {
        Column[] cache = bases.get();
        int s = slot(x, z);
        Column c = cache[s];
        if (c != null && c.x == x && c.z == z) {
            return c;
        }
        c = computeBase(x, z);
        cache[s] = c;
        return c;
    }

    /** The warped position used to find a column's land. */
    private double warp(SimplexNoise n, int x, int z) {
        return WARP * (0.7 * n.getValue(x / 1700.0, z / 1700.0) + 0.3 * n.getValue(x / 520.0 + 17.3, z / 520.0 - 4.1));
    }

    private Column computeBase(int x, int z) {
        double wx = x + warp(warpX, x, z), wz = z + warp(warpZ, x, z);
        // The nearest two great lands' points.
        int cx = Math.floorDiv((int) Math.floor(wx), CELL), cz = Math.floorDiv((int) Math.floor(wz), CELL);
        double d1 = Double.MAX_VALUE, d2 = Double.MAX_VALUE;
        int ax = 0, az = 0, bx = 0, bz = 0;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                int gx = cx + i, gz = cz + j;
                double dx = wx - siteX(gx, gz), dz = wz - siteZ(gx, gz);
                double d = dx * dx + dz * dz;
                if (d < d1) {
                    d2 = d1;
                    bx = ax;
                    bz = az;
                    d1 = d;
                    ax = gx;
                    az = gz;
                } else if (d < d2) {
                    d2 = d;
                    bx = gx;
                    bz = gz;
                }
            }
        }
        double sx = siteX(bx, bz) - siteX(ax, az), sz = siteZ(bx, bz) - siteZ(ax, az);
        double edge = (d2 - d1) / (2 * Math.sqrt(sx * sx + sz * sz));
        long a = greatId(ax, az), b = greatId(bx, bz);
        LandKind ka = kindOf(ax, az), kb = kindOf(bx, bz);

        Shape s = shape(ka, x, z);
        if (edge < BLEND) {
            Shape o = shape(kb, x, z);
            s = Shape.mix(o, s, 0.5 + 0.5 * smooth(edge / BLEND));
        }
        long land = a;
        LandKind kind = ka;
        double toNeutral = -1e9;
        Neutral n = neutral(Math.round((float) (wx / CELL)), Math.round((float) (wz / CELL)));
        if (n != null) {
            double dn = Math.hypot(wx - n.x(), wz - n.z());
            double rim = n.radius() * (1 + 0.18 * this.rim.getValue(wx / 380.0, wz / 380.0));
            toNeutral = rim - dn;
            if (dn < rim) {
                land = n.id();
                kind = LandKind.NEUTRAL;
                Shape ns = shape(LandKind.NEUTRAL, x, z);
                s = Shape.mix(s, ns, smooth((rim - dn) / NEUTRAL_BLEND));
            }
        }
        return new Column(x, z, s.height, s.factor, s.jagged, land, kind, a, b, edge, borderOf(a, b), s.flags, toNeutral);
    }

    /** The finished column: the border between great lands, Mount Myōboku, then the levelled sites. */
    private Column finish(Column base) {
        int x = base.x, z = base.z;
        double h = base.height, factor = base.factor, jagged = base.jagged;
        int flags = base.flags;
        boolean neutral = base.neutral();

        // The border (none inside a neutral land: it blends softly into its neighbours).
        double fade = smooth(-base.toNeutral / 320.0);
        if (!neutral && fade > 0 && base.edge < Math.max(RIDGE_WIDTH, SEA_WIDTH) + 40) {
            double e = base.edge;
            double h0 = h;
            LandPlanner.Crossing crossing = planner.crossing(base.great, base.other);
            double fromCrossing = crossing == null ? Double.MAX_VALUE : Math.hypot(x - crossing.x(), z - crossing.z());
            switch (base.border) {
                case MOUNTAINS -> {
                    double w = 1 - e / RIDGE_WIDTH;
                    if (w > 0) {
                        double amp = 92 + 40 * ridge.getValue(x / 700.0, z / 700.0) + 22 * Math.abs(detail.getValue(x / 90.0, z / 90.0));
                        double pass = 1 - 0.85 * (1 - smooth((fromCrossing - 50) / 220));
                        double lift = amp * w * w * (3 - 2 * w) * pass;
                        h += lift;
                        factor = lerp(factor, 2.4, w * pass);
                        jagged = Math.max(jagged, 0.45 * w * pass);
                        if (lift > 20) {
                            flags |= RIDGE;
                        }
                    }
                }
                case RIVER -> {
                    double half = 9 + 4 * rim.getValue(x / 160.0, z / 160.0);
                    if (e < half + RIVER_BANK) {
                        h = lerp(55, h, smooth((e - half) / RIVER_BANK));
                        factor = Math.max(factor, 4);
                        jagged = 0;
                        if (e < half + 2) {
                            flags |= RIVER;
                        }
                    }
                }
                case SEA -> {
                    double width = SEA_WIDTH * (1 + 0.25 * rim.getValue(x / 300.0, z / 300.0));
                    if (e < width) {
                        double t = smooth((e - width * 0.3) / (width * 0.7));
                        double floor = 38;
                        // A sand bar carries the road across.
                        if (crossing != null && fromCrossing < width + 80) {
                            double toRoad = crossing.distanceToLine(x, z);
                            floor = lerp(66, floor, smooth((toRoad - 8) / 30.0));
                        }
                        h = lerp(Math.min(floor, h), h, t);
                        factor = Math.max(factor, 3.5);
                        jagged = 0;
                        if (h < SEA_LEVEL - 1) {
                            flags |= SEA;
                        }
                    }
                }
            }
            h = lerp(h0, h, fade);
        }

        // Mount Myōboku.
        LandPlan plan = planner.plan(base.great);
        LandPlan.Myoboku m = plan.myoboku;
        if (m != null && !neutral) {
            double d = Math.hypot(x - m.x(), z - m.z());
            double r = m.radius() * (1 + 0.12 * rim.getValue(x / 480.0 + 9, z / 480.0 - 3));
            if (d < r + 20) {
                double t = smooth((r - d) / 180.0);
                double mh = 71 + 7 * fbm(hills, x / 260.0, z / 260.0, 2) + 2 * fbm(detail, x / 60.0, z / 60.0, 1);
                double lake = fbm(special, x / 300.0 + 40, z / 300.0 - 40, 2);
                if (lake < -0.12) {
                    mh = lerp(52, mh, smooth((lake + 0.3) / 0.18));
                    if (lake < -0.2) {
                        flags |= LAKE;
                    }
                }
                h = lerp(h, mh, t);
                factor = lerp(factor, 4.5, t);
                jagged = lerp(jagged, 0, t);
                if (d < r) {
                    flags |= MYOBOKU;
                }
            }
        }

        // The planned sites: level the ground under each, and shape the hidden villages' surroundings.
        double[] out = {h, factor, jagged};
        int[] fl = {flags};
        levelSites(plan, x, z, out, fl);
        if (base.edge < 220 && !neutral) {
            levelSites(planner.plan(base.other), x, z, out, fl);
        }
        if (neutral) {
            levelSites(planner.neutralPlan(base.land), x, z, out, fl);
        }
        h = out[0];
        factor = out[1];
        jagged = out[2];
        flags = fl[0];
        if (h > PEAK_SOFT) {
            h = PEAK_SOFT + (h - PEAK_SOFT) * 0.35; // keep the peaks under the world's top slide (y 240)
        }
        if (h >= SEA_LEVEL - 0.5) {
            flags &= ~(SEA | LAKE);
        }
        if ((flags & RIVER) != 0 && h > SEA_LEVEL + 0.5) {
            flags &= ~RIVER;
        }
        return new Column(x, z, h, factor, jagged, base.land, base.kind, base.great, base.other, base.edge, base.border, flags, base.toNeutral);
    }

    protected final void levelSites(LandPlan plan, int x, int z, double[] out, int[] flags) {
        if (plan == null) {
            return;
        }
        for (Settlement s : plan.settlements) {
            int reach = s.role().flat + s.role().blend + (s.role() == SettlementRole.CAPITAL ? 260 : 0);
            int dx = x - s.x(), dz = z - s.z();
            if (Math.abs(dx) > reach || Math.abs(dz) > reach) {
                continue;
            }
            double d = Math.sqrt((double) dx * dx + (double) dz * dz);
            if (d > reach) {
                continue;
            }
            if (s.role() == SettlementRole.CAPITAL) {
                surroundCapital(plan, s, x, z, d, out);
            }
            double t = smooth((d - s.role().flat) / s.role().blend);
            out[0] = lerp(s.y(), out[0], t);
            out[1] = lerp(SITE_FACTOR, out[1], t);
            out[2] = lerp(0, out[2], t);
            if (t < 1) {
                flags[0] |= SITE;
            }
        }
    }

    /** 0 on a hidden village's own roads, 1 away from them: what stands round the village leaves them open. */
    protected double roadGap(LandPlan plan, Settlement s, int x, int z) {
        double gap = 1;
        for (Road road : plan.roads) {
            if (road.from == s || road.to == s) {
                gap = Math.min(gap, smooth((road.distance(x, z) - 6) / 14.0));
            }
        }
        return gap;
    }

    /**
     * Each hidden village's surroundings: a cliff behind the Leaf, a canyon ring round the Sand, water
     * round the Mist's island, peaks round the Cloud and a rock wall round the Stone. Roads keep a gap.
     */
    private void surroundCapital(LandPlan plan, Settlement s, int x, int z, double d, double[] out) {
        int flat = s.role().flat;
        double ring = d - flat;
        if (ring < 0 || ring > 260) {
            return;
        }
        double gap = roadGap(plan, s, x, z);
        double angle = Math.atan2(z - s.z(), x - s.x());
        switch (s.kind()) {
            case FIRE -> {
                double back = s.facing() * Math.PI / 2 + Math.PI;
                double da = Math.abs(Math.atan2(Math.sin(angle - back), Math.cos(angle - back)));
                double arc = Math.max(0, 1 - da / 1.3);
                double rise = smooth(ring / 8.0) * (1 - smooth((ring - 90) / 70.0));
                out[0] += 34 * arc * rise * gap;
                out[1] = lerp(out[1], 6, arc * rise);
            }
            case WIND, EARTH -> {
                double bump = smooth(ring / 10.0) * (1 - smooth((ring - 50) / 40.0));
                double high = s.kind() == LandKind.WIND ? 36 : 30;
                out[0] = Math.max(out[0], lerp(out[0], s.y() + high + 6 * detail.getValue(x / 40.0, z / 40.0), bump * gap));
                if (s.kind() == LandKind.EARTH) {
                    out[2] = Math.max(out[2], 0.5 * bump * gap);
                }
                out[1] = lerp(out[1], 3, bump);
            }
            case WATER -> {
                double sea = smooth((ring - 30) / 30.0) * (1 - smooth((ring - 170) / 70.0));
                out[0] = lerp(out[0], Math.min(out[0], 50), sea * gap);
            }
            case LIGHTNING -> {
                double bump = smooth((ring - 10) / 40.0) * (1 - smooth((ring - 140) / 100.0));
                out[0] += (50 + 25 * ridge.getValue(x / 120.0, z / 120.0)) * bump * gap;
                out[2] = Math.max(out[2], 0.6 * bump * gap);
                out[1] = lerp(out[1], 2.4, bump);
            }
            default -> {
            }
        }
    }

    // ================================================================ each land's own ground

    /** A land's own ground at a column: height, smoothness, spikiness and flags. */
    record Shape(double height, double factor, double jagged, int flags) {
        /** a at t = 0, b at t = 1 (flags from whichever weighs more). */
        static Shape mix(Shape a, Shape b, double t) {
            return new Shape(lerp(a.height, b.height, t), lerp(a.factor, b.factor, t), lerp(a.jagged, b.jagged, t), t < 0.5 ? a.flags : b.flags);
        }
    }

    Shape shape(LandKind kind, int x, int z) {
        return switch (kind) {
            case FIRE -> {
                double h = 70 + 9 * fbm(hills, x / 520.0, z / 520.0, 3) + 5 * fbm(detail, x / 140.0, z / 140.0, 2);
                double c = fbm(cliff, x / 820.0, z / 820.0, 2);
                h += 16 * step(c, 0.22, 0.25) + 12 * step(c, 0.42, 0.45);
                int flags = 0;
                double r = Math.abs(fbm(river, x / 1300.0, z / 1300.0, 2));
                if (r < 0.075) {
                    h = lerp(56, h, smooth((r - 0.02) / 0.055));
                    if (r < 0.024) {
                        flags |= RIVER;
                    }
                }
                yield new Shape(h, 4.5, 0, flags);
            }
            case WIND -> {
                double dune = 1 - Math.abs(Math.sin((x * 0.6 + z * 0.8) / 34.0 + 3 * detail.getValue(x / 260.0, z / 260.0)));
                double h = 67 + 6 * dune * dune + 4 * fbm(hills, x / 420.0, z / 420.0, 2);
                double m = fbm(special, x / 900.0, z / 900.0, 2);
                double factor = 5;
                int flags = 0;
                if (m > 0.08) {
                    double t = step(m, 0.08, 0.12);
                    double plateau = 97 + 6 * fbm(hills, x / 300.0, z / 300.0, 2);
                    double c = Math.min(Math.abs(fbm(river, x / 430.0, z / 430.0, 2)), 1.3 * Math.abs(fbm(cliff, x / 260.0, z / 260.0, 2)));
                    if (c < 0.09) {
                        plateau = lerp(68 + 2 * detail.getValue(x / 50.0, z / 50.0), plateau, step(c, 0.045, 0.075));
                        if (c < 0.06) {
                            flags |= CANYON;
                        }
                    }
                    h = lerp(h, plateau, t);
                    factor = lerp(5, 2.8, t);
                    if (t > 0.5) {
                        flags |= MESA;
                    }
                }
                yield new Shape(h, factor, 0, flags);
            }
            case WATER -> {
                double h = 60 + 16 * fbm(hills, x / 420.0, z / 420.0, 3) + 7 * fbm(detail, x / 110.0, z / 110.0, 2)
                        + 6 * special.getValue(x / 1500.0, z / 1500.0);
                yield new Shape(h, 3.8, 0, 0);
            }
            case LIGHTNING -> {
                double r = ridged(ridge, x / 650.0, z / 650.0, 3);
                double h = 92 + 95 * Math.pow(r, 1.6) + 18 * fbm(hills, x / 220.0, z / 220.0, 2);
                yield new Shape(h, 2.4, 0.15 + 0.55 * r, r > 0.55 ? PEAK : 0);
            }
            case EARTH -> {
                double h = 73 + 6 * fbm(hills, x / 450.0, z / 450.0, 2) + 3 * fbm(detail, x / 90.0, z / 90.0, 2);
                double b = fbm(special, x / 260.0, z / 260.0, 2);
                h += 24 * step(b, 0.3, 0.33) + 14 * step(b, 0.48, 0.5);
                yield new Shape(h, 3.6, 0.12, b > 0.3 ? MESA : 0);
            }
            default -> {
                double h = 68 + 6 * fbm(hills, x / 500.0, z / 500.0, 2) + 3 * fbm(detail, x / 130.0, z / 130.0, 2);
                int flags = 0;
                double r = Math.abs(fbm(river, x / 1100.0 + 31, z / 1100.0 - 7, 2));
                if (r < 0.06) {
                    h = lerp(56, h, smooth((r - 0.018) / 0.042));
                    if (r < 0.02) {
                        flags |= RIVER;
                    }
                }
                yield new Shape(h, 5, 0, flags);
            }
        };
    }

    /** A low-frequency number in [-1, 1] for choosing among a land's biomes. */
    public double variety(int x, int z) {
        return fbm(sub, x / 480.0, z / 480.0, 2) * 1.6;
    }

    /** A second, independent one. */
    public double variety2(int x, int z) {
        return fbm(sub, x / 300.0 + 101.7, z / 300.0 - 55.2, 2) * 1.6;
    }

    // ================================================================ maths

    static double fbm(SimplexNoise n, double x, double z, int octaves) {
        double sum = 0, amp = 1, norm = 0, f = 1;
        for (int i = 0; i < octaves; i++) {
            sum += amp * n.getValue(x * f + i * 31.7, z * f - i * 17.3);
            norm += amp;
            amp *= 0.5;
            f *= 2;
        }
        return sum / norm;
    }

    /** Ridged noise in [0, 1]: 1 on the ridge lines. */
    static double ridged(SimplexNoise n, double x, double z, int octaves) {
        double sum = 0, amp = 1, norm = 0, f = 1;
        for (int i = 0; i < octaves; i++) {
            double v = 1 - Math.abs(n.getValue(x * f + i * 13.1, z * f + i * 7.7));
            sum += amp * v * v;
            norm += amp;
            amp *= 0.5;
            f *= 2;
        }
        return sum / norm;
    }

    public static double smooth(double t) {
        if (t <= 0) {
            return 0;
        }
        if (t >= 1) {
            return 1;
        }
        return t * t * (3 - 2 * t);
    }

    static double step(double v, double a, double b) {
        return smooth((v - a) / (b - a));
    }

    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    long hash(long a, long b, long salt) {
        long h = seed ^ (salt * 0x9E3779B97F4A7C15L);
        h = mix(h ^ a * 0xBF58476D1CE4E5B9L);
        h = mix(h ^ b * 0x94D049BB133111EBL);
        return h;
    }

    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** A hash as a number in [0, 1). */
    static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }

    // ================================================================ maps by seed

    private static final Map<Long, LandMap> BY_SEED = new ConcurrentHashMap<>();
    private static final Map<Long, LandMap> BY_LEVEL_SEED = new ConcurrentHashMap<>();

    /** The map for a land seed (remembered: building one is cheap, but its plans are worth keeping). */
    public static LandMap of(long landSeed) {
        if (BY_SEED.size() > 8) {
            BY_SEED.clear();
        }
        return BY_SEED.computeIfAbsent(landSeed, LandMap::new);
    }

    /** Remembers which map a world (by its level seed) uses, for code that only knows the level seed. */
    public static void bind(long levelSeed, LandMap map) {
        if (BY_LEVEL_SEED.size() > 8) {
            BY_LEVEL_SEED.clear();
        }
        BY_LEVEL_SEED.put(levelSeed, map);
    }

    /** The map bound to a level seed, or null (not a NOIRM world). */
    public static LandMap forLevelSeed(long levelSeed) {
        return BY_LEVEL_SEED.get(levelSeed);
    }

    /** Every settlement and road the plans of the lands around (x, z) hold (for tests and travellers). */
    public List<LandPlan> plansAround(int x, int z) {
        return planner.plansAround(x, z);
    }

    /** Every settlement within {@code reach} blocks of (x, z), as far as this map plans together. */
    public List<Settlement> settlementsNear(int x, int z, int reach) {
        List<Settlement> list = new java.util.ArrayList<>();
        for (LandPlan plan : plansAround(x, z)) {
            for (Settlement s : plan.settlements) {
                if (s.distanceTo(x, z) <= reach) {
                    list.add(s);
                }
            }
        }
        return list;
    }

    /** Other ways to make a map from a land seed, by the name a world's terrain recipe gives ({@code "map"}); Senrigan adds its own. */
    public static final Map<String, java.util.function.LongFunction<LandMap>> MAKERS = new ConcurrentHashMap<>(Map.of("classic", LandMap::of));

    public LandPlanner planner() {
        return planner;
    }
}
