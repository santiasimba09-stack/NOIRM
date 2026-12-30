package com.senrigan.world;

import com.noirm.world.lands.LandKind;
import com.noirm.world.lands.Settlement;
import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Rand;
import com.senrigan.atlas.Terrain;
import com.senrigan.atlas.Wonder;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static com.senrigan.world.Kit.b;
import static com.senrigan.world.Kit.f;

/**
 * The small places one stumbles over: oases, arches of rock, buried towers, shrines, abandoned camps, stairs down to a
 * temple. The land is cut into squares and each may hold one, well inside its edges, so a column or a chunk only ever
 * has to ask about its own square.
 */
public final class Nooks {
    public enum Kind {
        OASIS(46), SPRINGS(34), ARCH(34), BURIED(44), COLOSSUS(30), SHRINE(38), RUIN(40), STONES(20), CAMP(16), TEMPLE(60), HOLLOW(44), GREAT_TREE(42), WHIRL(40);

        public final int reach;

        Kind(int reach) {
            this.reach = reach;
        }
    }

    public record Nook(Kind kind, int x, int y, int z, int side, long seed, Terrain terrain) {}

    static final int CELL = 384, EDGE = 72;

    private final AtlasMap map;
    private final long seed;
    private final ConcurrentHashMap<Long, Optional<Nook>> known = new ConcurrentHashMap<>();
    private final ThreadLocal<Object[]> last = ThreadLocal.withInitial(() -> new Object[] {Long.MIN_VALUE, null});

    Nooks(AtlasMap map) {
        this.map = map;
        seed = Rand.hash(map.seed(), 8, 15, 91);
    }

    /** The nook of the square holding a block, or null. */
    public Nook at(int x, int z) {
        long key = (long) Math.floorDiv(x, CELL) << 32 | Math.floorDiv(z, CELL) & 0xFFFFFFFFL;
        Object[] l = last.get();
        if ((Long) l[0] != key) {
            Optional<Nook> n = known.get(key);
            if (n == null) {
                n = Optional.ofNullable(find(Math.floorDiv(x, CELL), Math.floorDiv(z, CELL)));
                known.put(key, n);
            }
            l[0] = key;
            l[1] = n.orElse(null);
        }
        return (Nook) l[1];
    }

    private Nook find(int i, int j) {
        Rand r = new Rand(Rand.hash(seed, i, j, 1));
        Ground.Spot g = new Ground.Spot();
        for (int tries = 0; tries < 4; tries++) {
            int x = i * CELL + EDGE + r.below(CELL - 2 * EDGE), z = j * CELL + EDGE + r.below(CELL - 2 * EDGE);
            Tile t = map.tileAt(x, z);
            if (!map.tileHolds(t, x, z, 80)) {
                return null;
            }
            double px = x - t.ox, pz = z - t.oz;
            t.ground.at(px, pz, g);
            Terrain terrain = t.atlas.regions[g.own.region].terrain;
            if (g.water != Ground.DRY || g.h < Atlas.SEA + 2 || (g.flags & (Ground.SEA | Ground.TOWER | Ground.CANYON | Ground.PADDY)) != 0 || t.atlas.shore(px, pz) < .01) {
                continue;
            }
            Kind k = pick(terrain, r);
            if (k == null) {
                return null;
            }
            double lo = g.h, hi = g.h;
            boolean wet = false;
            for (int a = 0; a < 12; a++) {
                double q = k.reach * (a % 2 == 0 ? .8 : .45);
                t.ground.at(px + q * Math.cos(a * .5236), pz + q * Math.sin(a * .5236), g);
                lo = Math.min(lo, g.h);
                hi = Math.max(hi, g.h);
                wet |= g.water != Ground.DRY || (g.flags & Ground.SEA) != 0;
            }
            double rough = switch (k) {
                case ARCH, TEMPLE, HOLLOW, CAMP, STONES -> 22;
                case COLOSSUS, BURIED, OASIS -> 18;
                default -> 11;
            };
            if (wet || hi - lo > rough || t.toRoad(x, z) < k.reach + 5) {
                continue;
            }
            for (Settlement s : t.plan.places) {
                if (Math.abs(s.x() - x) < 420 && Math.abs(s.z() - z) < 420 && s.distanceTo(x, z) < s.role().flat + s.role().blend + k.reach + 10) {
                    return null;
                }
            }
            for (Wonder w : t.plan.wonders) {
                if (Math.hypot(w.x - px, w.z - pz) < w.radius + k.reach + 8) {
                    return null;
                }
            }
            return new Nook(k, x, (int) Math.floor((lo + hi) / 2), z, r.below(4), r.next(), terrain);
        }
        return null;
    }

