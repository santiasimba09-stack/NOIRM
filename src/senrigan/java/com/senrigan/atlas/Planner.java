package com.senrigan.atlas;

import com.noirm.world.lands.LandKind;
import com.noirm.world.lands.Road;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Where people live on a tile and how they get about: a hidden village for every great land on level ground well inside
 * it, a main town for every small one, towns and outposts over the rest, and roads that look for the easy way (round hills,
 * over passes, along valleys, few bridges) and join each other. Where a road enters another land, both sides keep a gate.
 * The one-time wonders and the scars of old wars take their places first, so nobody builds on them.
 */
public final class Planner {
    private static final int N = Atlas.N, CELL = Atlas.CELL;
    public static final int TOWN_GAP = 1250, OUTPOST_GAP = 470;

    private final Atlas atlas;
    private final Ground ground;
    private final Rand rand;
    private final long ox, oz;
    /** How hard each cell is to walk (blocks' worth a block), 0 where nobody can; and the water nobody builds on. */
    /** Scratch paper, let go once the plan stands. */
    private float[] cost = new float[N * N];
    private boolean[] wet = new boolean[N * N];
    private byte[] road = new byte[N * N];

    public final List<Settlement> places = new ArrayList<>();
    public final List<Way> ways = new ArrayList<>();
    public final List<Wonder> wonders = new ArrayList<>();
    /** Each great land's hidden village by its land's number (null for the others). */
    public final Settlement[] capitals;

    /** A road with the height of its ground at each point. */
    public static final class Way extends Road {
        public final float[] ys;

        Way(int[] xs, int[] zs, float[] ys, int width, Settlement from, Settlement to) {
            super(xs, zs, width, from, to);
            this.ys = ys;
        }
    }

    public Planner(Atlas atlas, Ground ground) {
        this.atlas = atlas;
        this.ground = ground;
        rand = new Rand(Rand.hash(atlas.seed, atlas.tx, atlas.tz, 6));
        ox = atlas.tx * (long) Atlas.SIZE - Atlas.SIZE / 2;
        oz = atlas.tz * (long) Atlas.SIZE - Atlas.SIZE / 2;
        capitals = new Settlement[atlas.lands];
        survey();
        boolean known = atlas.shape != 'U';
        if (known) {
            new Wonders(atlas, this, rand).place();
            for (Wonder w : wonders) {
                avoid(w);
                if (w.kind == Wonder.Kind.MYOBOKU) {
                    Settlement s = settle(SettlementRole.ELDERS, w.x, w.z, rand.below(4));
                    places.add(new Settlement(s.role(), s.x(), s.z(), w.y + 3, s.kind(), s.land(), s.facing()));
                }
            }
            for (int land = 0; land < atlas.lands; land++) {
                if (atlas.regions[land].kind.great()) {
                    capital(land);
                }
            }
        }
        List<Settlement> towns = new ArrayList<>();
        if (known) {
            for (int land = 0; land < atlas.lands; land++) {
                if (!atlas.regions[land].kind.great()) {
                    mainTown(land, towns);
                }
            }
        }
        scatter(SettlementRole.TOWN, known ? TOWN_GAP : 2600, 900, .16, towns);
        places.addAll(towns);
        List<Settlement> outposts = new ArrayList<>();
        scatter(SettlementRole.OUTPOST, known ? OUTPOST_GAP : 900, 520, .2, outposts);
        roads(towns, outposts);
        places.addAll(outposts);
        cost = null;
        wet = null;
        road = null;
        dist = null;
        from = null;
        mark = null;
        open = null;
        island = null;
    }

    // ================================================================ the ground, for walkers

    private void survey() {
        float[] h = atlas.height;
        java.util.stream.IntStream.range(1, N - 1).parallel().forEach(j -> {
            Rivers.Near near = new Rivers.Near();
            Ground.Spot spot = new Ground.Spot();
            for (int i = 1; i < N - 1; i++) {
                int k = j * N + i;
                if (atlas.shore[k] <= .004) {
                    continue;
                }
                double x = (i + .5) * CELL, z = (j + .5) * CELL;
                ground.at(x, z, spot);
                double slope = Math.hypot(h[k + 1] - h[k - 1], h[k + N] - h[k - N]) / (2 * CELL);
                double c = 1 + 14 * slope + 60 * slope * slope;
                if ((spot.flags & Ground.LAKE) != 0) {
                    c += 14;
                    wet[k] = true;
                } else if (atlas.rivers.near(x, z, near)) {
                    if (near.off < CELL * .6) {
                        c += 5 + near.half * .5;
                        wet[k] = true;
                    }
                } else if ((spot.flags & Ground.SEA) != 0) {
                    c += 8;
                    wet[k] = true;
                }
                if ((spot.flags & (Ground.TOWER | Ground.CANYON)) != 0 || spot.h - h[k] > 18) {
                    c += 5;
                }
                cost[k] = (float) c;
            }
        });
    }

