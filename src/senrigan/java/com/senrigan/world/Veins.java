package com.senrigan.world;

import com.senrigan.atlas.Rand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Ores and pockets of other stone, laid while a chunk is drawn. Minecraft lays the same ones afterwards, one try at a time through the whole
 * world's front door, and that used to be half the work of making land. As many here, as big and as deep as there, only not at the very same spots.
 */
final class Veins {
    /** How heights are spread: evenly, or most in the middle. */
    private enum Spread { EVEN, MIDDLE }

    /** What a vein may replace: any plain stone, or only what ores sit in. */
    private static final int STONE = 1, SLATE = 2, TUFF = 3;

    /**
     * @param tries  how many a chunk; below 1 the chance of one
     * @param closed how often a block that would lie open to a cave stays stone
     */
    private record Vein(String name, double tries, Spread spread, int low, int high, int size, double closed, BlockState stone, BlockState slate) {}

    private static Vein ore(String name, double tries, Spread spread, int low, int high, int size, double closed, Block stone, Block slate) {
        return new Vein(name, tries, spread, low, high, size, closed, stone.defaultBlockState(), slate.defaultBlockState());
    }

    private static Vein pocket(String name, double tries, int low, int high, int size, Block what) {
        return ore(name, tries, Spread.EVEN, low, high, size, 0, what, what);
    }

