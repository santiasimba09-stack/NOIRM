package com.senrigan.world;

import com.noirm.world.lands.LandKind;
import com.noirm.world.lands.LandMap;
import com.noirm.world.lands.LandPlan;
import com.noirm.world.lands.LandPlanner;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;
import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Planner;
import com.senrigan.atlas.Region;
import com.senrigan.atlas.Wonder;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The new land as NOIRM sees it: villages, roads, cards and birthplaces ask this map the same questions they ask the old one.
 * The world is square tiles of 32 km, each worked out once (a few seconds, in the background when somebody comes near).
 */
public final class AtlasMap extends LandMap {
    /** How a world's settings name the map they use: the first make of land, and the one worlds get since 0.68.0 ({@link Atlas#make}). */
    public static final String KIND = "senrigan", KIND_2 = "senrigan2";
    /** A tile takes about 70 MB, so only the last maps asked for stay (rolling worlds on Create World makes one each). */
    private static final int MAPS_KEPT = 2;
    private record Name(long seed, int make) {}

    private static final Map<Name, AtlasMap> MAPS = new java.util.LinkedHashMap<>(8, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Name, AtlasMap> eldest) {
            return size() > MAPS_KEPT;
        }
    };

    private final Map<Long, CompletableFuture<Tile>> tiles = new ConcurrentHashMap<>();
    private final Plans plans = new Plans(this);

    /** The map of a land seed; the last few are kept. */
    public static AtlasMap of(long seed, int make) {
        synchronized (MAPS) {
            return MAPS.computeIfAbsent(new Name(seed, make), n -> new AtlasMap(seed, make));
        }
    }

    public final int make;

    private AtlasMap(long seed, int make) {
        super(seed);
        this.make = make;
        com.senrigan.Senrigan.LOG.info("Senrigan land seed {}, make {}", seed, make);
    }

    // ================================================================ tiles

    private static int tile(int v) {
        return Math.floorDiv(v + Atlas.SIZE / 2, Atlas.SIZE);
    }

    private CompletableFuture<Tile> ask(int tx, int tz) {
        return tiles.computeIfAbsent((long) tx << 32 | tz & 0xFFFFFFFFL, k -> {
            CompletableFuture<Tile> made = new CompletableFuture<>();
            Thread t = new Thread(() -> {
                try {
                    made.complete(new Tile(seed(), tx, tz, make));
                } catch (Throwable e) {
                    com.senrigan.Senrigan.LOG.error("The map of tile {}, {} could not be made", tx, tz, e);
                    made.completeExceptionally(e);
                }
            }, "Senrigan map " + tx + "," + tz);
            t.setDaemon(true);
            t.start();
            return made;
        });
    }

    /** Each thread's last tile; weakly, so a sleeping worker doesn't hold on to one that was let go. */
    private final ThreadLocal<WeakReference<Tile>> last = new ThreadLocal<>();

    /** Seconds, told by {@link #breathe}. */
    static int now;
    /** A tile nobody asked for in this many seconds is let go; it is worked out again the same when somebody comes back. */
    private static final int IDLE = 150;

    /** Every tick, on any side: lets go of tiles nobody needs (they take 20 MB each). */
    public static void breathe() {
        int t = (int) (System.nanoTime() / 1_000_000_000L);
        if (t == now) {
            return;
        }
        now = t;
        if (t % 10 != 0) {
            return;
        }
        synchronized (MAPS) {
            for (AtlasMap map : MAPS.values()) {
                if (map.tiles.values().removeIf(f -> f.isDone() && !f.isCompletedExceptionally() && t - f.join().used > IDLE) && map.tiles.isEmpty()) {
                    java.util.Arrays.fill(map.kept, null);
                }
            }
        }
    }

    /** The tile holding a block; waits for it the first time. */
    public Tile tileAt(int x, int z) {
        WeakReference<Tile> w = last.get();
        Tile t = w == null ? null : w.get();
        if (t != null && x >= t.ox && z >= t.oz && x < t.ox + Atlas.SIZE && z < t.oz + Atlas.SIZE) {
            if (t.used != now) {
                t.used = now;
            }
            return t;
        }
        t = ask(tile(x), tile(z)).join();
        t.used = now;
        last.set(new WeakReference<>(t));
        return t;
    }

    /** The tile a land lies in. */
    public Tile tileOf(long land) {
        Tile t = ask((int) (land >>> 40) - 0x4000, (int) (land >>> 16 & 0xFFFFFF) - 0x4000).join();
        t.used = now;
        return t;
    }

    /** Whether the tile holding a block is worked out already; asks for it when it isn't. */
    public boolean ready(int x, int z) {
        CompletableFuture<Tile> t = ask(tile(x), tile(z));
        return t.isDone();
    }

    /** Whether a spot lies {@code edge} blocks or more inside a tile. */
    boolean tileHolds(Tile t, int x, int z, int edge) {
        return x >= t.ox + edge && z >= t.oz + edge && x < t.ox + Atlas.SIZE - edge && z < t.oz + Atlas.SIZE - edge;
    }

    /** The small places of the land. */
    public final Nooks nooks = new Nooks(this);
    /** Its great caves. */
    public final Deeps deeps = new Deeps(this);

    // ================================================================ columns

    private static final int KEPT = 1 << 15;
    /** Shared by all threads: a spot never changes once made, so at worst two threads make the same one. */
    private final Spot[] kept = new Spot[KEPT];
    private final ThreadLocal<Ground.Spot> scratch = ThreadLocal.withInitial(Ground.Spot::new);

    @Override
    public Spot column(int x, int z) {
        Spot[] cache = kept;
        int h = x * 0x9E3779B1 ^ z * 0x85EBCA77, k = (h ^ h >>> 15) & KEPT - 1;
        Spot s = cache[k];
        if (s == null || s.x != x || s.z != z) {
            cache[k] = s = make(x, z);
        }
        return s;
    }

    @Override
    public Column base(int x, int z) {
        return column(x, z);
    }

    private Spot make(int x, int z) {
        Tile t = tileAt(x, z);
        double px = x - t.ox + .5, pz = z - t.oz + .5;
        Ground.Spot g = t.ground.at(px, pz, scratch.get());
        Region here = t.atlas.regions[g.own.region];
        double[] out = {g.h, g.smooth, g.jag};
        for (Wonder w : t.plan.wonders) {
            double dx = px - w.x, dz = pz - w.z;
            if (Math.abs(dx) < w.radius && Math.abs(dz) < w.radius) {
                Shapes.shape(w, dx, dz, out, g);
            }
        }
        nooks.shape(x, z, out, g);
        int is = g.flags;
        if (road(t, px, pz, g, out)) {
            is |= Spot.ROAD;
        }
        int[] flags = {0};
        levelSites(t.planNear(x, z), x, z, out, flags);
        double height = out[0];
        int water = g.water;
        if ((flags[0] & SITE) != 0 && water != Ground.DRY && height >= water) {
            is &= ~(Ground.RIVER | Ground.LAKE | Ground.FALL);
            water = Ground.DRY;
        }
        if (height < Atlas.SEA - .5 && water == Ground.DRY && (is & Shapes.HOLLOW) == 0) {
            is |= Ground.SEA;
            water = (int) Atlas.SEA - 1;
        } else if (height >= Atlas.SEA) {
            is &= ~Ground.SEA;
        }
        int f = flags[0];
        f |= (is & Ground.RIVER) != 0 ? RIVER : 0;
        f |= (is & Ground.LAKE) != 0 ? LAKE : 0;
        f |= (is & Ground.SEA) != 0 ? SEA : 0;
        f |= (is & Ground.CANYON) != 0 ? CANYON : 0;
        f |= (is & Ground.MESA) != 0 ? MESA : 0;
        f |= (is & Ground.PEAK) != 0 ? PEAK : 0;
        f |= (is & Shapes.MYOBOKU) != 0 ? MYOBOKU : 0;
        long land = Planner.landId(t.atlas, here.land), other = g.own.other < 0 ? land : Planner.landId(t.atlas, t.atlas.regions[g.own.other].land);
        return new Spot(x, z, height, out[1], out[2], land, here.kind, other, g.own.border, f, here.terrain,
                g.own.next < 0 ? here.terrain : t.atlas.regions[g.own.next].terrain, is, water, g.from, g.flowX, g.flowZ, g.half,
                (float) g.rough, (float) t.atlas.shore(px, pz), g.own.region, g.own.edge);
    }

    /** Cuts and fills the ground along a road so it climbs evenly. True on the road itself. */
    private static boolean road(Tile t, double x, double z, Ground.Spot g, double[] out) {
        float[] r = t.roadsNear(x, z);
        if (r == null) {
            return false;
        }
        double low = Tile.ROAD_REACH * Tile.ROAD_REACH, y = 0, width = 0;
        for (int i = 0; i < r.length; i += 7) {
            double ax = r[i], az = r[i + 1], dx = r[i + 3] - ax, dz = r[i + 4] - az, len = dx * dx + dz * dz;
            double k = len == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / len));
            double qx = ax + k * dx - x, qz = az + k * dz - z, d = qx * qx + qz * qz;
            if (d < low) {
                low = d;
                y = r[i + 2] + (r[i + 5] - r[i + 2]) * k;
                width = r[i + 6];
            }
        }
        if (width == 0) {
            return false;
        }
        double d = Math.sqrt(low) - width / 2;
        if (g.water == Ground.DRY && (g.flags & Ground.SEA) == 0) {
            double off = out[0] - y, bank = Math.min(Tile.ROAD_REACH - width, 3 + Math.abs(off) * 1.25), k = Atlas.smooth((d - 1) / bank);
            if (k < 1) {
                out[0] = y + off * k;
                out[1] += (12 - out[1]) * (1 - k);
                out[2] *= k;
            }
        }
        return d <= .5;
    }

    // ================================================================ lands and plans

    @Override
    public LandKind kindOf(long land) {
        return tileOf(land).atlas.regions[(int) (land & 0xFFFF)].kind;
    }

    @Override
    protected double roadGap(LandPlan plan, Settlement s, int x, int z) {
        return Atlas.smooth((tileAt(x, z).toRoad(x, z) - 4) / 14);
    }

    @Override
    public List<LandPlan> plansAround(int x, int z) {
        return List.of(tileAt(x, z).planNear(x, z));
    }

    @Override
    public List<Settlement> settlementsNear(int x, int z, int reach) {
        List<Settlement> list = new ArrayList<>();
        for (Settlement s : tileAt(x, z).plan.places) {
            if (Math.abs(s.x() - x) <= reach && Math.abs(s.z() - z) <= reach && s.distanceTo(x, z) <= reach) {
                list.add(s);
            }
        }
        return list;
    }

    @Override
    public LandPlanner planner() {
        return plans;
    }

    /** The planner's questions, answered from the tiles. */
    private static final class Plans extends LandPlanner {
        private final AtlasMap map;

        Plans(AtlasMap map) {
            super(map);
            this.map = map;
        }

        @Override
        public Settlement capital(long land) {
            return map.tileOf(land).plan.capitals[(int) (land & 0xFFFF)];
        }

        @Override
        public Crossing crossing(long a, long b) {
            return null;
        }

        @Override
        public List<LandPlan> plansAround(int x, int z) {
            return map.plansAround(x, z);
        }

        @Override
        public Settlement settlementAt(SettlementRole role, int cx, int cz) {
            Settlement s = map.tileAt(cx << 4, cz << 4).at(cx, cz);
            return s != null && s.role() == role ? s : null;
        }

        @Override
        public Settlement settlementInSquare(SettlementRole role, int cx, int cz, int size) {
            for (int j = 0; j < size; j++) {
                for (int i = 0; i < size; i++) {
                    Settlement s = settlementAt(role, cx + i, cz + j);
                    if (s != null) {
                        return s;
                    }
                }
            }
            return null;
        }
    }
}