    /** Roads go round a wonder, near enough to see it. */
    private void avoid(Wonder w) {
        float times = w.kind == Wonder.Kind.MYOBOKU ? 2.5f : w.kind == Wonder.Kind.SCAR ? 4 : 30;
        double r = w.radius + 30;
        for (double z = w.z - r; z <= w.z + r; z += CELL) {
            for (double x = w.x - r; x <= w.x + r; x += CELL) {
                if (Math.hypot(x - w.x, z - w.z) < r) {
                    cost[cell(x, z)] *= times;
                }
            }
        }
    }

    private static int cell(double x, double z) {
        return Math.max(0, Math.min(N - 1, (int) (z / CELL))) * N + Math.max(0, Math.min(N - 1, (int) (x / CELL)));
    }

    /** The middle block of the chunk holding a tile position. */
    private static int mid(double v) {
        return ((int) Math.floor(v) & ~15) + 8;
    }

    /** How uneven the ground is within {@code r}: highest less lowest, or a lot where there's water. */
    double uneven(double x, double z, double r, boolean waterCounts) {
        double lo = 1e9, hi = -1e9;
        int water = 0, all = 0;
        for (double ring = 0; ring <= r; ring += Math.max(24, r / 3)) {
            int n = ring == 0 ? 1 : 10;
            for (int i = 0; i < n; i++) {
                double a = i * 2 * Math.PI / n + ring, px = x + ring * Math.cos(a), pz = z + ring * Math.sin(a);
                double h = atlas.height(px, pz);
                lo = Math.min(lo, h);
                hi = Math.max(hi, h);
                all++;
                if (wet[cell(px, pz)] || atlas.shore(px, pz) < .01) {
                    water++;
                }
            }
        }
        return hi - lo + (waterCounts ? 160.0 * water / all : 0);
    }

    int level(double x, double z, double r) {
        double sum = 0;
        int n = 0;
        Ground.Spot s = new Ground.Spot();
        for (int i = 0; i < 13; i++) {
            double a = i * 2.4, d = r * Math.sqrt(i / 13.0);
            sum += ground.at(x + d * Math.cos(a), z + d * Math.sin(a), s).h;
            n++;
        }
        return (int) Math.max(Atlas.SEA + 3, Math.round(sum / n));
    }

    private Settlement settle(SettlementRole role, double x, double z, int facing) {
        int px = mid(x), pz = mid(z), r = atlas.regionAt(px, pz);
        LandKind kind = atlas.regions[r].kind;
        return new Settlement(role, (int) (px + ox), (int) (pz + oz), level(px, pz, Math.min(role.flat, 130)), kind, landId(atlas, atlas.regions[r].land), facing);
    }

    /** A land's id for the rest of NOIRM: its tile and number. */
    public static long landId(Atlas a, int land) {
        return ((a.tx + 0x4000L) << 40) | ((a.tz + 0x4000L) << 16) | land;
    }

    double free(double x, double z) {
        double d = 1e9;
        for (Wonder w : wonders) {
            d = Math.min(d, Math.hypot(w.x - x, w.z - z) - w.radius);
        }
        return d;
    }

    // ================================================================ villages

