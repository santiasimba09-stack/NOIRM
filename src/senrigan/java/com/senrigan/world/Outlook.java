package com.senrigan.world;

import com.noirm.living.origin.Opening;
import com.noirm.world.lands.LandMap;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Rand;
import com.senrigan.atlas.Terrain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Finds a great view near a place, from the map alone: high open ground, land that falls away in front, water in it, a far mountain,
 * several kinds of country, perhaps a village. Nothing is made for it.
 */
public final class Outlook {
    /** {@code yaw} as the game counts it (0 south, 90 west); {@code score}: about 1 is a good view, 2 a great one. */
    public record Found(int x, int y, int z, float yaw, Opening.Way way, double score) {}

    private static final int RAYS = 16;
    private static final int[] FAR = {10, 18, 30, 45, 65, 90, 125, 170, 230, 310, 410, 540, 700, 900, 1150, 1500, 2000, 2600};
    private static final double[] SIN = new double[RAYS], COS = new double[RAYS];

    static {
        for (int i = 0; i < RAYS; i++) {
            double a = Math.PI * 2 * i / RAYS; // the game's yaw: 0 looks to +z, a quarter turn to -x
            SIN[i] = -Math.sin(a);
            COS[i] = Math.cos(a);
        }
    }

    private Outlook() {}

    /** How high the trees of a country stand in the way of an eye. */
    private static int trees(Terrain t) {
        return switch (t) {
            case ELDER_FOREST -> 55;
            case LEAF_FOREST, MAPLE_HILLS, RIVER_WOODS -> 9;
            case FAR_JUNGLE -> 18;
            case FAR_TAIGA, FROST_PINES, PINE_STACKS -> 13;
            case CASCADES, MIST_ISLES, WAVE_ISLES, IRON_SNOW -> 5;
            default -> 0;
        };
    }

    /** The best view of its way round (cx, cz), or null in a land without any. */
    public static Found near(AtlasMap map, int cx, int cz, Opening.Way way, long salt) {
        Found best = null;
        for (int reach : new int[] {900, 2000, 3800}) {
            Found f = search(map, cx, cz, reach, way, salt + reach);
            if (f != null && (best == null || f.score > best.score + .25)) {
                best = f;
            }
            if (best != null && best.score > 1.25) {
                break;
            }
        }
        return best != null || way == Opening.Way.HORIZON ? best : near(map, cx, cz, Opening.Way.HORIZON, salt);
    }

    private record Try(int x, int z, double high, int turn) {}

    private static Found search(AtlasMap map, int cx, int cz, int reach, Opening.Way way, long salt) {
        Rand r = new Rand(salt);
        List<Try> tries = new ArrayList<>();
        for (int i = 0; i < 700; i++) {
            double a = r.unit() * Math.PI * 2, d = 120 + Math.sqrt(r.unit()) * reach;
            int x = cx + (int) (Math.cos(a) * d), z = cz + (int) (Math.sin(a) * d);
            Spot s = map.column(x, z);
            if (!dry(s) || s.terrain == Terrain.ELDER_FOREST) {
                continue;
            }
            double round = 0;
            for (int k = 0; k < 8; k++) {
                round += map.column(x + (int) (SIN[k * 2] * 140), z + (int) (COS[k * 2] * 140)).height / 8;
            }
            double high = s.height - round;
            int turn = -1;
            if (way == Opening.Way.LEDGE) {
                int[] e = edge(map, x, z);
                if (e == null) {
                    continue;
                }
                x = e[0];
                z = e[1];
                turn = e[2];
                high += 6;
            } else if (high < 2 || steep(map, x, z)) {
                continue;
            }
            tries.add(new Try(x, z, high, turn));
        }
        tries.sort(Comparator.comparingDouble(t -> -t.high));
        Found best = null;
        for (Try t : tries.subList(0, Math.min(48, tries.size()))) {
            Found f = look(map, t, way);
            if (f != null && (best == null || f.score > best.score)) {
                best = f;
            }
        }
        return best;
    }

    private static boolean dry(Spot s) {
        return !s.wet() && s.height > 64 && !s.has(LandMap.SITE) && !s.on(Spot.ROAD) && !s.on(Ground.RIVER) && !s.on(Ground.PADDY);
    }

    private static boolean steep(AtlasMap map, int x, int z) {
        double h = map.column(x, z).height;
        return Math.abs(map.column(x + 3, z).height - h) > 1.6 || Math.abs(map.column(x - 3, z).height - h) > 1.6 || Math.abs(map.column(x, z + 3).height - h) > 1.6
                || Math.abs(map.column(x, z - 3).height - h) > 1.6;
    }

