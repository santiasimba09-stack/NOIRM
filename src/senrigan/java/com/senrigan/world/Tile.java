package com.senrigan.world;

import com.noirm.world.lands.LandKind;
import com.noirm.world.lands.LandPlan;
import com.noirm.world.lands.Road;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;
import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Planner;
import com.senrigan.atlas.Region;
import com.senrigan.atlas.Wonder;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One 32 km square of the world with its plan, and indexes that answer "what is near here" quickly. World coordinates. */
public final class Tile {
    static final int PLAN = 512, PLANS = Atlas.SIZE / PLAN, ROADS = 128, SQUARES = Atlas.SIZE / ROADS;
    /** A road shapes the ground no further than this from its middle. */
    static final int ROAD_REACH = 44;

    public final Atlas atlas;
    /** When somebody last asked for it ({@link AtlasMap#now}); any thread, and a late write does no harm. */
    int used = AtlasMap.now;
    public final Ground ground;
    public final Planner plan;
    public final int ox, oz;
    private final LandPlan[] plans = new LandPlan[PLANS * PLANS];
    private final Map<Long, Settlement> byChunk = new HashMap<>();
    /** Pieces of road by square: x, z, y of both ends and the width, seven numbers each. */
    private final float[][] roads = new float[SQUARES * SQUARES][];

    Tile(long seed, int tx, int tz, int make) {
        atlas = new Atlas(seed, tx, tz, make);
        ground = new Ground(atlas);
        plan = new Planner(atlas, ground);
        ox = (int) plan.originX();
        oz = (int) plan.originZ();
        for (Settlement s : plan.places) {
            byChunk.putIfAbsent(s.chunkKey(), s);
        }
        int[] size = new int[roads.length];
        for (Planner.Way w : plan.ways) {
            for (int i = 0; i + 1 < w.xs.length; i++) {
                float ax = w.xs[i] - ox, az = w.zs[i] - oz, bx = w.xs[i + 1] - ox, bz = w.zs[i + 1] - oz;
                int i0 = square(Math.min(ax, bx) - ROAD_REACH), i1 = square(Math.max(ax, bx) + ROAD_REACH);
                int j0 = square(Math.min(az, bz) - ROAD_REACH), j1 = square(Math.max(az, bz) + ROAD_REACH);
                for (int j = j0; j <= j1; j++) {
                    for (int k = i0; k <= i1; k++) {
                        int q = j * SQUARES + k, n = size[q];
                        if (roads[q] == null) {
                            roads[q] = new float[28];
                        } else if (n + 7 > roads[q].length) {
                            roads[q] = Arrays.copyOf(roads[q], n * 2);
                        }
                        float[] r = roads[q];
                        r[n] = ax;
                        r[n + 1] = az;
                        r[n + 2] = w.ys[i];
                        r[n + 3] = bx;
                        r[n + 4] = bz;
                        r[n + 5] = w.ys[i + 1];
                        r[n + 6] = w.width;
                        size[q] = n + 7;
                    }
                }
            }
        }
        for (int q = 0; q < roads.length; q++) {
            if (roads[q] != null) {
                roads[q] = Arrays.copyOf(roads[q], size[q]);
            }
        }
    }

    private static int square(double v) {
        return Math.max(0, Math.min(SQUARES - 1, (int) (v / ROADS)));
    }

    /** The pieces of road that may touch a spot (tile position), or null. */
    float[] roadsNear(double x, double z) {
        return roads[square(z) * SQUARES + square(x)];
    }

    /** Blocks from a world position to the edge of the nearest road, up to about {@link #ROAD_REACH}. */
    double toRoad(int x, int z) {
        double px = x - ox + .5, pz = z - oz + .5, low = 1e9;
        float[] r = roadsNear(px, pz);
        if (r == null) {
            return low;
        }
        for (int i = 0; i < r.length; i += 7) {
            double dx = r[i + 3] - r[i], dz = r[i + 4] - r[i + 1], len = dx * dx + dz * dz;
            double k = len == 0 ? 0 : Math.max(0, Math.min(1, ((px - r[i]) * dx + (pz - r[i + 1]) * dz) / len));
            low = Math.min(low, Math.hypot(r[i] + k * dx - px, r[i + 1] + k * dz - pz) - r[i + 6] / 2);
        }
        return low;
    }

    Settlement at(int cx, int cz) {
        return byChunk.get(ChunkPos.asLong(cx, cz));
    }

    /** The settlements and roads round a spot (world position), as the plan of a small square of land. */
    LandPlan planNear(int x, int z) {
        int i = Math.max(0, Math.min(PLANS - 1, (x - ox) / PLAN)), j = Math.max(0, Math.min(PLANS - 1, (z - oz) / PLAN)), k = j * PLANS + i;
        LandPlan p = plans[k];
        if (p == null) {
            plans[k] = p = plan(i, j);
        }
        return p;
    }

    private LandPlan plan(int i, int j) {
        int x0 = ox + i * PLAN, z0 = oz + j * PLAN, x1 = x0 + PLAN, z1 = z0 + PLAN;
        List<Settlement> near = new ArrayList<>();
        List<Road> ways = new ArrayList<>();
        Settlement capital = null;
        for (Settlement s : plan.places) {
            int r = s.role().flat + s.role().blend + (s.role() == SettlementRole.CAPITAL ? 270 : 40);
            if (s.x() + r >= x0 && s.x() - r <= x1 && s.z() + r >= z0 && s.z() - r <= z1) {
                near.add(s);
                capital = s.role() == SettlementRole.CAPITAL ? s : capital;
            }
        }
        for (Planner.Way w : plan.ways) {
            if (w.touches(x0, z0, x1, z1, 150) || capital != null && w.touches(capital.x() - 560, capital.z() - 560, capital.x() + 560, capital.z() + 560, 0)) {
                ways.add(w);
            }
        }
        Region r = atlas.regions[atlas.regionAt(x0 + PLAN / 2.0 - ox, z0 + PLAN / 2.0 - oz)];
        LandPlan.Myoboku m = null;
        for (Wonder w : plan.wonders) {
            if (w.kind == Wonder.Kind.MYOBOKU && Math.abs(w.x + ox - x0 - 256) < w.radius + 300 && Math.abs(w.z + oz - z0 - 256) < w.radius + 300) {
                m = new LandPlan.Myoboku((int) w.x + ox, (int) w.z + oz, (int) w.radius);
            }
        }
        return new LandPlan(Planner.landId(atlas, r.land), r.kind, capital, near, ways, m);
    }

    /** The kind of land at a world position. */
    LandKind kindAt(int x, int z) {
        return atlas.regions[atlas.regionAt(x - ox, z - oz)].kind;
    }
}