    private void capital(int land) {
        Region heart = atlas.regions[land];
        Atlas.Own own = new Atlas.Own();
        double best = 1e9, bx = heart.x, bz = heart.z;
        for (int i = 0; i < 1400; i++) {
            double d = i < 900 ? 3000 * Math.sqrt(rand.unit()) : 5200 * Math.sqrt(rand.unit()), a = rand.in(0, 2 * Math.PI);
            double x = heart.x + d * Math.cos(a), z = heart.z + d * Math.sin(a);
            if (x < 1500 || z < 1500 || x > Atlas.SIZE - 1500 || z > Atlas.SIZE - 1500 || atlas.shore(x, z) < .02) {
                continue;
            }
            atlas.own(x, z, own);
            if (atlas.regions[own.region].land != land) {
                continue;
            }
            double score = uneven(x, z, 330, true) + d * .004 + Math.max(0, 600 - own.border) * .15 + Math.max(0, 560 - free(x, z)) * .5
                    + (atlas.regions[own.region].terrain == Terrain.ELDER_FOREST ? 60 : 0) + 200 * atlas.rough(x, z);
            if (score < best) {
                best = score;
                bx = x;
                bz = z;
            }
        }
        Settlement s = settle(SettlementRole.CAPITAL, bx, bz, rand.below(4));
        s = new Settlement(s.role(), s.x(), s.z(), s.y(), heart.kind, landId(atlas, land), s.facing());
        capitals[land] = s;
        places.add(s);
    }

    private void mainTown(int land, List<Settlement> towns) {
        Region heart = atlas.regions[land];
        double best = 1e9, bx = 0, bz = 0;
        for (int i = 0; i < 400; i++) {
            double d = 1500 * Math.sqrt(rand.unit()), a = rand.in(0, 2 * Math.PI), x = heart.x + d * Math.cos(a), z = heart.z + d * Math.sin(a);
            if (atlas.shore(x, z) < .012 || atlas.regions[atlas.regionAt(x, z)].land != land || near(places, x, z, 1000) || free(x, z) < 160) {
                continue;
            }
            double score = uneven(x, z, 100, true) + d * .01;
            if (score < best) {
                best = score;
                bx = x;
                bz = z;
            }
        }
        if (best < 1e9) {
            towns.add(settle(SettlementRole.TOWN, bx, bz, rand.below(4)));
        }
    }

    private boolean near(List<Settlement> list, double x, double z, double gap) {
        double px = x + ox, pz = z + oz;
        for (Settlement s : list) {
            double dx = s.x() - px, dz = s.z() - pz;
            if (dx * dx + dz * dz < gap * gap) {
                return true;
            }
        }
        return false;
    }

    /** Darts over the land, each kept if its ground is level enough and nobody lives too near. */
    private void scatter(SettlementRole role, double gap, double fromCapital, double steep, List<Settlement> out) {
        double r = role.flat + role.blend * .5;
        int g = (int) (gap / Math.sqrt(2)), n = Atlas.SIZE / g + 1;
        Settlement[] grid = new Settlement[n * n];
        Atlas.Own own = new Atlas.Own();
        for (int i = 0; i < Atlas.SIZE / gap * (Atlas.SIZE / gap) * 22; i++) {
            double x = rand.in(600, Atlas.SIZE - 600), z = rand.in(600, Atlas.SIZE - 600);
            int k = cell(x, z);
            if (atlas.shore[k] < .012 || wet[k] || atlas.rough[k] > .45) {
                continue;
            }
            int gx = (int) (x / g), gz = (int) (z / g);
            boolean taken = false;
            for (int b = -2; b <= 2 && !taken; b++) {
                for (int a = -2; a <= 2; a++) {
                    int q = (gz + b) * n + gx + a;
                    if (gx + a >= 0 && gz + b >= 0 && gx + a < n && gz + b < n && grid[q] != null && grid[q].distanceTo(x + ox, z + oz) < gap) {
                        taken = true;
                        break;
                    }
                }
            }
            if (taken || near(places, x, z, role == SettlementRole.OUTPOST ? 330 : gap) && near(places, x, z, fromCapital) || free(x, z) < role.flat + 40) {
                continue;
            }
            if (role == SettlementRole.OUTPOST && nearRole(places, x, z)) {
                continue;
            }
            atlas.own(x, z, own);
            Terrain t = atlas.regions[own.region].terrain;
            if (t == Terrain.ELDER_FOREST && (role == SettlementRole.TOWN || own.edge > 500 || rand.unit() < .6) || rand.unit() > people(t)) {
                continue;
            }
            if (uneven(x, z, r, role == SettlementRole.TOWN) > (role == SettlementRole.TOWN ? 34 : 26)) {
                continue;
            }
            Settlement s = settle(role, x, z, rand.below(4));
            grid[gz * n + gx] = s;
            out.add(s);
        }
    }