    private static Kind pick(Terrain t, Rand r) {
        double u = r.unit();
        return switch (t) {
            case GREAT_DUNES -> u < .34 ? Kind.OASIS : u < .7 ? Kind.BURIED : u < .8 ? Kind.COLOSSUS : u < .86 ? Kind.TEMPLE : null;
            case MESAS, WIND_ROCKS -> u < .42 ? Kind.ARCH : u < .56 ? Kind.BURIED : u < .64 ? Kind.TEMPLE : u < .7 ? Kind.CAMP : u < .74 ? Kind.COLOSSUS : null;
            case SALT_FLATS -> u < .16 ? Kind.BURIED : u < .24 ? Kind.COLOSSUS : null;
            case THORN_STEPPE, FAR_SAVANNA -> u < .16 ? Kind.STONES : u < .3 ? Kind.RUIN : u < .4 ? Kind.CAMP : u < .46 ? Kind.GREAT_TREE : u < .52 ? Kind.TEMPLE : null;
            case ELDER_FOREST -> u < .46 ? Kind.HOLLOW : u < .56 ? Kind.SHRINE : u < .64 ? Kind.TEMPLE : null;
            case STEAM_SPRINGS -> u < .75 ? Kind.SPRINGS : u < .82 ? Kind.SHRINE : null;
            case WHIRL_RUINS -> u < .8 ? Kind.WHIRL : u < .88 ? Kind.TEMPLE : null;
            case GREEN_PLAINS, GRASS_SEA, HIGH_GRASS, FAR_PLAINS -> u < .15 ? Kind.GREAT_TREE : u < .27 ? Kind.STONES : u < .36 ? Kind.RUIN : u < .43 ? Kind.SHRINE : u < .5 ? Kind.CAMP : u < .55 ? Kind.TEMPLE : null;
            case STORM_PEAKS, IRON_SNOW, FAR_SNOW, FAR_ASH, ROCK_WASTES, RED_BADLANDS, GREY_STEPPE -> u < .12 ? Kind.STONES : u < .24 ? Kind.RUIN : u < .34 ? Kind.CAMP : u < .4 ? t.land == LandKind.EARTH ? Kind.ARCH : Kind.SHRINE : u < .47 ? Kind.TEMPLE : null;
            default -> u < .17 ? Kind.SHRINE : u < .32 ? Kind.RUIN : u < .39 ? Kind.CAMP : u < .46 ? Kind.TEMPLE : u < .5 ? Kind.STONES : null;
        };
    }

    // ================================================================ ground

    /** Bends the ground of a column for the place standing there. */
    void shape(int x, int z, double[] out, Ground.Spot g) {
        Nook n = at(x, z);
        if (n == null || n.kind != Kind.OASIS && n.kind != Kind.SPRINGS && n.kind != Kind.SHRINE && n.kind != Kind.WHIRL && n.kind != Kind.HOLLOW) {
            if (n != null && Math.abs(x - n.x) < 12 && Math.abs(z - n.z) < 12 || n != null && n.kind != Kind.GREAT_TREE && n.kind != Kind.ARCH && Math.hypot(x - n.x, z - n.z) < n.kind.reach * .6) {
                g.flags |= Spot.WONDER;
            }
            return;
        }
        double dx = x + .5 - n.x, dz = z + .5 - n.z, d = Math.hypot(dx, dz);
        if (d >= n.kind.reach) {
            return;
        }
        double grain = Shapes.grain(x, z, 14);
        switch (n.kind) {
            case OASIS -> {
                double k = Shapes.smooth((46 - d) / 20), edge = 15 + 4 * grain;
                out[0] = Shapes.lerp(out[0], n.y - 2 + 1.2 * grain, k);
                out[2] *= 1 - k;
                if (d < edge + 3) {
                    out[0] = Shapes.lerp(n.y - 7, out[0], Shapes.smooth((d - edge + 9) / 11));
                    if (out[0] < n.y - 3) {
                        g.water = n.y - 3;
                        g.flags |= Ground.LAKE;
                    } else {
                        g.flags |= Ground.BANK;
                    }
                }
                if (d < 34) {
                    g.flags |= Spot.WONDER;
                }
            }
            case SPRINGS -> {
                double k = Shapes.smooth((34 - d) / 12);
                out[0] = Shapes.lerp(out[0], n.y + 3 * (dx * Direction.from2DDataValue(n.side).getStepX() + dz * Direction.from2DDataValue(n.side).getStepZ()) / 22, k);
                out[2] *= 1 - k;
                g.flags |= Spot.WONDER;
                for (int i = 0; i < 6; i++) {
                    double[] p = pool(n, i);
                    double q = Math.hypot(dx - p[0], dz - p[1]) + 1.2 * grain;
                    if (q < p[2] + 1.8) {
                        int level = (int) p[3];
                        if (q < p[2]) {
                            out[0] = level - 1.6 - 1.4 * Math.min(1, (p[2] - q) / 3);
                            g.water = level;
                            g.flags |= Ground.LAKE;
                        } else {
                            out[0] = Math.max(out[0], level + 1.05);
                            g.water = Ground.DRY;
                            g.flags &= ~Ground.LAKE;
                        }
                        break;
                    }
                }
            }
            default -> {
                double k = Shapes.smooth((n.kind.reach - d) / (n.kind.reach * .5));
                out[0] = Shapes.lerp(out[0], n.y + .5, k);
                out[2] *= 1 - k;
                if (d < n.kind.reach * .7) {
                    g.flags |= Spot.WONDER;
                }
            }
        }
    }

    /** A hot pool: its place from the middle, radius and water. */
    private static double[] pool(Nook n, int i) {
        long h = Rand.hash(n.seed, i, 7, 3);
        Direction to = Direction.from2DDataValue(n.side);
        double along = (i - 2.5) * 7.5, off = (Rand.unit(h) - .5) * 17, r = 3.4 + 3.6 * Rand.unit(Rand.mix(h));
        double x = to.getStepX() * along - to.getStepZ() * off, z = to.getStepZ() * along + to.getStepX() * off;
        return new double[] {x, z, r, Math.round(n.y + 3 * along / 22) - 1};
    }

    // ================================================================ building

    private static final BlockState SAND = b(Blocks.SAND), GRASS = b(Blocks.GRASS_BLOCK), CALCITE = b(Blocks.CALCITE), PODZOL = b(Blocks.PODZOL);

