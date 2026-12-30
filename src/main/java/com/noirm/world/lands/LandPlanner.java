package com.noirm.world.lands;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Plans each land: where its hidden village, towns, outposts and border checkpoints go, and the roads
 * that link them (and the neighbouring lands).
 *
 * <h2>The rules</h2>
 * <ul>
 *   <li><b>Hidden village:</b> one per great land, near its middle and well away from its borders, on
 *   the least uneven of a few dozen candidate spots. The ground is then levelled for it (see
 *   {@link LandMap}), so the site never fails.</li>
 *   <li><b>Mount Myōboku:</b> {@link #MYOBOKU_CHANCE} of great lands hold one, far from their hidden
 *   village and their borders, with the elders' seat in its middle.</li>
 *   <li><b>Towns</b> ({@link #TOWNS} or more) and <b>outposts</b> ({@link #OUTPOSTS} or more) are
 *   scattered over the land, kept apart from each other, off rivers and away from borders.</li>
 *   <li><b>Checkpoints:</b> the road from a hidden village to each neighbour's crosses the border at
 *   one point; each side guards it with a checkpoint outpost {@link #CHECKPOINT_OFFSET} blocks in.</li>
 *   <li><b>Roads:</b> the shortest network joining every place (a minimum spanning tree), plus a
 *   direct road from the hidden village to every town; each road winds a little. Neutral lands
 *   join their neighbours by a road to each one's nearest place.</li>
 * </ul>
 *
 * <p>The plans use only the land map's {@link LandMap#base base} columns (never the finished ones,
 * which the plans themselves shape), so working one out never needs itself.
 */
public class LandPlanner {
    public static final double MYOBOKU_CHANCE = 0.3;
    public static final int TOWNS = 12, OUTPOSTS = 150;
    public static final int CHECKPOINT_OFFSET = 110;
    /** Room kept between places (blocks). */
    public static final int TOWN_GAP = 480, OUTPOST_GAP = 190;

    private final LandMap map;
    private final Map<Long, Settlement> capitals = new ConcurrentHashMap<>();
    private final Map<Long, LandPlan> plans = new ConcurrentHashMap<>();
    private final Map<Long, LandPlan> neutralPlans = new ConcurrentHashMap<>();
    private final Map<Long, Optional<Crossing>> crossings = new ConcurrentHashMap<>();

    protected LandPlanner(LandMap map) {
        this.map = map;
    }

    /**
     * Where the road between two neighbouring lands' hidden villages crosses their border
     * ({@code x}, {@code z}), and the line it follows (from {@code a}'s hidden village to {@code b}'s).
     */
    public record Crossing(long a, long b, double x, double z, double ax, double az, double bx, double bz) {
        /** Distance from (px, pz) to the line between the two hidden villages. */
        public double distanceToLine(double px, double pz) {
            return Math.sqrt(Road.segment(px, pz, ax, az, bx, bz));
        }

        /** Unit vector from a's hidden village toward b's. */
        double[] direction() {
            double dx = bx - ax, dz = bz - az, len = Math.hypot(dx, dz);
            return new double[] {dx / len, dz / len};
        }
    }

    private static <K, V> void bound(Map<K, V> cache, int max) {
        if (cache.size() > max) {
            cache.clear();
        }
    }

    // ================================================================ the hidden village

    /** A great land's hidden village. */
    public Settlement capital(long land) {
        Settlement s = capitals.get(land);
        if (s != null) {
            return s;
        }
        bound(capitals, 4096);
        s = findCapital(land);
        capitals.put(land, s);
        return s;
    }

    private Settlement findCapital(long land) {
        int gx = LandMap.idX(land), gz = LandMap.idZ(land);
        LandKind kind = map.kindOf(gx, gz);
        double sx = map.siteX(gx, gz), sz = map.siteZ(gx, gz);
        double turn = LandMap.unit(map.hash(gx, gz, 61)) * Math.PI * 2;
        int bestX = 0, bestZ = 0;
        double bestScore = Double.MAX_VALUE;
        for (int ring = 0; ring <= 780; ring += 260) {
            int n = ring == 0 ? 1 : 8;
            for (int k = 0; k < n; k++) {
                double angle = turn + k * Math.PI * 2 / n;
                int px = mid(sx + ring * Math.cos(angle)), pz = mid(sz + ring * Math.sin(angle));
                LandMap.Column c = map.base(px, pz);
                if (c.land != land || c.edge < 700 || c.has(LandMap.RIVER)) {
                    continue;
                }
                double score = roughness(px, pz, 120) + ring * 0.012 + (kind == LandKind.WATER && c.height < 60 ? 8 : 0);
                if (score < bestScore) {
                    bestScore = score;
                    bestX = px;
                    bestZ = pz;
                }
            }
        }
        if (bestScore == Double.MAX_VALUE) {
            bestX = mid(sx);
            bestZ = mid(sz);
        }
        int y = level(kind, SettlementRole.CAPITAL, bestX, bestZ);
        int facing = (int) (LandMap.unit(map.hash(gx, gz, 62)) * 4);
        return new Settlement(SettlementRole.CAPITAL, bestX, bestZ, y, kind, land, facing);
    }

    /** The height a site is levelled to: the land's average there, kept dry and below the peaks. */
    private int level(LandKind kind, SettlementRole role, int x, int z) {
        double sum = map.base(x, z).height * 2;
        int n = 2;
        int r = Math.min(role.flat, 120);
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3;
            sum += map.base((int) (x + r * Math.cos(a)), (int) (z + r * Math.sin(a))).height;
            n++;
        }
        int y = (int) Math.round(sum / n);
        int min = kind == LandKind.WATER ? 67 : 66;
        int max = kind == LandKind.LIGHTNING ? 150 : 130;
        return Math.max(min, Math.min(max, y));
    }

    /** How much the land rises and falls around (x, z) (the highest minus the lowest of seven samples). */
    private double roughness(int x, int z, int r) {
        double lo = map.base(x, z).height, hi = lo;
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3;
            double h = map.base((int) (x + r * Math.cos(a)), (int) (z + r * Math.sin(a))).height;
            lo = Math.min(lo, h);
            hi = Math.max(hi, h);
        }
        return hi - lo;
    }

    /** The middle block of the chunk holding x. */
    static int mid(double x) {
        return (((int) Math.floor(x)) & ~15) + 8;
    }

    // ================================================================ crossings

    /** Where the road between two great lands crosses their border, or null if they aren't neighbours joined by one. */
    public Crossing crossing(long a, long b) {
        if (a == b || LandMap.isNeutral(a) || LandMap.isNeutral(b)) {
            return null;
        }
        long lo = Math.min(a, b), hi = Math.max(a, b);
        long key = LandMap.mix(lo * 31 + hi);
        Optional<Crossing> c = crossings.get(key);
        if (c == null) {
            bound(crossings, 8192);
            c = Optional.ofNullable(findCrossing(lo, hi));
            crossings.put(key, c);
        }
        return c.orElse(null);
    }

    private Crossing findCrossing(long a, long b) {
        int ax = LandMap.idX(a), az = LandMap.idZ(a), bx = LandMap.idX(b), bz = LandMap.idZ(b);
        if (Math.abs(ax - bx) > 1 || Math.abs(az - bz) > 1) {
            return null;
        }
        // Neighbours: the land points' midpoint is nearest to one of the two.
        double mx = (map.siteX(ax, az) + map.siteX(bx, bz)) / 2, mz = (map.siteZ(ax, az) + map.siteZ(bx, bz)) / 2;
        double da = Math.hypot(mx - map.siteX(ax, az), mz - map.siteZ(ax, az));
        for (int i = Math.min(ax, bx) - 1; i <= Math.max(ax, bx) + 1; i++) {
            for (int j = Math.min(az, bz) - 1; j <= Math.max(az, bz) + 1; j++) {
                if ((i == ax && j == az) || (i == bx && j == bz)) {
                    continue;
                }
                if (Math.hypot(mx - map.siteX(i, j), mz - map.siteZ(i, j)) < da - 1) {
                    return null;
                }
            }
        }
        Settlement ca = capital(a), cb = capital(b);
        double len = Math.hypot(cb.x() - ca.x(), cb.z() - ca.z());
        int steps = (int) (len / 16);
        double lastT = 0;
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            LandMap.Column c = map.base((int) LandMap.lerp(ca.x(), cb.x(), t), (int) LandMap.lerp(ca.z(), cb.z(), t));
            if (c.land == a) {
                lastT = t;
                continue;
            }
            if (c.land != b) {
                return null; // a neutral land or a third land lies between: no direct road
            }
            double lo = lastT, hi = t;
            for (int k = 0; k < 6; k++) {
                double m = (lo + hi) / 2;
                LandMap.Column mc = map.base((int) LandMap.lerp(ca.x(), cb.x(), m), (int) LandMap.lerp(ca.z(), cb.z(), m));
                if (mc.land == a) {
                    lo = m;
                } else {
                    hi = m;
                }
            }
            double m = (lo + hi) / 2;
            return new Crossing(a, b, LandMap.lerp(ca.x(), cb.x(), m), LandMap.lerp(ca.z(), cb.z(), m), ca.x(), ca.z(), cb.x(), cb.z());
        }
        return null;
    }

    /** The checkpoint {@code land} keeps where its road to the other land crosses the border. */
    private Settlement checkpoint(long land, Crossing c) {
        double[] dir = c.direction();
        double sign = land == c.a() ? -1 : 1; // step back toward our own hidden village
        LandKind kind = map.kindOf(land);
        for (int back : new int[] {CHECKPOINT_OFFSET, 140, 85}) {
            int px = mid(c.x() + sign * dir[0] * back), pz = mid(c.z() + sign * dir[1] * back);
            if (map.base(px, pz).land == land) {
                return new Settlement(SettlementRole.CHECKPOINT, px, pz, level(kind, SettlementRole.CHECKPOINT, px, pz), kind, land,
                        facingToward(c.x() - px, c.z() - pz));
            }
        }
        return null;
    }

    static int facingToward(double dx, double dz) {
        double a = Math.atan2(dz, dx);
        return Math.floorMod((int) Math.round(a / (Math.PI / 2)), 4);
    }

    // ================================================================ great lands

    /** A land's plan (a great land's, or a neutral land's for a neutral id). */
    public LandPlan plan(long land) {
        if (LandMap.isNeutral(land)) {
            return neutralPlan(land);
        }
        LandPlan p = plans.get(land);
        if (p != null) {
            return p;
        }
        bound(plans, 512);
        p = makePlan(land);
        LandPlan prior = plans.putIfAbsent(land, p);
        return prior != null ? prior : p;
    }

    private LandPlan makePlan(long land) {
        int gx = LandMap.idX(land), gz = LandMap.idZ(land);
        LandKind kind = map.kindOf(gx, gz);
        double sx = map.siteX(gx, gz), sz = map.siteZ(gx, gz);
        Settlement capital = capital(land);
        List<Settlement> all = new ArrayList<>();
        all.add(capital);

        // Mount Myōboku: far from the hidden village and the borders.
        LandPlan.Myoboku myoboku = null;
        if (LandMap.unit(map.hash(gx, gz, 41)) < MYOBOKU_CHANCE) {
            int radius = 600 + (int) (LandMap.unit(map.hash(gx, gz, 42)) * 250);
            double turn = LandMap.unit(map.hash(gx, gz, 43)) * Math.PI * 2;
            double bestEdge = radius + 250;
            for (int k = 0; k < 8; k++) {
                double a = turn + k * Math.PI / 4;
                int px = mid(sx + 1500 * Math.cos(a)), pz = mid(sz + 1500 * Math.sin(a));
                LandMap.Column c = map.base(px, pz);
                if (c.land != land || c.edge < bestEdge || capital.distanceTo(px, pz) < radius + 760) {
                    continue;
                }
                bestEdge = c.edge;
                myoboku = new LandPlan.Myoboku(px, pz, radius);
            }
            if (myoboku != null) {
                all.add(new Settlement(SettlementRole.ELDERS, myoboku.x(), myoboku.z(), 76, kind, land, facingToward(capital.x() - myoboku.x(),
                        capital.z() - myoboku.z())));
            }
        }

        List<Road> roads = new ArrayList<>();
        List<Settlement> checkpoints = new ArrayList<>();
        // Checkpoints, where the roads to the neighbours cross the borders.
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                if (i == 0 && j == 0) {
                    continue;
                }
                long other = LandMap.greatId(gx + i, gz + j);
                Crossing c = crossing(land, other);
                if (c == null) {
                    continue;
                }
                Settlement mine = checkpoint(land, c);
                if (mine == null) {
                    continue;
                }
                all.add(mine);
                checkpoints.add(mine);
                if (land < other) {
                    Settlement theirs = checkpoint(other, c);
                    if (theirs != null) {
                        roads.add(road(mine, theirs, 5));
                    }
                }
            }
        }

        RandomSource random = new XoroshiroRandomSource(map.hash(gx, gz, 51));
        // Towns.
        int towns = TOWNS + random.nextInt(4);
        List<Settlement> townList = new ArrayList<>();
        for (int i = 0; i < 300 && townList.size() < towns; i++) {
            int[] p = scatter(random, sx, sz, 2000);
            LandMap.Column c = map.base(p[0], p[1]);
            if (c.land != land || c.edge < 300 || c.has(LandMap.RIVER) || near(myoboku, p, 220) || capital.distanceTo(p[0], p[1]) < 720
                    || tooClose(townList, p, TOWN_GAP) || tooClose(checkpoints, p, 300) || (kind == LandKind.WATER && i < 150 && c.height < 61)) {
                continue;
            }
            townList.add(new Settlement(SettlementRole.TOWN, p[0], p[1], level(kind, SettlementRole.TOWN, p[0], p[1]), kind, land,
                    facingToward(capital.x() - p[0], capital.z() - p[1])));
        }
        all.addAll(townList);
        // Outposts.
        int outposts = OUTPOSTS + random.nextInt(21);
        List<Settlement> outpostList = new ArrayList<>();
        for (int i = 0; i < 2000 && outpostList.size() < outposts; i++) {
            int[] p = scatter(random, sx, sz, 2100);
            LandMap.Column c = map.base(p[0], p[1]);
            if (c.land != land || c.edge < 180 || c.has(LandMap.RIVER) || near(myoboku, p, 120) || capital.distanceTo(p[0], p[1]) < 460
                    || tooClose(townList, p, 230) || tooClose(outpostList, p, OUTPOST_GAP)
                    || tooClose(checkpoints, p, OUTPOST_GAP)) {
                continue;
            }
            outpostList.add(new Settlement(SettlementRole.OUTPOST, p[0], p[1], level(kind, SettlementRole.OUTPOST, p[0], p[1]), kind, land,
                    random.nextInt(4)));
        }
        all.addAll(outpostList);

        // Roads: a spanning tree over every place, plus the hidden village's road to each town.
        roads.addAll(network(all));
        for (Settlement town : townList) {
            if (!linked(roads, capital, town) && capital.distanceTo(town.x(), town.z()) < 1900) {
                roads.add(road(capital, town, 5));
            }
        }
        return new LandPlan(land, kind, capital, all, roads, myoboku);
    }

    // ================================================================ neutral lands

    /** A neutral land's plan: a town in its middle, two or three outposts, and roads to its neighbours. */
    public LandPlan neutralPlan(long id) {
        LandPlan p = neutralPlans.get(id);
        if (p != null) {
            return p;
        }
        bound(neutralPlans, 512);
        p = makeNeutralPlan(id);
        LandPlan prior = neutralPlans.putIfAbsent(id, p);
        return prior != null ? prior : p;
    }

    private LandPlan makeNeutralPlan(long id) {
        int cx = LandMap.idX(id), cz = LandMap.idZ(id);
        LandMap.Neutral n = map.neutral(cx, cz);
        List<Settlement> all = new ArrayList<>();
        List<Road> roads = new ArrayList<>();
        if (n == null) {
            return new LandPlan(id, LandKind.NEUTRAL, null, all, roads, null);
        }
        RandomSource random = new XoroshiroRandomSource(map.hash(cx, cz, 71));
        int tx = mid(n.x()), tz = mid(n.z());
        Settlement town = new Settlement(SettlementRole.TOWN, tx, tz, level(LandKind.NEUTRAL, SettlementRole.TOWN, tx, tz), LandKind.NEUTRAL, id,
                random.nextInt(4));
        all.add(town);
        int outposts = 2 + random.nextInt(2);
        double turn = random.nextDouble() * Math.PI * 2;
        for (int k = 0; k < outposts; k++) {
            double a = turn + k * Math.PI * 2 / outposts;
            int px = mid(n.x() + n.radius() * 0.55 * Math.cos(a)), pz = mid(n.z() + n.radius() * 0.55 * Math.sin(a));
            if (map.base(px, pz).land != id) {
                continue;
            }
            Settlement o = new Settlement(SettlementRole.OUTPOST, px, pz, level(LandKind.NEUTRAL, SettlementRole.OUTPOST, px, pz), LandKind.NEUTRAL,
                    id, random.nextInt(4));
            all.add(o);
            roads.add(road(town, o, 4));
        }
        // A road to each neighbouring great land's nearest place.
        for (int i = -1; i <= 0; i++) {
            for (int j = -1; j <= 0; j++) {
                LandPlan neighbour = plan(LandMap.greatId(cx + i, cz + j));
                Settlement best = null;
                double bestD = 2600;
                for (Settlement s : neighbour.settlements) {
                    if (s.role() == SettlementRole.ELDERS) {
                        continue;
                    }
                    double d = town.distanceTo(s.x(), s.z());
                    if (d < bestD) {
                        bestD = d;
                        best = s;
                    }
                }
                if (best != null) {
                    roads.add(road(town, best, 4));
                }
            }
        }
        return new LandPlan(id, LandKind.NEUTRAL, null, all, roads, null);
    }

    // ================================================================ roads

    private static boolean linked(List<Road> roads, Settlement a, Settlement b) {
        for (Road r : roads) {
            if ((r.from == a && r.to == b) || (r.from == b && r.to == a)) {
                return true;
            }
        }
        return false;
    }

    /** The shortest network joining every place (Prim's minimum spanning tree). */
    private List<Road> network(List<Settlement> places) {
        List<Road> roads = new ArrayList<>();
        int n = places.size();
        if (n < 2) {
            return roads;
        }
        boolean[] in = new boolean[n];
        double[] best = new double[n];
        int[] from = new int[n];
        java.util.Arrays.fill(best, Double.MAX_VALUE);
        best[0] = 0;
        for (int step = 0; step < n; step++) {
            int u = -1;
            for (int i = 0; i < n; i++) {
                if (!in[i] && (u < 0 || best[i] < best[u])) {
                    u = i;
                }
            }
            in[u] = true;
            if (step > 0) {
                Settlement a = places.get(from[u]), b = places.get(u);
                roads.add(road(a, b, width(a, b)));
            }
            Settlement su = places.get(u);
            for (int v = 0; v < n; v++) {
                if (!in[v]) {
                    double d = su.distanceTo(places.get(v).x(), places.get(v).z());
                    if (d < best[v]) {
                        best[v] = d;
                        from[v] = u;
                    }
                }
            }
        }
        return roads;
    }

    private static int width(Settlement a, Settlement b) {
        SettlementRole ra = a.role(), rb = b.role();
        if (ra == SettlementRole.CAPITAL || rb == SettlementRole.CAPITAL || ra == SettlementRole.CHECKPOINT || rb == SettlementRole.CHECKPOINT) {
            return 5;
        }
        if (ra == SettlementRole.ELDERS || rb == SettlementRole.ELDERS) {
            return 2;
        }
        if (ra == SettlementRole.TOWN || rb == SettlementRole.TOWN) {
            return 4;
        }
        return 3;
    }

    /** A gently winding road from a to b (the same for the same two places). */
    Road road(Settlement a, Settlement b, int width) {
        double len = a.distanceTo(b.x(), b.z());
        int n = Math.max(1, (int) Math.round(len / 72));
        double dx = (b.x() - a.x()) / len, dz = (b.z() - a.z()) / len;
        double amp = Math.min(70, len * 0.1);
        long h = map.hash(Math.min(a.chunkKey(), b.chunkKey()), Math.max(a.chunkKey(), b.chunkKey()), 81);
        double u1 = LandMap.unit(h) * 2 - 1, u2 = LandMap.unit(LandMap.mix(h)) * 2 - 1;
        int[] xs = new int[n + 1], zs = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            double t = (double) i / n;
            double wobble = amp * (0.65 * u1 * Math.sin(Math.PI * t) + 0.35 * u2 * Math.sin(2 * Math.PI * t))
                    + (i > 0 && i < n ? 9 * (LandMap.unit(LandMap.mix(h + i)) - 0.5) : 0);
            xs[i] = (int) Math.round(LandMap.lerp(a.x(), b.x(), t) - dz * wobble);
            zs[i] = (int) Math.round(LandMap.lerp(a.z(), b.z(), t) + dx * wobble);
        }
        return new Road(xs, zs, width, a, b);
    }

    // ================================================================ lookups

    private static int[] scatter(RandomSource random, double sx, double sz, double radius) {
        double a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble()) * radius;
        return new int[] {mid(sx + r * Math.cos(a)), mid(sz + r * Math.sin(a))};
    }

    private static boolean near(LandPlan.Myoboku m, int[] p, int margin) {
        return m != null && Math.hypot(p[0] - m.x(), p[1] - m.z()) < m.radius() + margin;
    }

    private static boolean tooClose(List<Settlement> list, int[] p, int gap) {
        for (Settlement s : list) {
            if (s.distanceTo(p[0], p[1]) < gap) {
                return true;
            }
        }
        return false;
    }

    /** The plans whose settlements or roads may reach (x, z): its great land, the next one over and any neutral land near. */
    public List<LandPlan> plansAround(int x, int z) {
        LandMap.Column c = map.base(x, z);
        List<LandPlan> list = new ArrayList<>(3);
        list.add(plan(c.great));
        if (c.edge < 400) {
            list.add(plan(c.other));
        }
        LandMap.Neutral n = map.neutral(Math.round((float) ((double) x / LandMap.CELL)), Math.round((float) ((double) z / LandMap.CELL)));
        if (n != null && Math.hypot(x - n.x(), z - n.z()) < n.radius() + 2900) {
            list.add(neutralPlan(n.id()));
        }
        return list;
    }

    /** The settlement of {@code role} whose middle is in chunk (cx, cz), or null. */
    public Settlement settlementAt(SettlementRole role, int cx, int cz) {
        for (LandPlan p : plansAround((cx << 4) + 8, (cz << 4) + 8)) {
            Settlement s = p.at(cx, cz);
            if (s != null && s.role() == role) {
                return s;
            }
        }
        return null;
    }

    /** The first settlement of {@code role} whose chunk lies in the square of {@code size} chunks from chunk (cx, cz), or null. */
    public Settlement settlementInSquare(SettlementRole role, int cx, int cz, int size) {
        int x0 = cx << 4, z0 = cz << 4, w = size << 4;
        java.util.Set<LandPlan> seen = new java.util.LinkedHashSet<>();
        for (int[] p : new int[][] {{0, 0}, {w, 0}, {0, w}, {w, w}, {w / 2, w / 2}}) {
            seen.addAll(plansAround(x0 + p[0], z0 + p[1]));
        }
        for (LandPlan plan : seen) {
            for (Settlement s : plan.settlements) {
                if (s.role() == role && s.chunkX() >= cx && s.chunkX() < cx + size && s.chunkZ() >= cz && s.chunkZ() < cz + size) {
                    return s;
                }
            }
        }
        return null;
    }
}