    private boolean nearRole(List<Settlement> list, double x, double z) {
        for (Settlement s : list) {
            if (s.distanceTo(x + ox, z + oz) < (s.role() == SettlementRole.CAPITAL ? 560 : 260)) {
                return true;
            }
        }
        return false;
    }

    /** How much people like each country. */
    private static double people(Terrain t) {
        return switch (t) {
            case GREAT_DUNES, SALT_FLATS, STORM_PEAKS, FAR_ASH -> .35;
            case ELDER_FOREST -> .3;
            case ROCK_WASTES, RED_BADLANDS, MESAS, WIND_ROCKS, IRON_SNOW, FAR_SNOW, STONE_FOREST -> .6;
            default -> 1;
        };
    }

    // ================================================================ roads

    private float[] dist = new float[N * N];
    private int[] from = new int[N * N];
    private int stamp;
    private int[] mark = new int[N * N];
    private Queue open = new Queue();
    /** Which island each cell a walker can cross belongs to (0: none), so nobody looks for a way where there can't be one. */
    private int[] island;

    private void islands() {
        island = new int[N * N];
        int[] todo = new int[N * N];
        int id = 0;
        for (int s = 0; s < N * N; s++) {
            if (cost[s] == 0 || island[s] != 0) {
                continue;
            }
            int n = 0;
            island[s] = ++id;
            todo[n++] = s;
            while (n > 0) {
                int k = todo[--n];
                for (int d = 0; d < 8; d++) {
                    int q = k + DX[d] + DZ[d] * N;
                    if (q >= 0 && q < N * N && cost[q] != 0 && island[q] == 0) {
                        island[q] = id;
                        todo[n++] = q;
                    }
                }
            }
        }
    }

    /**
     * Lowest number first, in plain arrays. It moves things exactly as {@link java.util.PriorityQueue} does, so that of two equally good ways
     * the same one wins as in worlds made before there was this.
     */
    private static final class Queue {
        private long[] key = new long[4096];
        private int[] cell = new int[4096];
        int size;

        void add(long k, int c) {
            if (size == key.length) {
                key = Arrays.copyOf(key, size * 2);
                cell = Arrays.copyOf(cell, size * 2);
            }
            int at = size++;
            while (at > 0) {
                int up = at - 1 >>> 1;
                if (k >= key[up]) {
                    break;
                }
                key[at] = key[up];
                cell[at] = cell[up];
                at = up;
            }
            key[at] = k;
            cell[at] = c;
        }

        int poll() {
            int first = cell[0], n = --size, half = n >>> 1, at = 0, c = cell[n];
            long k = key[n];
            while (at < half) {
                int down = 2 * at + 1;
                if (down + 1 < n && key[down] > key[down + 1]) {
                    down++;
                }
                if (k <= key[down]) {
                    break;
                }
                key[at] = key[down];
                cell[at] = cell[down];
                at = down;
            }
            key[at] = k;
            cell[at] = c;
            return first;
        }
    }

    private void roads(List<Settlement> towns, List<Settlement> outposts) {
        islands();
        // Highways first: hidden village to hidden village, wherever there's land between them.
        List<Settlement> caps = new ArrayList<>();
        for (Settlement c : capitals) {
            if (c != null) {
                caps.add(c);
            }
        }
        link(caps, 5, 1e9, 3);
        List<Settlement> main = new ArrayList<>(caps);
        main.addAll(towns);
        link(main, 4, 5200, 3);
        gates(outposts);
        List<Settlement> all = new ArrayList<>(main);
        all.addAll(outposts);
        // Each outpost to the nearest road, or its nearest neighbour.
        outposts.sort(java.util.Comparator.comparingDouble(o -> o.distanceTo(0, 0)));
        for (Settlement o : outposts) {
            if (o.role() == SettlementRole.OUTPOST) {
                path(o, null, 3, 900);
            }
        }
    }