    private Kit.Look look(Nook n) {
        return switch (n.terrain.land) {
            case WIND -> Kit.SAND;
            case LIGHTNING, IRON -> Kit.DARK;
            case FROST -> Kit.GREY;
            case EARTH -> Kit.CLAY;
            case WHIRLPOOL, HOT_WATER, TEA -> Kit.RED_LOOK;
            default -> n.terrain.wet >= 1 ? Kit.GREEN : Kit.GREY;
        };
    }

    private int top(int x, int z) {
        return map.column(x, z).top();
    }

    /** Before plants: soils and holes. */
    void ground(Canvas c) {
        for (Nook n : near(c)) {
            ground(c, n);
        }
    }

    /** The nooks of the squares a canvas lies on: one for a chunk, up to four for a piece of the far view. */
    private java.util.List<Nook> near(Canvas c) {
        int i0 = Math.floorDiv(c.x0, CELL), i1 = Math.floorDiv(c.x1, CELL), j0 = Math.floorDiv(c.z0, CELL), j1 = Math.floorDiv(c.z1, CELL);
        if (i0 == i1 && j0 == j1) {
            Nook n = at(c.x0, c.z0);
            return n == null ? java.util.List.of() : java.util.List.of(n);
        }
        java.util.List<Nook> all = new java.util.ArrayList<>();
        for (int j = j0; j <= j1; j++) {
            for (int i = i0; i <= i1; i++) {
                Nook n = at(i * CELL, j * CELL);
                if (n != null) {
                    all.add(n);
                }
            }
        }
        return all;
    }

    private void ground(Canvas c, Nook n) {
        if (!c.touches(n.x - n.kind.reach, n.z - n.kind.reach, n.x + n.kind.reach, n.z + n.kind.reach)) {
            return;
        }
        if (n.kind == Kind.OASIS || n.kind == Kind.SPRINGS || n.kind == Kind.SHRINE || n.kind == Kind.WHIRL) {
            for (int z = c.z0; z <= c.z1; z++) {
                for (int x = c.x0; x <= c.x1; x++) {
                    double d = Math.hypot(x - n.x, z - n.z), u = Kit.unit(n.seed, x, 0, z), g = Shapes.grain(x, z, 14);
                    Spot s = c.spot(x, z);
                    int y = s.top();
                    if (d >= n.kind.reach || c.get(x, y, z).isAir()) {
                        continue;
                    }
                    if (n.kind == Kind.OASIS) {
                        if (s.wet()) {
                            c.set(x, y, z, g > .2 ? b(Blocks.CLAY) : SAND);
                        } else if (d < 26 + 6 * g + 3 * u) {
                            c.set(x, y, z, u < .06 ? Kit.MOSS : GRASS);
                            c.set(x, y - 1, z, b(Blocks.DIRT));
                        }
                    } else if (n.kind == Kind.SPRINGS) {
                        if (s.wet()) {
                            c.set(x, y, z, u < .09 ? b(Blocks.MAGMA_BLOCK) : CALCITE);
                        } else if (d < 24 + 8 * g) {
                            c.set(x, y, z, u < .55 ? CALCITE : u < .8 ? Kit.STONE : Kit.TUFF);
                        }
                    } else if (n.kind == Kind.SHRINE && d < 22 + 5 * g && u < .5) {
                        c.set(x, y, z, u < .3 ? Kit.MOSS : PODZOL);
                    } else if (n.kind == Kind.WHIRL && d < 27 + 4 * g && g < .32) {
                        double a = Math.atan2(z - n.z, x - n.x), turn = Math.sin(a + 4.6 * Math.log(d + 3));
                        c.set(x, y, z, u < .12 ? Kit.MOSSY : turn > .2 ? b(Blocks.RED_TERRACOTTA) : b(u < .5 ? Blocks.CALCITE : Blocks.SMOOTH_QUARTZ));
                    }
                }
            }
        }
    }

    /** After plants: whatever stands there. */
    void build(Canvas c) {
        for (Nook n : near(c)) {
            build(c, n);
        }
    }

    private void build(Canvas c, Nook n) {
        if (!c.touches(n.x - n.kind.reach - 4, n.z - n.kind.reach - 4, n.x + n.kind.reach + 4, n.z + n.kind.reach + 4)) {
            return;
        }
        Rand r = new Rand(n.seed);
        switch (n.kind) {
            case OASIS -> oasis(c, n, r);
            case SPRINGS -> {
                for (int i = 0; i < 5; i++) {
                    double a = r.in(0, 6.283), d = r.in(22, 27);
                    int x = f(n.x + Math.cos(a) * d), z = f(n.z + Math.sin(a) * d);
                    Kit.light(c, x, top(x, z) + 1, z, i % 2 == 0, i);
                }
            }
            case ARCH -> arch(c, n, r);
            case BURIED -> buried(c, n, r);
            case COLOSSUS -> colossus(c, n);
            case SHRINE -> shrine(c, n, r);
            case RUIN -> ruin(c, n, r);
            case STONES -> stones(c, n, r);
            case CAMP -> camp(c, n, r);
            case TEMPLE -> temple(c, n, r);
            case HOLLOW -> hollow(c, n, r);
            case GREAT_TREE -> greatTree(c, n);
            case WHIRL -> whirl(c, n, r);
        }
    }

