package com.noirm.regent;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * What stands on the ash field: a giant died here and turned to stone. Its ribs close over a ring of ash and black glass, its
 * skull lies at the north end with a seat between the jaws. Three tables of stone give shelter from what falls, and four
 * standing stones hold a seal (docs/WAVE_BOTH_EYES.md). Everything is worked out from the place alone, so half of it can be
 * laid today and half tomorrow.
 */
public final class AshArena {
    public static final int FLOOR = 34, RIM = 40, EDGE = 51, HIGH = 46;
    public static final Vec3i SEAT = new Vec3i(0, 2, -19);
    /** The sealed stones and the tables, from the middle. */
    public static final Vec3i[] STONES = {new Vec3i(19, 0, 19), new Vec3i(-19, 0, 19), new Vec3i(-19, 0, -17), new Vec3i(19, 0, -17)};
    public static final Vec3i[] TABLES = {new Vec3i(8, 0, 23), new Vec3i(-15, 0, 4), new Vec3i(16, 0, 0)};
    /** Where he stands on the skull. */
    public static final Vec3i CROWN = new Vec3i(0, 22, -35);
    private static final double BIG = 1.5;
    private static final int[][] COLUMNS = columns();

    private AshArena() {}

    private static int[][] columns() {
        List<int[]> all = new ArrayList<>();
        for (int x = -EDGE; x <= EDGE; x++) {
            for (int z = -EDGE; z <= EDGE; z++) {
                if (x * x + z * z <= EDGE * EDGE) {
                    all.add(new int[] {x, z});
                }
            }
        }
        all.sort(Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
        return all.toArray(int[][]::new);
    }

    static int size() {
        return COLUMNS.length;
    }

    /** Are all the chunks it lies in there? */
    static boolean ready(ServerLevel level, BlockPos centre) {
        return level.hasChunksAt(centre.offset(-EDGE - 2, 0, -EDGE - 2), centre.offset(EDGE + 2, 0, EDGE + 2));
    }

    /** The height it is laid at: the middle one of the land's around it. */
    static int floor(ServerLevel level, BlockPos centre) {
        List<Integer> heights = new ArrayList<>();
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12, r = i % 2 == 0 ? 20 : 40;
            heights.add(ground(level, centre.getX() + (int) (Math.cos(a) * r), centre.getZ() + (int) (Math.sin(a) * r)));
        }
        heights.sort(null);
        return Math.max(level.getSeaLevel() + 1, heights.get(heights.size() / 2));
    }