    /** Joins places by their nearest neighbours, shortest first, until everything that can be reached is. */
    private void link(List<Settlement> list, int width, double most, int each) {
        int n = list.size();
        List<double[]> pairs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Settlement a = list.get(i);
            double[][] d = new double[n][];
            int m = 0;
            for (int j = 0; j < n; j++) {
                double q = a.distanceTo(list.get(j).x(), list.get(j).z());
                if (j != i && q < most) {
                    d[m++] = new double[] {q, i, j};
                }
            }
            Arrays.sort(d, 0, m, java.util.Comparator.comparingDouble(q -> q[0]));
            for (int k = 0; k < Math.min(each + 3, m); k++) {
                if (d[k][1] < d[k][2] || k < each + 3) {
                    pairs.add(d[k]);
                }
            }
        }
        pairs.sort(java.util.Comparator.comparingDouble(q -> q[0]));
        int[] group = new int[n];
        for (int i = 0; i < n; i++) {
            group[i] = i;
        }
        for (double[] p : pairs) {
            int a = find(group, (int) p[1]), b = find(group, (int) p[2]);
            if (a == b) {
                continue;
            }
            if (path(list.get((int) p[1]), list.get((int) p[2]), width, p[0] * 2.2 + 600)) {
                group[a] = b;
            }
        }
    }

    private static int find(int[] g, int i) {
        while (g[i] != i) {
            i = g[i] = g[g[i]];
        }
        return i;
    }

    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DZ = {0, 0, 1, -1, 1, -1, 1, -1};

    /** The easiest way from a to b (or, without b, to any road), laid as a road where there isn't one yet. False when there's none. */
    private boolean path(Settlement a, Settlement b, int width, double reach) {
        int start = cell(a.x() - ox, a.z() - oz), goal = b == null ? -1 : cell(b.x() - ox, b.z() - oz);
        if (goal >= 0 && goal != start && !together(start, goal)) {
            return false;
        }
        stamp++;
        open.size = 0;
        float[] height = atlas.height;
        dist[start] = 0;
        from[start] = -1;
        mark[start] = stamp;
        open.add(0, start);
        int gx = goal < 0 ? 0 : goal % N, gz = goal < 0 ? 0 : goal / N, end = -1, seen = 0;
        double limit = reach / CELL * 3.2;
        while (open.size > 0 && seen++ < 260000) {
            int k = open.poll();
            if (k == goal || goal < 0 && road[k] != 0 && k != start) {
                end = k;
                break;
            }
            if (mark[k] == -stamp) {
                continue;
            }
            mark[k] = -stamp;
            float base = dist[k];
            for (int d = 0; d < 8; d++) {
                int q = k + DX[d] + DZ[d] * N;
                if (q < 0 || q >= N * N || cost[q] == 0 || mark[q] == -stamp) {
                    continue;
                }
                double rise = Math.abs(height[q] - height[k]) / CELL;
                double c = (d < 4 ? 1 : 1.4142) * ((cost[q] + cost[k]) * .5 + 40 * rise * rise) * (road[q] != 0 && road[k] != 0 ? .3 : 1);
                float t = (float) (base + c);
                if (t > limit) {
                    continue;
                }
                if (mark[q] != stamp || t < dist[q]) {
                    mark[q] = stamp;
                    dist[q] = t;
                    from[q] = k;
                    open.add(goal < 0 ? (long) ((t + 0.) * 1000) : rank(t, q % N - gx, q / N - gz), q);
                }
            }
        }
        if (end < 0) {
            return false;
        }
        int[] cells = new int[8192];
        int n = 0;
        for (int k = end; k >= 0 && n < cells.length; k = from[k]) {
            cells[n++] = k;
        }
        // Lay only the stretches that aren't roads yet, each tied to what it meets.
        int i = 0;
        while (i < n - 1) {
            while (i < n - 1 && road[cells[i]] != 0 && road[cells[i + 1]] != 0) {
                i++;
            }
            int s = i;
            while (i < n - 1 && !(road[cells[i]] != 0 && road[cells[i + 1]] != 0 && i > s)) {
                i++;
                if (road[cells[i]] != 0) {
                    break;
                }
            }
            if (i > s) {
                lay(cells, s, i, n, a, b, width);
            }
        }
        for (int j = 0; j < n; j++) {
            road[cells[j]] = (byte) Math.max(road[cells[j]], width);
        }
        return true;
    }

    /** Whether a way from a to b can exist at all. A place may itself stand where nobody walks: then what is round it counts. */
    private boolean together(int a, int b) {
        if (island[b] == 0) {
            return false;
        }
        if (island[a] != 0) {
            return island[a] == island[b];
        }
        for (int d = 0; d < 8; d++) {
            int q = a + DX[d] + DZ[d] * N;
            if (q >= 0 && q < N * N && island[q] == island[b]) {
                return true;
            }
        }
        return false;
    }

    /** How promising a cell is. A plain root does unless it lands within a hair of the next number, where the slow exact one decides as it always has. */
    private static long rank(float t, int dx, int dz) {
        double v = (t + .3 * Math.sqrt((double) dx * dx + (double) dz * dz)) * 1000;
        long n = (long) v;
        return v - n > 1e-6 && v - n < 1 - 1e-6 ? n : (long) ((t + .3 * Math.hypot(dx, dz)) * 1000);
    }

    private void lay(int[] cells, int s, int e, int n, Settlement a, Settlement b, int width) {
        int m = e - s + 1;
        double[] x = new double[m], z = new double[m];
        for (int i = 0; i < m; i++) {
            int k = cells[s + i];
            x[i] = point(k, 1);
            z[i] = point(k, 2);
        }
        if (s == 0 && b != null) {
            x[0] = b.x() - ox;
            z[0] = b.z() - oz;
        }
        if (e == n - 1) {
            x[m - 1] = a.x() - ox;
            z[m - 1] = a.z() - oz;
        }
        for (int pass = 0; pass < 3; pass++) {
            double px = x[0], pz = z[0];
            for (int i = 1; i < m - 1; i++) {
                double qx = x[i], qz = z[i];
                x[i] = (px + 2 * qx + x[i + 1]) / 4;
                z[i] = (pz + 2 * qz + z[i + 1]) / 4;
                px = qx;
                pz = qz;
            }
        }
        // Ground heights along it, evened out so a cart could climb.
        float[] y = new float[m];
        Ground.Spot spot = new Ground.Spot();
        for (int i = 0; i < m; i++) {
            ground.at(x[i], z[i], spot);
            y[i] = (float) Math.max(Atlas.SEA + 1, (spot.flags & (Ground.RIVER | Ground.LAKE)) != 0 ? spot.water + 2 : spot.h);
        }
        for (int pass = 0; pass < 4; pass++) {
            float p = y[0];
            for (int i = 1; i < m - 1; i++) {
                float q = y[i];
                y[i] = (p + 2 * q + y[i + 1]) / 4;
                p = q;
            }
        }
        int[] xs = new int[m], zs = new int[m];
        for (int i = 0; i < m; i++) {
            xs[i] = (int) Math.round(x[i] + ox);
            zs[i] = (int) Math.round(z[i] + oz);
        }
        ways.add(new Way(xs, zs, y, width, e == n - 1 ? a : null, s == 0 ? b : null));
    }

    private double point(int k, int salt) {
        double j = .6 * (Rand.unit(Rand.hash(atlas.seed, k, atlas.tx * 31L + atlas.tz, 40 + salt)) - .5);
        return ((salt == 1 ? k % N : k / N) + .5 + j) * CELL;
    }

    /** A gate on each side wherever a main road goes from one land into another. */
    private void gates(List<Settlement> out) {
        for (Way w : new ArrayList<>(ways)) {
            int last = -1;
            for (int i = 0; i < w.xs.length; i++) {
                int land = atlas.regions[atlas.regionAt(w.xs[i] - ox, w.zs[i] - oz)].land;
                if (last >= 0 && land != last) {
                    for (int side : new int[] {-1, 1}) {
                        int p = i + (side < 0 ? -4 : 3);
                        if (p < 1 || p >= w.xs.length - 1) {
                            continue;
                        }
                        double x = w.xs[p] - ox, z = w.zs[p] - oz;
                        if (atlas.regions[atlas.regionAt(x, z)].land != (side < 0 ? last : land) || wet[cell(x, z)] || atlas.shore(x, z) < .012
                                || near(out, x, z, 230) || near(places, x, z, 420) || free(x, z) < 90 || uneven(x, z, 40, false) > 24) {
                            continue;
                        }
                        double a = Math.atan2(w.zs[i] - w.zs[p], w.xs[i] - w.xs[p]);
                        out.add(settle(SettlementRole.CHECKPOINT, x, z, Math.floorMod((int) Math.round(a / (Math.PI / 2)), 4)));
                    }
                }
                last = land;
            }
        }
    }

    public long originX() {
        return ox;
    }

    public long originZ() {
        return oz;
    }

    boolean wetAt(double x, double z) {
        return wet[cell(x, z)];
    }

    Rand rand() {
        return rand;
    }
}