    private void oasis(Canvas c, Nook n, Rand r) {
        for (int i = 0; i < 16; i++) {
            double a = r.in(0, 6.283), d = r.in(17, 28);
            int x = f(n.x + Math.cos(a) * d), z = f(n.z + Math.sin(a) * d);
            long s = r.next();
            if (!map.column(x, z).wet()) {
                Trees.draw(c, new Flora.Plant(i < 11 ? Flora.Kind.PALM : Flora.Kind.BUSH, x, top(x, z) + 1, z, .8 + .4 * Rand.unit(s), s, n.terrain));
            }
        }
        if (r.chance(.5)) {
            double a = r.in(0, 6.283);
            int x = f(n.x + Math.cos(a) * 25), z = f(n.z + Math.sin(a) * 25);
            tent(c, x, top(x, z) + 1, z, r.below(2) == 0, Blocks.WHITE_WOOL, Blocks.ORANGE_WOOL);
            Kit.chest(c, x + 4, top(x + 4, z) + 1, z, Direction.NORTH, Relics.POOR, r.next());
        }
    }

    private static void tent(Canvas c, int x, int y, int z, boolean turned, Block cloth, Block stripe) {
        for (int i = -3; i <= 3; i++) {
            for (int s = -2; s <= 2; s++) {
                int wx = x + (turned ? s : i), wz = z + (turned ? i : s), h = 2 - Math.abs(s);
                BlockState w = b(Math.floorMod(i, 3) == 0 ? stripe : cloth);
                for (int k = -2; k < 0; k++) {
                    if (c.get(wx, y + k, wz).isAir()) {
                        c.set(wx, y + k, wz, Kit.COARSE);
                    }
                }
                c.set(wx, y + h, wz, w);
                for (int k = 0; k < h; k++) {
                    c.set(wx, y + k, wz, i == -3 ? w : Canvas.AIR);
                }
            }
        }
    }

    private void arch(Canvas c, Nook n, Rand r) {
        double a = r.in(0, 3.14), wide = r.in(12, 21), high = r.in(15, 26), cx = Math.cos(a), cz = Math.sin(a), px = 0, py = 0, pz = 0;
        boolean two = r.chance(.3);
        for (int k = 0; k < (two ? 2 : 1); k++) {
            double ox = k * -cz * 9, oz = k * cx * 9, big = 1 - k * .3;
            for (int i = 0; i <= 14; i++) {
                double t = i / 14.0 * Math.PI, x = n.x + ox + cx * Math.cos(t) * wide * big, z = n.z + oz + cz * Math.cos(t) * wide * big, y = n.y - 6 + Math.sin(t) * (high * big + 6), thick = 2.6 + 3.4 * Math.pow(Math.abs(Math.cos(t)), 1.5) + 1.2 * Shapes.grain(x * 3, z * 3 + y, 9);
                if (i > 0) {
                    double ax = px, ay = py, az = pz, m = thick + 2;
                    Kit.carve(c, Math.min(px, x) - m, f(Math.min(py, y) - m), Math.min(pz, z) - m, Math.max(px, x) + m, f(Math.max(py, y) + m), Math.max(pz, z) + m,
                            (qx, qy, qz) -> Kit.rod(qx, qy, qz, ax, ay, az, x, y, z, thick, thick) + .9 * Shapes.grain(qx + qy, qz - qy, 6), (qx, qy, qz, in) -> strata(n, qx, qy, qz));
                }
                px = x;
                py = y;
                pz = z;
            }
        }
    }

    private static BlockState strata(Nook n, int x, int y, int z) {
        int k = Math.floorMod(y + (int) (3 * Shapes.grain(x, z, 40)), 13);
        if (n.terrain.land == LandKind.WIND) {
            return k < 2 ? b(Blocks.ORANGE_TERRACOTTA) : k == 5 ? b(Blocks.RED_SANDSTONE) : k < 9 ? b(Blocks.SANDSTONE) : b(Blocks.SMOOTH_SANDSTONE);
        }
        return k < 2 ? b(Blocks.DRIPSTONE_BLOCK) : k == 5 ? b(Blocks.TERRACOTTA) : k < 9 ? Kit.STONE : b(Blocks.GRANITE);
    }

    private void buried(Canvas c, Nook n, Rand r) {
        int many = 3 + r.below(5);
        for (int i = 0; i < many; i++) {
            double a = i * 6.283 / many + r.in(-.3, .3), d = r.in(8, 32);
            int x = f(n.x + Math.cos(a) * d), z = f(n.z + Math.sin(a) * d), y = top(x, z), high = 9 + r.below(14), sunk = r.below(high - 4);
            double u = r.unit();
            long s = r.next();
            String loot = i == 0 ? Relics.LOOT : r.chance(.3) ? Relics.POOR : null;
            if (u < .45) {
                Kit.tower(c, x, y - sunk, z, 3.2 + 2.6 * Rand.unit(s), high, Kit.SAND, s, loot);
            } else if (u < .8) {
                Kit.house(c, x, y - 1 - (int) (3 * Rand.unit(s)), z, 4 + (int) (s >>> 5 & 3), 4 + (int) (s >>> 9 & 3), 6, .55 + .3 * Rand.unit(Rand.mix(s)), Kit.SAND, s, loot);
            } else {
                for (int k = 0; k < 5; k++) {
                    int px = x + k * 5 - 10, pz = z + (int) (s >>> 11 & 3) - 1;
                    Kit.pillar(c, px, top(px, pz), pz, 3 + (int) (Rand.unit(Rand.mix(s + k)) * 9), .9, Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, s + k);
                }
            }
        }
        // the sand has come in
        for (int z = c.z0; z <= c.z1; z++) {
            for (int x = c.x0; x <= c.x1; x++) {
                double d = Math.hypot(x - n.x, z - n.z);
                if (d < 42) {
                    int y = top(x, z), up = (int) Math.round(.6 + 2.4 * Shapes.grain(x, z, 26));
                    for (int k = -3; k < up; k++) {
                        if (c.get(x, y + 1 + k, z).isAir() && !c.get(x, y + k, z).isAir()) {
                            c.set(x, y + 1 + k, z, SAND);
                        }
                    }
                }
            }
        }
    }