    /** The y somebody would stand at on the bare land there (no trees). */
    private static int ground(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        while (at.getY() > level.getMinBuildHeight() + 5) {
            BlockState s = level.getBlockState(at);
            if (!s.isAir() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES) && !s.canBeReplaced()) {
                break;
            }
            at.move(0, -1, 0);
        }
        return at.getY() + 1;
    }

    /** Lays {@code count} columns more; returns how many are laid. */
    static int lay(ServerLevel level, BlockPos centre, int from, int count) {
        if (from >= COLUMNS.length) {
            return COLUMNS.length;
        }
        int to = from + Math.min(COLUMNS.length - from, count);
        for (int i = from; i < to; i++) {
            column(level, centre, COLUMNS[i][0], COLUMNS[i][1]);
        }
        return to;
    }

    // ---------------------------------------------------------------- the land

    private static void column(ServerLevel level, BlockPos centre, int dx, int dz) {
        double d = Math.sqrt(dx * dx + dz * dz);
        int x = centre.getX() + dx, z = centre.getZ() + dz, base = centre.getY(), was = ground(level, x, z);
        double wild = noise(dx * 0.11, dz * 0.11, 1), fine = noise(dx * 0.31, dz * 0.31, 2);
        double up;
        if (d < FLOOR) {
            up = 0;
        } else {
            double rim = Math.sin(Mth.clamp((d - FLOOR) / (RIM + 4 - FLOOR), 0, 1) * Math.PI / 2) * (2.5 + 3.5 * wild);
            double way = Mth.clamp((Math.atan2(dx, dz) + Math.PI) % (Math.PI * 2) - Math.PI, -Math.PI, Math.PI); // 0: south, the way in
            rim *= Mth.clamp((Math.abs(way) - 0.12) / 0.2, 0, 1);
            double out = Mth.clamp((d - RIM) / (EDGE - RIM), 0, 1);
            up = Mth.lerp(out * out * (3 - 2 * out), rim, was - base);
        }
        int top = base + (int) Math.round(up) - 1; // the highest solid block
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, 0, z);
        int sky = Math.max(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), was + 1);
        boolean ours = d < EDGE - 3 + 3 * fine;
        for (int y = Math.max(sky, top + HIGH); y > top; y--) {
            BlockState s = level.getBlockState(at.setY(y));
            if (!s.isAir() && (d < RIM + 2 || y <= top + 1 && s.canBeReplaced() || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || y > top)) {
                level.setBlock(at, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
        for (int y = Math.min(was, top) - 3; y < top; y++) {
            if (ours || level.getBlockState(at.setY(y)).isAir() || !level.getFluidState(at).isEmpty()) {
                level.setBlock(at.setY(y), (y < top - 1 ? Blocks.TUFF : Blocks.BLACKSTONE).defaultBlockState(), 2 | 16);
            }
        }
        if (ours || level.getBlockState(at.setY(top)).isAir() || !level.getFluidState(at).isEmpty()) {
            level.setBlock(at.setY(top), skin(d, dx, dz, wild, fine), 2 | 16);
            if (glassed(d, dx, dz, wild)) {
                level.setBlock(at.setY(top - 1), Blocks.MAGMA_BLOCK.defaultBlockState(), 2 | 16);
            }
        }
        for (int y = 0; y <= HIGH; y++) {
            BlockState s = built(dx, y, dz);
            if (s != null) {
                level.setBlock(at.setY(base + y), s, 2 | 16);
            }
        }
        for (int y = -3; y < 0; y++) { // whatever stands has roots
            if (built(dx, y, dz) != null) {
                level.setBlock(at.setY(base + y), Blocks.BLACKSTONE.defaultBlockState(), 2 | 16);
            }
        }
    }

    /** Where it was hot enough the ground is glass, and still glows under it. */
    private static boolean glassed(double d, int dx, int dz, double wild) {
        double vein = Math.abs(noise(dx * 0.075 + 40, dz * 0.075, 3) - 0.5);
        return d < FLOOR && (vein < 0.018 || d < 5.2 + wild * 3 && d > 2.5 && noise(dx * 0.5, dz * 0.5, 7) > 0.42);
    }

    private static BlockState skin(double d, int dx, int dz, double wild, double fine) {
        if (glassed(d, dx, dz, wild)) {
            return Blocks.BLACK_STAINED_GLASS.defaultBlockState();
        }
        double v = wild * 0.65 + fine * 0.35 + (hash(dx, dz, 5) - 0.5) * 0.16;
        Block b = v < 0.3 ? Blocks.BLACKSTONE : v < 0.4 ? Blocks.SMOOTH_BASALT : v < 0.5 ? Blocks.TUFF : v < 0.62 ? Blocks.GRAY_CONCRETE_POWDER
                : v < 0.7 ? Blocks.LIGHT_GRAY_CONCRETE_POWDER : v < 0.78 ? Blocks.TUFF : Blocks.COBBLED_DEEPSLATE;
        return b.defaultBlockState();
    }

    // ---------------------------------------------------------------- what stands there

    /** The block of the ruin at that place from the middle, or null. */
    public static BlockState built(int x, int y, int z) {
        BlockState s = seat(x, y, z);
        if (s != null) {
            return s.isAir() ? null : s;
        }
        s = skull(x, y, z);
        if (s != null) {
            return s.isAir() ? null : s;
        }
        for (Vec3i t : TABLES) {
            s = table(x - t.getX(), y, z - t.getZ(), t.getX());
            if (s != null) {
                return s;
            }
        }
        for (Vec3i t : STONES) {
            s = stone(x - t.getX(), y, z - t.getZ());
            if (s != null) {
                return s;
            }
        }
        double rib = ribs(x, y, z);
        return rib < 0 ? bone(x, y, z, y / 22.0) : null;
    }

    /** Old bone, burnt through and turned to stone: lighter where the light falls. */
    private static BlockState bone(int x, int y, int z, double height) {
        double v = noise(x * 0.4 + y * 0.2, z * 0.4 - y * 0.35, 11) * 0.55 + Mth.clamp(height, 0, 1) * 0.35 + (hash(x * 31 + y, z, 13) - 0.5) * 0.2;
        if (v < 0.2) {
            return Blocks.BLACKSTONE.defaultBlockState();
        }
        if (v < 0.36) {
            return Blocks.DEEPSLATE.defaultBlockState();
        }
        if (v < 0.5) {
            return Blocks.BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        }
        return (v < 0.68 ? Blocks.TUFF : v < 0.8 ? Blocks.ANDESITE : Blocks.DIORITE).defaultBlockState();
    }

    /** Below 0 inside one of the ribs. */
    private static double ribs(int x, int y, int z) {
        double best = 9;
        if (y > 25 || x * x + z * z < 14 * 14) {
            return best;
        }
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 5; i++) {
                double a = Math.toRadians(-38 + i * 25) , c = Math.cos(a) * side, s = Math.sin(a);
                double ends = i == 1 && side < 0 || i == 3 && side > 0 ? 0.55 : i == 4 ? 0.8 : 1; // some are broken off
                double low = 40, tall = 20 - Math.abs(i - 1.5) * 2;
                for (int k = 0; k <= 26; k++) {
                    double t = k / 26.0;
                    if (t > ends) {
                        break;
                    }
                    double r = (1 - t) * (1 - t) * low + 2 * t * (1 - t) * (low + 5) + t * t * (low - 21);
                    double h = -3 * (1 - t) * (1 - t) + 2 * t * (1 - t) * tall * 0.95 + t * t * (tall + 2);
                    double thick = Mth.lerp(t, 2.3, 0.85) + 0.25 * Math.sin(t * 19 + i);
                    double dx = x - c * r, dy = y - h, dz = z - s * r;
                    best = Math.min(best, Math.sqrt(dx * dx + dy * dy + dz * dz) - thick);
                }
            }
        }
        return best;
    }

    /** The skull, a little sunk and tilted, its jaws open to the south; air inside its mouth and eyes. */
    private static BlockState skull(int px, int py, int pz) {
        if (Math.abs(px) > 38 || pz > -8 || pz < -52) {
            return null;
        }
        // drawn small and laid out half as large again, its jaws round the seat
        double x = px / BIG, y = (py - 0.06 * px) / BIG, z = -24 + (pz - SEAT.getZ()) / BIG;
        double head = ball(x, y - 7, z + 35, 8.6, 7.4, 9), face = ball(x, y - 5.2, z + 27.5, 5.6, 5.4, 6.4);
        double brow = ball(x, y - 9.4, z + 27.6, 6.6, 1.5, 3.4), cheek = ball(Math.abs(x) - 5, y - 3.8, z + 27, 1.9, 1.7, 5);
        double jaw = Math.max(ball(x, y + 0.4, z + 25.6, 5.7, 1.7, 7.8), -ball(x, y - 1.4, z + 25.4, 3.9, 2.4, 6.2));
        double solid = Math.min(Math.min(Math.min(head, face), Math.min(brow, cheek)), jaw);
        double eye = ball(Math.abs(x) - 3.5, y - 7.2, z + 22.6, 1.9, 1.6, 4.2), nose = ball(x, y - 5.4, z + 21, 0.9, 1.2, 2.4);
        double mouth = Math.max(Math.max(Math.abs(x) - 3.4, Math.abs(y - 2.6) - 2.1), Math.max(-30 - z, z + 15));
        if (eye < 0) {
            return z < -25.2 && z > -26.4 && Math.abs(Math.abs(x) - 3.5) < 0.75 && Math.abs(y - 7) < 0.55 ? Blocks.SHROOMLIGHT.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }
        if (mouth < 0 || nose < 0) {
            boolean tooth = mouth < 0 && z > -21.4 && z < -20.6 && y > 3.7 - (Math.abs(px) == 4 ? 0.8 : 0) && Math.floorMod(px, 2) == 0 && Math.abs(x) < 3.5;
            return tooth ? Blocks.DIORITE.defaultBlockState() : py >= 1 ? Blocks.AIR.defaultBlockState() : null;
        }
        if (solid < 0) {
            return bone(px, py, pz, 0.35 + y / 24);
        }
        // antlers: a beam that climbs out and back, with tines
        double m = Math.abs(x), best = 9;
        double[][] beam = {{5, 12, -35}, {9, 15, -37}, {14, 18, -36}, {18, 23, -33}, {19, 28, -30}};
        double[][][] tines = {{{9, 15, -37}, {9, 20, -34}, {8, 24, -31}}, {{14, 18, -36}, {15, 23, -38}, {14, 28, -39}}, {{18, 23, -33}, {22, 25, -31}, {24, 29, -30}}};
        for (int i = 0; i + 1 < beam.length; i++) {
            best = Math.min(best, tube(m, y, z, beam[i], beam[i + 1], 1.9 - i * 0.28, 1.62 - i * 0.28));
        }
        for (double[][] t : tines) {
            if (px < 0 && t == tines[1]) {
                continue; // one is broken off
            }
            best = Math.min(best, Math.min(tube(m, y, z, t[0], t[1], 1.1, 0.85), tube(m, y, z, t[1], t[2], 0.85, 0.5)));
        }
        return best < 0 ? bone(px, py, pz, 0.8) : null;
    }

    private static BlockState seat(int x, int y, int z) {
        int sx = SEAT.getX(), sz = SEAT.getZ();
        if (Math.abs(x) <= 2 && z <= sz + 2 && z >= sz - 2 && y == 0) {
            return Blocks.POLISHED_BLACKSTONE.defaultBlockState();
        }
        if (Math.abs(x) <= 1 && z <= sz + 1 && z >= sz - 2 && y == 1) {
            return Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        }
        if (Math.abs(x) <= 1 && z == sz + 2 && y == 1 || Math.abs(x) <= 2 && z == sz + 3 && y == 0) {
            return Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
        }
        if (z == sz && y == 2 && x == sx) {
            return Blocks.POLISHED_BLACKSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
        }
        if (z == sz && y == 2 && Math.abs(x) == 1 || z == sz - 1 && x == 0 && (y == 2 || y == 3)) {
            return Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState();
        }
        if (z == sz - 1 && Math.abs(x) == 1 && y == 2) {
            return Blocks.GILDED_BLACKSTONE.defaultBlockState();
        }
        if (z == sz + 1 && Math.abs(x) == 2 && y == 1) {
            return Blocks.SOUL_LANTERN.defaultBlockState();
        }
        return null;
    }

    private static BlockState table(int x, int y, int z, int turn) {
        if (turn != 0) { // the two at the sides stand across
            int k = x;
            x = z;
            z = k;
        }
        double lean = 4.6 + 0.16 * x + 0.1 * z;
        if (Math.abs(x) <= 4 && Math.abs(z) <= 3 && Math.abs(x) + Math.abs(z) < 7 && y >= lean && y < lean + 1.9) {
            return (hash(x * 7 + y, z, 21) < 0.3 ? Blocks.COBBLED_DEEPSLATE : hash(x + y, z, 22) < 0.5 ? Blocks.DEEPSLATE : Blocks.TUFF).defaultBlockState();
        }
        if ((x == 3 || x == -3) && Math.abs(z) <= 1 && y >= 0 && y < lean) {
            return (hash(x, z + y * 3, 23) < 0.5 ? Blocks.DEEPSLATE : Blocks.BLACKSTONE).defaultBlockState();
        }
        return null;
    }

    private static BlockState stone(int x, int y, int z) {
        boolean in = (x == 0 || x == 1) && (z == 0 || z == 1);
        if (in && y >= 0 && y <= 6) {
            return y == 6 ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : y == 4 ? Blocks.CHISELED_DEEPSLATE.defaultBlockState() : Blocks.POLISHED_DEEPSLATE.defaultBlockState();
        }
        if (x >= -1 && x <= 2 && z >= -1 && z <= 2 && !in) {
            boolean corner = (x == -1 || x == 2) && (z == -1 || z == 2);
            if (y == 0) {
                return corner ? Blocks.SOUL_LANTERN.defaultBlockState() : Blocks.POLISHED_BLACKSTONE_SLAB.defaultBlockState();
            }
            if (y == 5 && !corner) {
                return Blocks.CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, x == -1 || x == 2 ? Direction.Axis.Z : Direction.Axis.X);
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- what was left behind

    /** Blades that were never taken home, standing where they fell. */
    static void blades(ServerLevel level, BlockPos centre) {
        clearBlades(level, centre);
        RandomSource random = RandomSource.create(centre.asLong());
        var items = List.of(Items.IRON_SWORD, Items.NETHERITE_SWORD, Items.STONE_SWORD, Items.IRON_SWORD, Items.NETHERITE_SHOVEL);
        for (int i = 0; i < 26; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = 7 + random.nextDouble() * 25;
            int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
            if (built(x, 0, z) != null || built(x, 1, z) != null || Math.abs(x) < 6 && z < -8) {
                continue;
            }
            CompoundTag tag = new CompoundTag();
            tag.putString("id", "minecraft:item_display");
            tag.put("item", new ItemStack(items.get(random.nextInt(items.size()))).save(new CompoundTag()));
            CompoundTag shape = new CompoundTag();
            // the item's picture points up and to the right: turned so its point goes into the ground, leaning a little
            org.joml.Quaternionf turn = new org.joml.Quaternionf().rotateY(random.nextFloat() * Mth.TWO_PI).rotateX((random.nextFloat() - 0.5f) * 0.6f).rotateZ((float) Math.toRadians(135) + (random.nextFloat() - 0.5f) * 0.5f);
            shape.put("left_rotation", floats(turn.x, turn.y, turn.z, turn.w));
            shape.put("right_rotation", floats(0, 0, 0, 1));
            float big = 1.15f + random.nextFloat() * 0.4f;
            shape.put("scale", floats(big, big, big));
            shape.put("translation", floats(0, 0.34f * big, 0));
            tag.put("transformation", shape);
            Vec3 at = Vec3.atBottomCenterOf(centre.offset(x, 0, z));
            var blade = EntityType.loadEntityRecursive(tag, level, e -> {
                e.moveTo(at.x, at.y, at.z, 0, 0);
                e.addTag(BLADE);
                return e;
            });
            if (blade != null) {
                level.addFreshEntity(blade);
            }
        }
    }

    private static final String BLADE = "noirm_ash_blade";

    static void clearBlades(ServerLevel level, BlockPos centre) {
        level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(centre).inflate(EDGE, 20, EDGE), e -> e.getTags().contains(BLADE)).forEach(net.minecraft.world.entity.Entity::discard);
    }

    private static ListTag floats(float... values) {
        ListTag list = new ListTag();
        for (float v : values) {
            list.add(FloatTag.valueOf(v));
        }
        return list;
    }

    // ---------------------------------------------------------------- shapes

    /** Below 0 inside an egg of those half-widths round the origin. */
    private static double ball(double x, double y, double z, double rx, double ry, double rz) {
        return Math.sqrt(x * x / (rx * rx) + y * y / (ry * ry) + z * z / (rz * rz)) - 1;
    }

    private static double tube(double x, double y, double z, double[] a, double[] b, double ra, double rb) {
        double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], px = x - a[0], py = y - a[1], pz = z - a[2];
        double t = Mth.clamp((px * ux + py * uy + pz * uz) / (ux * ux + uy * uy + uz * uz), 0, 1);
        double dx = px - ux * t, dy = py - uy * t, dz = pz - uz * t;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) - Mth.lerp(t, ra, rb);
    }

    private static double hash(int x, int z, int salt) {
        long h = x * 374761393L + z * 668265263L + salt * 2147483647L;
        h = (h ^ h >> 13) * 1274126177L;
        return ((h ^ h >> 16) & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    private static double noise(double x, double z, int salt) {
        int ix = Mth.floor(x), iz = Mth.floor(z);
        double fx = x - ix, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        return Mth.lerp(fz, Mth.lerp(fx, hash(ix, iz, salt), hash(ix + 1, iz, salt)), Mth.lerp(fx, hash(ix, iz + 1, salt), hash(ix + 1, iz + 1, salt)));
    }
}