    /** The nearest edge within a few steps downhill: x, z and the quarter turn it faces; null where the land only slopes. */
    private static int[] edge(AtlasMap map, int x, int z) {
        for (int q = 0; q < 4; q++) {
            int dx = (int) Math.round(SIN[q * 4]), dz = (int) Math.round(COS[q * 4]);
            double last = map.column(x, z).height;
            for (int i = 1; i <= 40; i++) {
                double h = map.column(x + dx * i, z + dz * i).height;
                if (h > last + 3) {
                    break;
                }
                if (last - h > 3.5 && last - map.column(x + dx * (i + 3), z + dz * (i + 3)).height > 5 && dry(map.column(x + dx * (i - 1), z + dz * (i - 1)))) {
                    return new int[] {x + dx * (i - 1), z + dz * (i - 1), q};
                }
                last = h;
            }
        }
        return null;
    }

    private static Found look(AtlasMap map, Try t, Opening.Way way) {
        Spot own = map.column(t.x, t.z);
        double eye = own.top() + 2.6;
        double[] seen = new double[RAYS], water = new double[RAYS], peak = new double[RAYS], fall = new double[RAYS];
        int[] kinds = new int[RAYS];
        long[] what = new long[RAYS];
        for (int i = 0; i < RAYS; i++) {
            double top = -9;
            int run = 0;
            for (int d : FAR) {
                Spot s = map.column(t.x + (int) (SIN[i] * d), t.z + (int) (COS[i] * d));
                double h = s.wet() ? s.water + 1 : s.height, slope = (h - eye) / d;
                if (slope > top) {
                    seen[i] += d - run; // this stretch can be seen
                    what[i] |= 1L << s.terrain.ordinal();
                    if (s.wet() && d > 30) {
                        water[i] = Math.max(water[i], d < 1200 ? 1 : .5);
                    }
                    if (d >= 700) {
                        peak[i] = Math.max(peak[i], slope);
                    }
                }
                if (d >= 60 && d <= 320) {
                    fall[i] += (own.height - h) / 7;
                }
                top = Math.max(top, (h + (d > 12 && !s.wet() ? trees(s.terrain) : 0) - eye) / d);
                run = d;
            }
        }
        List<Settlement> places = map.settlementsNear(t.x, t.z, 1300);
        Found best = null;
        for (int face = 0; face < RAYS; face++) {
            if (t.turn >= 0 && face != t.turn * 4) {
                continue;
            }
            double open = 0, wet = 0, high = 0, drop = 0, all = 0;
            long kinds2 = 0;
            for (int k = -3; k <= 3; k++) {
                int i = Math.floorMod(face + k, RAYS);
                double w = k == 0 ? 1.5 : Math.abs(k) == 3 ? .5 : 1;
                all += w;
                open += w * Math.min(1, seen[i] / 1600);
                wet += w * water[i];
                high = Math.max(high, peak[i] > .035 && peak[i] < .3 ? Math.min(1, (peak[i] - .02) / .07) * (Math.abs(k) == 3 ? .6 : 1) : 0);
                drop += w * Math.max(-1, Math.min(1, fall[i] / 26));
                kinds2 |= what[i];
            }
            double village = 0;
            for (Settlement s : places) {
                double dx = s.x() - t.x, dz = s.z() - t.z, d = Math.sqrt(dx * dx + dz * dz), on = (dx * SIN[face] + dz * COS[face]) / Math.max(1, d);
                if (on > .6 && d > 200) {
                    village = Math.max(village, s.role() == SettlementRole.CAPITAL ? .45 : d < 700 ? .2 : 0);
                }
            }
            wet /= all;
            double score = open / all + .55 * drop / all + .5 * Math.min(1, wet * 2.2) * (wet > .85 ? .6 : 1) + .35 * high + .07 * Math.min(5, Long.bitCount(kinds2)) + village
                    - (trees(own.terrain) > 0 ? .25 : 0);
            if (best == null || score > best.score) {
                best = new Found(t.x, own.top() + 1, t.z, face * 360f / RAYS, way, score);
            }
        }
        return best;
    }

    /** Where a new world begins: a view near the great village of {@code land}, or of the first great land that has one near. */
    public static Found start(AtlasMap map, long land, long salt) {
        Settlement home = null;
        if (land != 0) {
            home = map.planner().capital(land);
            if (home == null) {
                Tile t = map.tileOf(land);
                home = t.plan.places.stream().filter(s -> map.column(s.x(), s.z()).land == land).max(Comparator.comparingInt((Settlement s) -> -s.role().ordinal())).orElse(null);
            }
        }
        if (home == null) {
            List<Settlement> all = Arrays.stream(map.tileAt(0, 0).plan.capitals).filter(s -> s != null).toList();
            home = all.isEmpty() ? null : all.get((int) Math.floorMod(Rand.mix(salt), (long) all.size()));
        }
        return near(map, home == null ? 0 : home.x(), home == null ? 0 : home.z(), Opening.Way.HORIZON, salt);
    }
}