    /** A giant of the old days, in sand to the chest. */
    private void colossus(Canvas c, Nook n) {
        double a = Rand.unit(n.seed) * 6.283, fx = Math.cos(a), fz = Math.sin(a), k = .72, lean = .12;
        int y0 = n.y - (int) ((44 + 10 * Rand.unit(Rand.mix(n.seed))) * k);
        boolean one = (n.seed >>> 4 & 1) == 0;
        Kit.carve(c, n.x - 27, n.y - 8, n.z - 27, n.x + 27, n.y + 48, n.z + 27, (x, y, z) -> {
            double h = (y - y0) / k, dx = x - n.x - (y - n.y) * lean * fz, dz = z - n.z + (y - n.y) * lean * fx, s = (dx * fz - dz * fx) / k, q = (dx * fx + dz * fz) / k;
            return (one ? Relics.warden(s, h, q) : Relics.pilgrim(s, h, q)) * k;
        }, (x, y, z, in) -> {
            double u = Kit.unit(n.seed, x, y, z);
            return Math.abs(Shapes.grain(x + y * .8, z + y, 17)) < .02 && in < 2 ? Canvas.AIR : u < .08 ? b(Blocks.CHISELED_SANDSTONE) : u < .5 ? b(Blocks.CUT_SANDSTONE) : b(Blocks.SMOOTH_SANDSTONE);
        });
    }

    private void shrine(Canvas c, Nook n, Rand r) {
        Direction to = Direction.from2DDataValue(n.side), across = to.getClockWise();
        boolean turned = to.getAxis() == Direction.Axis.X;
        int dx = to.getStepX(), dz = to.getStepZ();
        for (int i = 0; i < 5; i++) {
            int q = 8 + i * 5, x = n.x + dx * q, z = n.z + dz * q, y = top(x, z) + 1;
            Kit.torii(c, x, y, z, 2, 5, turned, i == 3 && r.chance(.5), Blocks.STRIPPED_MANGROVE_LOG, n.seed + i);
            for (int s = -1; s <= 1; s += 2) {
                int lx = x + across.getStepX() * s * 4 + dx * 2, lz = z + across.getStepZ() * s * 4 + dz * 2;
                Kit.light(c, lx, top(lx, lz) + 1, lz, (i + s & 3) != 0, n.seed + i + s);
            }
        }
        for (int q = 5; q < 32; q++) {
            for (int s = -1; s <= 1; s++) {
                int x = n.x + dx * q + across.getStepX() * s, z = n.z + dz * q + across.getStepZ() * s;
                if (c.holds(x, 0, z) && Kit.unit(n.seed, x, 1, z) < .8) {
                    int y = top(x, z);
                    c.set(x, y, z, Kit.unit(n.seed, x, 2, z) < .4 ? Kit.MOSSY : Kit.COBBLE);
                    c.set(x, y + 1, z, Canvas.AIR);
                }
            }
        }
        Kit.house(c, n.x, n.y + 2, n.z, 4, 4, 5, .97, look(n), n.seed, Relics.POOR);
        // the small stone folk with their red bibs
        for (int i = 0; i < 5; i++) {
            int x = n.x + across.getStepX() * 8 + dx * (i * 2 - 3), z = n.z + across.getStepZ() * 8 + dz * (i * 2 - 3);
            if (c.holds(x, 0, z)) {
                int y = top(x, z) + 1;
                c.set(x, y, z, b(Blocks.POLISHED_ANDESITE));
                c.set(x, y + 1, z, b(Blocks.ANDESITE_WALL));
                c.set(x, y + 2, z, b(i % 2 == 0 ? Blocks.RED_CARPET : Blocks.MOSS_CARPET));
            }
        }
        int tx = n.x - across.getStepX() * 11, tz = n.z - across.getStepZ() * 11;
        Trees.draw(c, new Flora.Plant(n.terrain.wet < .5 ? Flora.Kind.PINE : Flora.Kind.CHERRY, tx, top(tx, tz) + 1, tz, 1.25, n.seed, n.terrain));
    }

    private void ruin(Canvas c, Nook n, Rand r) {
        int many = 2 + r.below(4);
        for (int i = 0; i < many; i++) {
            double a = i * 6.283 / many + r.in(-.3, .3), d = many == 2 ? 12 : r.in(12, 25);
            int x = f(n.x + Math.cos(a) * d), z = f(n.z + Math.sin(a) * d), y = Math.min(top(x - 3, z - 3), top(x + 3, z + 3)) + 1;
            long s = r.next();
            if (r.chance(.25)) {
                Kit.tower(c, x, y, z, r.in(3.4, 5), 8 + r.below(12), look(n), s, r.chance(.5) ? Relics.LOOT : null);
            } else {
                Kit.house(c, x, y, z, 3 + r.below(3), 3 + r.below(3), 4 + r.below(3), r.in(.15, .7), look(n), s, r.chance(.4) ? Relics.POOR : null);
            }
        }
        for (int j = -1; j <= 1; j++) { // the well they shared
            for (int i = -1; i <= 1; i++) {
                int x = n.x + i, z = n.z + j, y = top(n.x, n.z);
                boolean in = i == 0 && j == 0;
                for (int h = -9; h <= 1; h++) {
                    c.set(x, y + h, z, in ? h < -5 ? b(Blocks.WATER) : Canvas.AIR : h < 1 ? Kit.MOSSY : b(Blocks.MOSSY_COBBLESTONE_WALL));
                }
            }
        }
    }