    /** TOP: as high as the world goes. */
    private static final int TOP = Integer.MAX_VALUE, FLOOR = -64;
    private static final Vein[] ALL = {
            pocket("dirt", 7, 0, 160, 33, Blocks.DIRT),
            pocket("gravel", 14, FLOOR, TOP, 33, Blocks.GRAVEL),
            pocket("granite_upper", 1 / 6., 64, 128, 64, Blocks.GRANITE),
            pocket("granite_lower", 2, 0, 60, 64, Blocks.GRANITE),
            pocket("diorite_upper", 1 / 6., 64, 128, 64, Blocks.DIORITE),
            pocket("diorite_lower", 2, 0, 60, 64, Blocks.DIORITE),
            pocket("andesite_upper", 1 / 6., 64, 128, 64, Blocks.ANDESITE),
            pocket("andesite_lower", 2, 0, 60, 64, Blocks.ANDESITE),
            pocket("tuff", 2, FLOOR, 0, 64, Blocks.TUFF),
            ore("coal_upper", 30, Spread.EVEN, 136, TOP, 17, 0, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
            ore("coal_lower", 20, Spread.MIDDLE, 0, 192, 17, .5, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
            ore("iron_upper", 90, Spread.MIDDLE, 80, 384, 9, 0, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
            ore("iron_middle", 10, Spread.MIDDLE, -24, 56, 9, 0, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
            ore("iron_small", 10, Spread.EVEN, FLOOR, 72, 4, 0, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
            ore("gold", 4, Spread.MIDDLE, -64, 32, 9, .5, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE),
            ore("gold_lower", .5, Spread.EVEN, -64, -48, 9, .5, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE),
            ore("redstone", 4, Spread.EVEN, FLOOR, 15, 8, 0, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
            ore("redstone_lower", 8, Spread.MIDDLE, FLOOR - 32, FLOOR + 32, 8, 0, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
            ore("diamond", 7, Spread.MIDDLE, FLOOR - 80, FLOOR + 80, 4, .5, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
            ore("diamond_large", 1 / 9., Spread.MIDDLE, FLOOR - 80, FLOOR + 80, 12, .7, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
            ore("diamond_buried", 4, Spread.MIDDLE, FLOOR - 80, FLOOR + 80, 8, 1, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
            ore("lapis", 2, Spread.MIDDLE, -32, 32, 7, 0, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
            ore("lapis_buried", 4, Spread.EVEN, FLOOR, 64, 7, 1, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
            ore("copper", 16, Spread.MIDDLE, -16, 112, 10, 0, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE),
    };

    /** The names of Minecraft's own that these stand in for. */
    static final Set<String> STAND_FOR = Arrays.stream(ALL).map(v -> "ore_" + v.name).collect(java.util.stream.Collectors.toUnmodifiableSet());

    private static final BlockState PLAIN = Blocks.STONE.defaultBlockState(), DEEP = Blocks.DEEPSLATE.defaultBlockState();
    private static final Map<BlockState, Integer> ROCK = new IdentityHashMap<>();

    static {
        for (Block b : new Block[] {Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE}) {
            ROCK.put(b.defaultBlockState(), STONE);
        }
        Blocks.DEEPSLATE.getStateDefinition().getPossibleStates().forEach(s -> ROCK.put(s, SLATE));
        ROCK.put(Blocks.TUFF.defaultBlockState(), TUFF);
    }

    private final long seed;
    /** By column of the chunk: how far the vein in hand goes down and up there. */
    private final double[] from = new double[256], to = new double[256];
    private final double[] lumps = new double[64 * 4];
    /** The numbers of what is being laid. */
    private char stone, slate;
    /** How fat a string of n lumps is along its length. */
    private static final double[][] FAT = new double[65][];

    static {
        for (Vein v : ALL) {
            double[] f = FAT[v.size] = new double[v.size];
            for (int i = 0; i < v.size; i++) {
                f[i] = (Math.sin(Math.PI * i / v.size) + 1) * v.size / 16;
            }
        }
    }

    Veins(long seed) {
        this.seed = seed;
        Arrays.fill(from, Double.MAX_VALUE);
        Arrays.fill(to, -Double.MAX_VALUE);
    }

    /** @param top the highest ground in the chunk */
    void draw(Canvas c, int top) {
        int cx = c.x0 >> 4, cz = c.z0 >> 4;
        for (int i = 0; i < ALL.length; i++) {
            Vein v = ALL[i];
            int high = v.high == TOP ? c.high - 1 : v.high;
            stone = c.ink.of(v.stone);
            slate = c.ink.of(v.slate);
            // how far this kind gets from its middle, along and up
            double reach = v.size / 8.0 + v.size / 16.0 + 1, rise = 2 + v.size / 16.0 + 1;
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    Rand r = new Rand(Rand.hash(seed, cx + dx, cz + dz, i));
                    int n = v.tries < 1 ? r.chance(v.tries) ? 1 : 0 : (int) v.tries;
                    for (; n > 0; n--) {
                        long q = r.next(), h = r.next();
                        int x = (cx + dx << 4) + (int) (q & 15), z = (cz + dz << 4) + (int) (q >>> 4 & 15);
                        if (!c.touches(x - reach, z - reach, x + reach, z + reach)) {
                            continue;
                        }
                        double a = (h & 0xFFFFFF) / (double) 0x1000000, b = (h >>> 24 & 0xFFFFFF) / (double) 0x1000000;
                        double y = v.low + (high - v.low + 1) * (v.spread == Spread.EVEN ? a : (a + b) / 2);
                        if (y - rise > top || y + rise < FLOOR) {
                            continue;
                        }
                        vein(c, v, x, Math.floor(y), z, new Rand(Rand.mix(q)));
                    }
                }
            }
        }
    }

    /** A string of round lumps along a short line, fattest in the middle. */
    private void vein(Canvas c, Vein v, double x, double y, double z, Rand r) {
        double turned = r.unit() * Math.PI, half = v.size / 8.0, sx = Math.sin(turned) * half, sz = Math.cos(turned) * half;
        double y0 = y + r.below(3) - 2, y1 = y + r.below(3) - 2;
        int n = v.size;
        double[] fat = FAT[n];
        double wide = (n / 8.0 + 1) / 2, along = Math.abs(sx) + wide, across = Math.abs(sz) + wide;
        if (!c.touches(x - along, z - across, x + along, z + across)) {
            return;
        }
        double each = 1.0 / n;
        for (int i = 0; i < n; i++) {
            double t = i * each;
            lumps[i * 4] = x + sx - 2 * sx * t;
            lumps[i * 4 + 1] = y0 + (y1 - y0) * t;
            lumps[i * 4 + 2] = z + sz - 2 * sz * t;
            lumps[i * 4 + 3] = (fat[i] * r.unit() + 1) / 2;
        }
        // The lumps hang so close together that each column through them is one piece: from the lowest to the highest.
        int ax0 = 16, ax1 = -1, az0 = 16, az1 = -1;
        for (int i = 0; i < n; i++) {
            double ax = lumps[i * 4], ay = lumps[i * 4 + 1], az = lumps[i * 4 + 2], size = lumps[i * 4 + 3];
            if (!c.touches(ax - size, az - size, ax + size, az + size) || swallowed(i, n, ax, ay, az, size)) {
                continue;
            }
            ax -= c.x0;
            az -= c.z0;
            int fromX = Math.max(0, (int) Math.ceil(ax - size - .5)), toX = Math.min(15, (int) Math.floor(ax + size - .5));
            int fromZ = Math.max(0, (int) Math.ceil(az - size - .5)), toZ = Math.min(15, (int) Math.floor(az + size - .5));
            if (fromX > toX || fromZ > toZ) {
                continue;
            }
            ax0 = Math.min(ax0, fromX);
            ax1 = Math.max(ax1, toX);
            az0 = Math.min(az0, fromZ);
            az1 = Math.max(az1, toZ);
            double round = size * size;
            for (int px = fromX; px <= toX; px++) {
                double ex = px + .5 - ax, left = round - ex * ex;
                for (int pz = fromZ; pz <= toZ; pz++) {
                    double ez = pz + .5 - az, rest = left - ez * ez;
                    if (rest > 0) {
                        double span = Math.sqrt(rest);
                        int k = px << 4 | pz;
                        from[k] = Math.min(from[k], ay - span);
                        to[k] = Math.max(to[k], ay + span);
                    }
                }
            }
        }
        for (int px = ax0; px <= ax1; px++) {
            for (int pz = az0; pz <= az1; pz++) {
                int k = px << 4 | pz;
                if (to[k] > from[k]) {
                    int last = Math.min(c.high - 1, (int) Math.ceil(to[k] - .5) - 1);
                    for (int py = Math.max(c.low, (int) Math.floor(from[k] - .5) + 1); py <= last; py++) {
                        lay(c, v, c.x0 + px, py, c.z0 + pz, r);
                    }
                }
                from[k] = Double.MAX_VALUE;
                to[k] = -Double.MAX_VALUE;
            }
        }
    }

    /** Whether a lump lies inside a bigger one. */
    private boolean swallowed(int i, int n, double x, double y, double z, double size) {
        for (int j = Math.max(0, i - 20); j < Math.min(n, i + 21); j++) {
            double more = lumps[j * 4 + 3] - size;
            if (more > 0) {
                double ex = lumps[j * 4] - x, ey = lumps[j * 4 + 1] - y, ez = lumps[j * 4 + 2] - z;
                if (ex * ex + ey * ey + ez * ez < more * more) {
                    return true;
                }
            }
        }
        return false;
    }

    /** What kind of plain rock a block is, 0 for anything else. */
    static int rock(BlockState s) {
        return s == PLAIN ? STONE : s == DEEP ? SLATE : s == Canvas.AIR ? 0 : ROCK.getOrDefault(s, 0);
    }

    private void lay(Canvas c, Vein v, int x, int y, int z, Rand r) {
        int rock = c.ink.rock(c.number(x, y, z));
        if (rock == 0 || v.closed > 0 && (v.closed >= 1 || r.chance(v.closed)) && open(c, x, y, z)) {
            return;
        }
        c.put(x & 15, y, z & 15, rock == STONE ? stone : slate);
    }

    private static boolean open(Canvas c, int x, int y, int z) {
        return x < c.x1 && air(c, x + 1, y, z) || x > c.x0 && air(c, x - 1, y, z) || y + 1 < c.high && air(c, x, y + 1, z) || y > c.low && air(c, x, y - 1, z)
                || z < c.z1 && air(c, x, y, z + 1) || z > c.z0 && air(c, x, y, z - 1);
    }

    private static boolean air(Canvas c, int x, int y, int z) {
        return c.number(x, y, z) == Ink.AIR;
    }
}