    private void stones(Canvas c, Nook n, Rand r) {
        Block a = n.terrain.land == LandKind.WIND ? Blocks.SANDSTONE : Blocks.STONE, o = n.terrain.wet >= 1 ? Blocks.MOSSY_COBBLESTONE : Blocks.ANDESITE;
        int many = 8 + r.below(4);
        for (int i = 0; i < many; i++) {
            double t = i * 6.283 / many, high = r.in(5, 9);
            boolean down = r.chance(.18);
            double x = n.x + .5 + Math.cos(t) * 13, z = n.z + .5 + Math.sin(t) * 13, tx = -Math.sin(t), tz = Math.cos(t);
            int y = top(f(x), f(z));
            long s = r.next();
            Kit.carve(c, x - 9, y - 3, z - 9, x + 9, y + 11, z + 9, (px, py, pz) -> {
                double u = (px - x) * tx + (pz - z) * tz, v = (pz - z) * tx - (px - x) * tz, h = py - y;
                return (down ? Kit.box(u, h, v, 0, 1, 0, 4, .9, 1.1) : Kit.box(u, h, v, 0, high / 2 - 1.5, 0, 1.5 - .06 * h, high / 2 + 1.5, .9)) - .3 + .5 * Shapes.grain(px * 2 + py, pz * 2 + s % 97, 5);
            }, (px, py, pz, in) -> b(Kit.unit(s, px, py, pz) < .35 ? o : a));
        }
        int y = top(n.x, n.z) + 1;
        for (int j = -1; j <= 1; j++) {
            for (int i = -2; i <= 2; i++) {
                c.set(n.x + i, y - 1, n.z + j, Kit.STONE);
                c.set(n.x + i, y, n.z + j, b(Blocks.SMOOTH_STONE_SLAB));
            }
        }
        if (r.chance(.6)) {
            Kit.chest(c, n.x, y, n.z, Direction.NORTH, Relics.POOR, n.seed);
        }
    }

    private void camp(Canvas c, Nook n, Rand r) {
        Block[] cloth = {Blocks.WHITE_WOOL, Blocks.LIGHT_GRAY_WOOL, Blocks.BROWN_WOOL, Blocks.GREEN_WOOL};
        for (int i = 0; i < 3; i++) {
            double a = i * 2.1 + r.in(-.3, .3);
            int x = f(n.x + Math.cos(a) * 9), z = f(n.z + Math.sin(a) * 9);
            boolean turned = r.chance(.5);
            Block w = cloth[r.below(4)];
            if (i < 2 || r.chance(.6)) {
                tent(c, x, top(x, z) + 1, z, turned, w, r.chance(.5) ? w : Blocks.GRAY_WOOL);
            }
        }
        int y = top(n.x, n.z) + 1;
        if (c.holds(n.x, y, n.z)) {
            Kit.plain(c, n.x, y, n.z, b(Blocks.CAMPFIRE).setValue(net.minecraft.world.level.block.CampfireBlock.LIT, r.chance(.3)));
        }
        for (int i = 0; i < 4; i++) {
            int x = n.x + (i < 2 ? i * 6 - 3 : 0), z = n.z + (i < 2 ? 0 : i * 6 - 15), h = top(x, z) + 1;
            if (c.holds(x, h, z)) {
                c.set(x, h, z, b(Blocks.SPRUCE_LOG).setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, i < 2 ? Direction.Axis.Z : Direction.Axis.X));
            }
        }
        Kit.chest(c, n.x + 4, top(n.x + 4, n.z + 4) + 1, n.z + 4, Direction.WEST, Relics.POOR, n.seed);
    }

    private void greatTree(Canvas c, Nook n) {
        Trees.draw(c, new Flora.Plant(Flora.Kind.ELDER, n.x, top(n.x, n.z) + 1, n.z, .56, n.seed, n.terrain));
        for (int i = 0; i < 3; i++) {
            double a = i * 2.1 + 1;
            int x = f(n.x + Math.cos(a) * 11), z = f(n.z + Math.sin(a) * 11);
            Kit.light(c, x, top(x, z) + 1, z, true, i);
        }
    }

    private void whirl(Canvas c, Nook n, Rand r) {
        for (int i = 0; i < 12; i++) {
            double a = i * .5236;
            int x = f(n.x + Math.cos(a) * 21), z = f(n.z + Math.sin(a) * 21);
            Kit.pillar(c, x, top(x, z), z, r.chance(.35) ? 2 : 5 + r.below(9), 1, i % 2 == 0 ? Blocks.CALCITE : Blocks.RED_TERRACOTTA, Blocks.MOSSY_COBBLESTONE, r.next());
        }
        for (int i = 0; i < 3; i++) {
            double a = i * 2.1 + .4;
            int x = f(n.x + Math.cos(a) * 31), z = f(n.z + Math.sin(a) * 31);
            long s = r.next();
            if (i == 0) {
                Kit.tower(c, x, top(x, z), z, 5.5, 22, Kit.RED_LOOK, s, Relics.LOOT);
            } else {
                Kit.house(c, x, top(x, z) + 1, z, 5, 4, 5, .3 + .3 * Rand.unit(s), Kit.RED_LOOK, s, Relics.POOR);
            }
        }
        Kit.torii(c, n.x, n.y + 1, n.z, 4, 8, n.side % 2 == 0, r.chance(.5), Blocks.RED_TERRACOTTA, n.seed);
    }

    // ---------------------------------------------------------------- under the ground

    /** Stairs under a small roof lead down to a hall nobody has prayed in for a long time. */
    private void temple(Canvas c, Nook n, Rand r) {
        Direction to = Direction.from2DDataValue(n.side), side = to.getClockWise();
        Kit.Look k = look(n);
        int down = 26, start = -26, floor = top(n.x + to.getStepX() * start, n.z + to.getStepZ() * start) - down;
        BlockState wall = b(k.wall()), old = b(k.old()), post = b(k.post()), stair = b(k.floor());
        for (int z = c.z0; z <= c.z1; z++) {
            for (int x = c.x0; x <= c.x1; x++) {
                int a = (x - n.x) * to.getStepX() + (z - n.z) * to.getStepZ() - start, s = (x - n.x) * side.getStepX() + (z - n.z) * side.getStepZ(), as = Math.abs(s);
                if (a < -3 || a > 74 || as > 16) {
                    continue;
                }
                double u = Kit.unit(n.seed, x, 0, z);
                if (a <= down && as <= 3) { // the stair
                    int y = floor + down - Math.max(0, a), head = a < 0 ? 4 : 5;
                    for (int h = -2; h <= head; h++) {
                        boolean edge = as == 3 || h == head || h < 0;
                        if (a < 7 && h == head && as < 3) {
                            continue;
                        }
                        c.set(x, y + h, z, edge ? h == -1 && as < 3 ? stair : Kit.unit(n.seed, x, y + h, z) < .35 ? old : wall : Canvas.AIR);
                    }
                    if (a < 7) {
                        for (int h = 5; h < 12; h++) {
                            c.set(x, y + h, z, as == 3 && h == 5 ? old : Canvas.AIR);
                        }
                    }
                    continue;
                }
                boolean hall = a > down && a <= down + 38 && as <= 11, cell = a > down + 12 && a <= down + 24 && as > 11 && as <= 16;
                if (!hall && !cell) {
                    continue;
                }
                int q = a - down, high = cell ? 5 : 11 - (as > 7 ? (as - 7) : 0);
                boolean shell = hall ? q == 1 || q == 38 || as == 11 : q == 13 || q == 24 || as == 16;
                boolean door = hall && (q == 1 && as < 3 || as == 11 && q > 16 && q < 21);
                for (int h = -2; h <= high; h++) {
                    boolean solid = h < 0 || h == high || shell && !(door && h < 4) || hall && as == 7 && q % 7 == 4;
                    double v = Kit.unit(n.seed, x, h, z);
                    c.set(x, floor + h, z, !solid ? Canvas.AIR : hall && as == 7 && q % 7 == 4 && h >= 0 ? post : h == -1 && as < 2 ? b(Blocks.POLISHED_ANDESITE) : v < .35 ? old : wall);
                }
                if (hall && !shell) {
                    if (as == 9 || as == 10) {
                        c.set(x, floor - 1, z, b(Blocks.WATER));
                    } else if (u < .02 && as != 7) {
                        c.set(x, floor, z, Kit.WEB);
                    } else if (u < .1 && as > 2 && as != 7) {
                        c.set(x, floor, z, Kit.CARPET);
                    }
                    if (as == 5 && q % 7 == 4) {
                        c.set(x, floor + 10, z, Kit.CHAIN);
                        c.set(x, floor + 9, z, Kit.CHAIN);
                        c.set(x, floor + 8, z, u < .75 ? Kit.HANGING : Kit.CHAIN);
                    }
                }
            }
        }
        int sx = n.x + to.getStepX() * (start + down + 34), sz = n.z + to.getStepZ() * (start + down + 34);
        boolean one = r.chance(.5);
        int y0 = floor;
        Kit.carve(c, sx - 5, floor, sz - 5, sx + 5, floor + 10, sz + 5, (x, y, z) -> { // a guardian against the end wall
            double dx = x - sx, dz = z - sz, q = -(dx * to.getStepX() + dz * to.getStepZ()), s = dx * side.getStepX() + dz * side.getStepZ();
            return one ? Relics.warden(s * 9, (y - y0) * 9, q * 9) / 9 : Relics.pilgrim(s * 9, (y - y0) * 9, q * 9) / 9;
        }, (x, y, z, in) -> Kit.STONE);
        Kit.chest(c, sx - to.getStepX() * 4, floor, sz - to.getStepZ() * 4, to.getOpposite(), Relics.LOOT, n.seed);
        for (int s = -1; s <= 1; s += 2) {
            Kit.chest(c, n.x + to.getStepX() * (start + down + 18) + side.getStepX() * s * 15, floor, n.z + to.getStepZ() * (start + down + 18) + side.getStepZ() * s * 15, s > 0 ? side.getOpposite() : side, Relics.POOR, n.seed + s);
            int lx = n.x + to.getStepX() * (start - 5) + side.getStepX() * s * 4, lz = n.z + to.getStepZ() * (start - 5) + side.getStepZ() * s * 4;
            Kit.light(c, lx, top(lx, lz) + 1, lz, s > 0, n.seed + s);
        }
        int gx = n.x + to.getStepX() * (start - 3), gz = n.z + to.getStepZ() * (start - 3);
        Kit.torii(c, gx, top(gx, gz) + 1, gz, 4, 6, to.getAxis() == Direction.Axis.X, r.chance(.3), Blocks.STRIPPED_MANGROVE_LOG, n.seed);
    }

    /** A hall among the roots of the giants, reached by a hole in the forest floor. */
    private void hollow(Canvas c, Nook n, Rand r) {
        int mid = n.y - 26;
        double cx = n.x + .5, cz = n.z + .5;
        for (int z = c.z0; z <= c.z1; z++) {
            for (int x = c.x0; x <= c.x1; x++) {
                double dx = x + .5 - cx, dz = z + .5 - cz, d = Math.hypot(dx, dz), g = Shapes.grain(x, z, 12), rad = 35 + 5 * g, u = Kit.unit(n.seed, x, 0, z);
                int top = top(x, z);
                double hole = 7.5 + 1.6 * g;
                if (d < hole) {
                    for (int y = mid; y <= top + 9; y++) {
                        c.set(x, y, z, Canvas.AIR);
                    }
                }
                if (d >= rad) {
                    continue;
                }
                double e = Math.sqrt(1 - Kit.sq(d / rad));
                int low = (int) (mid - 5 * e - 2 * g * e - (d > 9 && d < 17 ? 3 * Math.sin((d - 9) / 8 * 3.14) : 0)), high = (int) (mid + 15 * e + 2 * g);
                high = Math.min(high, top - 6);
                boolean pool = low < mid - 7;
                for (int y = low + 1; y <= high; y++) {
                    c.set(x, y, z, y <= mid - 7 ? b(Blocks.WATER) : Canvas.AIR);
                }
                c.set(x, low, z, pool ? u < .1 ? b(Blocks.SEA_LANTERN) : b(Blocks.CLAY) : g > .3 ? Kit.b(Blocks.ROOTED_DIRT) : Kit.MOSS);
                c.set(x, low - 1, z, b(Blocks.ROOTED_DIRT));
                if (!pool && high > low + 3) {
                    if (u < .3) {
                        c.set(x, low + 1, z, u < .1 ? Kit.CARPET : u < .2 ? b(Blocks.FERN) : u < .215 ? b(Blocks.AZALEA) : b(Blocks.GRASS));
                    }
                }
                if (d > hole && high > low + 6) {
                    c.set(x, high + 1, z, u > .5 ? b(Blocks.ROOTED_DIRT) : Kit.MOSS);
                    if (u > .93) {
                        int long_ = 2 + (int) ((u - .93) * 100);
                        for (int i = 0; i < long_ && high - i > low + 3; i++) {
                            c.set(x, high - i, z, b(i == long_ - 1 ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).setValue(net.minecraft.world.level.block.CaveVines.BERRIES, (i + (int) (u * 1000)) % 3 == 0));
                        }
                    }
                }
            }
        }
        for (int i = 0; i < 13; i++) { // roots as thick as houses' pillars, some of them ways down
            double a = i * .4833 + r.in(-.15, .15), far = r.in(20, 32), x0 = cx + Math.cos(a) * 8, z0 = cz + Math.sin(a) * 8, x1 = cx + Math.cos(a + .5) * far, z1 = cz + Math.sin(a + .5) * far, rr = r.in(.6, 1.7);
            if (i % 3 == 0) {
                Trees.limb(c, x0, n.y - 1, z0, cx + Math.cos(a + .25) * (far * .55 + 4), mid + 6, cz + Math.sin(a + .25) * (far * .55 + 4), rr, rr * .9, Blocks.DARK_OAK_WOOD);
                Trees.limb(c, cx + Math.cos(a + .25) * (far * .55 + 4), mid + 6, cz + Math.sin(a + .25) * (far * .55 + 4), x1, mid - 6, z1, rr * .9, rr * .7, Blocks.DARK_OAK_WOOD);
            } else {
                Trees.limb(c, x1, mid + 18, z1, x1 + r.in(-5, 5), mid - 5, z1 + r.in(-5, 5), rr, rr * .5, Blocks.DARK_OAK_WOOD);
            }
        }
        for (int i = 0; i < 9; i++) {
            double a = r.in(0, 6.283), d = r.in(18, 29);
            mushroom(c, cx + Math.cos(a) * d, mid - 5, cz + Math.sin(a) * d, r.in(4, 9), r.in(2, 4.4), r.chance(.5), r.next());
        }
        Kit.chest(c, f(cx + 25 * Math.cos(n.seed % 7)), mid - 3, f(cz + 25 * Math.sin(n.seed % 7)), Direction.NORTH, Relics.LOOT, n.seed);
    }

    /** A mushroom that glows from under its cap. */
    static void mushroom(Canvas c, double x, int y, double z, double high, double cap, boolean red, long seed) {
        if (!c.touches(x - cap - 1, z - cap - 1, x + cap + 1, z + cap + 1)) {
            return;
        }
        for (int h = 0; h < high; h++) {
            c.set(f(x), y + h, f(z), b(Blocks.MUSHROOM_STEM));
        }
        BlockState top = b(red ? Blocks.RED_MUSHROOM_BLOCK : Blocks.BROWN_MUSHROOM_BLOCK);
        double ty = y + high;
        Kit.carve(c, x - cap - 1, f(ty) - 2, z - cap - 1, x + cap + 1, f(ty + cap * .7) + 1, z + cap + 1, (px, py, pz) -> Math.max(Kit.ball(px, py, pz, x, ty - .5, z, cap, cap * .62, cap), ty - .8 - py),
                (px, py, pz, in) -> py < ty + .6 && Math.hypot(px + .5 - x, pz + .5 - z) < cap - .9 && Kit.unit(seed, px, py, pz) < .5 ? b(Blocks.SHROOMLIGHT) : top);
    }
}
