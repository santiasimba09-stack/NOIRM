package com.noirm.world.ground;

import com.noirm.registry.NoirmBlocks;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.world.Destruction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What jutsu and big hits do to the ground (docs/WAVE_SENRIGAN_1.md): wide, never deep. A crater is at most {@link #DEEP} blocks
 * deep, a very strong one {@link #DEEPEST}, counted from how high the land was before the fight ({@link GroundMemory}), so
 * holes never add up to a shaft. What it can't dig down it spends sideways. Around it the earth cracks and slabs stand up, and
 * pieces fly, by kind of jutsu. What stands above the ground (a wall, a tree, a cliff in the way) breaks as a ball, and where
 * a block is too hard, its share goes to the softer ones beside it. Only the great arts ({@link Destruction#great}) dig a pit.
 */
public final class Craters {
    public static final int DEEP = 2, DEEPEST = 4;
    static final int NOTHING = Integer.MIN_VALUE;
    private static final int BURSTS = 14, FLYING = 26;

    /** How a blow treats the ground: {wider than the ball by, depth, cracks (how many, how long), share of slabs on the rim, force of what flies}. */
    public enum Kind {
        /** An explosion: a bowl, a rim of slabs, rubble all round. */
        BLAST(1.35f, 2, 5, 0.5f, 0.24f, 0.55f),
        /** A body or a fist driven into the ground: broken plates, long cracks, little flies. */
        SLAM(1.25f, 2, 7, 0.9f, 0.4f, 0.3f),
        /** Fire: shallow and wide. */
        BURN(1.25f, 1, 0, 0f, 0.06f, 0.3f),
        /** Lightning: a small hole with long forks. */
        SHOCK(0.9f, 1, 8, 1.7f, 0.1f, 0.4f),
        /** A blade of wind, a beam: a furrow along its way ({@link #furrow}). */
        CUT(0.8f, 1, 2, 0.6f, 0.2f, 0.35f);

        final float wide, reach, rim, force;
        final int depth, cracks;

        Kind(float wide, int depth, int cracks, float reach, float rim, float force) {
            this.wide = wide;
            this.depth = depth;
            this.cracks = cracks;
            this.reach = reach;
            this.rim = rim;
            this.force = force;
        }
    }

    private Craters() {}

    // ---------------------------------------------------------------- reading the ground

    /** Ground, as opposed to a tree, a plant, water or air. */
    static boolean solid(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && !Destruction.isFragile(state) && !state.is(BlockTags.LOGS) && !state.getCollisionShape(level, pos).isEmpty();
    }

    /** The slabs jutsu leave: half blocks that anybody can walk over. */
    static boolean loose(BlockState state) {
        return state.is(NoirmBlocks.TORN_EARTH.get());
    }

    /** The y of the highest ground block in this column between {@code y + up} and {@code y - down} with room over it, or {@link #NOTHING}. */
    static int top(ServerLevel level, int x, int y, int z, int up, int down) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        if (solid(level, pos)) {
            for (int i = 1; i <= up; i++) {
                if (!solid(level, pos.setY(y + i))) {
                    return y + i - 1;
                }
            }
            return up == 0 && !solid(level, pos.setY(y + 1)) ? y : NOTHING; // it goes on: a wall, a cliff
        }
        for (int i = 1; i <= down; i++) {
            if (solid(level, pos.setY(y - i))) {
                return y - i;
            }
        }
        return NOTHING;
    }

    // ---------------------------------------------------------------- digging

    private static final class Dig {
        final ServerLevel level;
        final GroundMemory memory;
        final float hardness;
        final int most;
        final RandomSource random;
        final List<BlockPos> from = new ArrayList<>();
        final List<BlockState> what = new ArrayList<>();
        final Set<Long> touched = new HashSet<>();
        int broken, hard;

        Dig(ServerLevel level, float hardness, int most) {
            this.level = level;
            this.memory = GroundMemory.of(level);
            this.hardness = hardness;
            this.most = most;
            this.random = level.random;
        }

        /** Takes one block. False if it is too hard or can't go. */
        boolean take(BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !state.getFluidState().isEmpty()) {
                return true;
            }
            float h = state.getDestroySpeed(level, pos);
            if (state.hasBlockEntity() || h < 0 || h > hardness) {
                hard++;
                return false;
            }
            BlockPos at = pos.immutable();
            if (Destruction.dig(level, at)) {
                broken++;
                if (from.size() < 600) {
                    from.add(at);
                    what.add(state);
                }
            }
            return true;
        }

        /** Digs a column whose ground is at {@code g} today, {@code depth} blocks below what it was before the fight. */
        void column(int x, int g, int z, int depth) {
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, g, z);
            int was = memory.ground(level, x, z, g, level.getBlockState(pos));
            int floor = Math.max(was - Math.min(depth, most), was - DEEPEST);
            touched.add(BlockPos.asLong(x, 0, z));
            if (level.getBlockState(pos.setY(g + 1)).canBeReplaced() && level.getFluidState(pos).isEmpty() && !level.getBlockState(pos).isAir()) {
                Destruction.dig(level, pos.immutable()); // the flower on it
            }
            for (int y = g; y > floor; y--) {
                if (!take(pos.setY(y))) {
                    return;
                }
            }
        }
    }

    /** One blow of ball radius {@code radius} at {@code center}. Returns how many blocks went. */
    public static int dig(ServerLevel level, Vec3 center, float radius, float power, Kind kind) {
        if (!Destruction.enabled(level) || radius < 0.8f) {
            return 0;
        }
        radius = Math.min(radius, Destruction.MAX_CRATER_RADIUS);
        int cx = Mth.floor(center.x), cy = Mth.floor(center.y), cz = Mth.floor(center.z);
        int depth = radius < 1.9f ? 1 : radius >= 7f && kind == Kind.BLAST && power >= 3f ? 3 : kind.depth;
        Dig dig = new Dig(level, Destruction.maxHardness(power), Math.max(DEEP, depth));

        int foot = top(level, cx, cy, cz, 3, (int) Math.ceil(radius) + 1);
        boolean ground = foot != NOTHING;
        if (!ground) {
            foot = cy - (int) Math.ceil(radius) - 1; // in the air, or deep in a wall: only the ball
        }
        double height = Math.max(0, center.y - (foot + 1));
        double wide = ground ? radius * kind.wide * Math.sqrt(Math.max(0, 1 - Mth.square(height / (radius * 1.15)))) : 0;

        // What stands over the ground breaks as a ball.
        int r = (int) Math.ceil(radius);
        List<BlockPos> soft = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(cx - r, ground ? Math.max(foot + 1, cy - r) : cy - r, cz - r, cx + r, cy + r, cz + r)) {
            double d = Math.sqrt(pos.distToCenterSqr(center));
            if (d <= radius * (0.78 + 0.22 * dig.random.nextDouble()) && !level.getBlockState(pos).isAir()
                    && (!ground || pos.getY() > slope(level, pos.getX(), foot, pos.getZ()))) {
                dig.take(pos);
            }
        }
        // The ground: wide, and never deep.
        List<int[]> settled = new ArrayList<>();
        double phase = dig.random.nextDouble() * Math.PI * 2;
        int w = (int) Math.ceil(wide);
        for (int x = cx - w; x <= cx + w; x++) {
            for (int z = cz - w; z <= cz + w; z++) {
                double dx = x + 0.5 - center.x, dz = z + 0.5 - center.z, d = Math.sqrt(dx * dx + dz * dz);
                double edge = wide * ragged(Math.atan2(dz, dx) + phase);
                if (d > edge) {
                    continue;
                }
                int g = slope(level, x, foot, z);
                if (g != NOTHING) {
                    double t = d / edge, one = 1 / Math.max(1, edge);
                    dig.column(x, g, z, t < 0.6 ? depth : t < 0.82 ? Math.max(1, depth - 1) : 1);
                    boolean step = t > 1 - one || depth > 1 && t < 0.6 && t > 0.6 - one || depth > 2 && t < 0.82 && t > 0.82 - one;
                    settled.add(new int[] {x, foot, z, step ? 1 : 0});
                }
            }
        }
        for (int[] c : settled) {
            crumble(dig, c[0], c[1], c[2], c[3] == 1);
        }
        if (dig.hard > 0) {
            sideways(dig, center, foot, ground, Math.max(radius, wide), Math.min(dig.hard, 90));
        }
        if (ground && dig.broken > 3) {
            dress(dig, center, foot, wide, kind);
        }
        finish(dig, center, kind);
        return dig.broken;
    }

    /** The ground of a column near a blow whose foot is at {@code foot}: a wall or a house counts as standing on it. */
    private static int slope(ServerLevel level, int x, int foot, int z) {
        int g = top(level, x, foot, z, 3, 4);
        return g == NOTHING && solid(level, new BlockPos(x, foot, z)) ? foot : g; // something high stands here
    }

    private static double ragged(double a) {
        return 0.86 + 0.08 * Math.sin(a * 3) + 0.06 * Math.sin(a * 7 + 1.3);
    }

    /** Too hard to break: the blow goes into the softer blocks beside it, nearest first. */
    private static void sideways(Dig dig, Vec3 center, int foot, boolean ground, double reach, int budget) {
        int r = (int) Math.ceil(reach * 1.6);
        int cx = Mth.floor(center.x), cy = Mth.floor(center.y), cz = Mth.floor(center.z);
        List<BlockPos> beside = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(cx - r, ground ? foot : cy - r, cz - r, cx + r, cy + r, cz + r)) {
            double d = pos.distToCenterSqr(center);
            if (d > r * r || dig.level.getBlockState(pos).isAir() || dig.touched.contains(BlockPos.asLong(pos.getX(), 0, pos.getZ()))) {
                continue;
            }
            float h = dig.level.getBlockState(pos).getDestroySpeed(dig.level, pos);
            if (h >= 0 && h <= dig.hardness && open(dig.level, pos)) {
                beside.add(pos.immutable());
            }
        }
        beside.sort(java.util.Comparator.comparingDouble(p -> p.distToCenterSqr(center)));
        int hard = dig.hard;
        for (BlockPos pos : beside) {
            if (budget-- <= 0) {
                break;
            }
            int g = ground ? slope(dig.level, pos.getX(), foot, pos.getZ()) : NOTHING;
            if (g != NOTHING && pos.getY() <= g) {
                dig.column(pos.getX(), g, pos.getZ(), 1);
            } else {
                dig.take(pos);
            }
        }
        dig.hard = hard;
    }

    private static boolean open(ServerLevel level, BlockPos pos) {
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
            if (level.getBlockState(pos.relative(side)).isAir()) {
                return true;
            }
        }
        return false;
    }

    /** Fire has burnt this grass away: the land remembers that it grew here. */
    public static void scorched(ServerLevel level, BlockPos pos, BlockState grass) {
        GroundMemory.of(level).ground(level, pos.getX(), pos.getZ(), pos.getY(), grass);
    }

    // ---------------------------------------------------------------- what it looks like

    /** The half block that earth or rock of this kind breaks into. */
    private static BlockState plate(BlockState ground) {
        Block slab = ground.is(BlockTags.DIRT) || ground.is(Blocks.CLAY) || ground.is(Blocks.SNOW_BLOCK) ? NoirmBlocks.TORN_EARTH.get()
                : ground.is(Blocks.RED_SAND) || ground.is(Blocks.RED_SANDSTONE) ? Blocks.RED_SANDSTONE_SLAB
                : ground.is(BlockTags.SAND) || ground.is(Blocks.SANDSTONE) ? Blocks.SANDSTONE_SLAB
                : ground.is(Blocks.DEEPSLATE) ? Blocks.COBBLED_DEEPSLATE_SLAB
                : ground.is(BlockTags.BASE_STONE_OVERWORLD) || ground.is(Blocks.GRAVEL) || ground.is(Blocks.COBBLESTONE) ? Blocks.COBBLESTONE_SLAB : null;
        return slab == null ? null : GroundMemory.slab(slab);
    }

    /** What fell back in: half blocks at the foot of each step, so anybody can walk out, and stones in the earth. */
    private static void crumble(Dig dig, int x, int foot, int z, boolean step) {
        int g = top(dig.level, x, foot, z, 2, 6);
        if (g == NOTHING) {
            return;
        }
        BlockPos at = new BlockPos(x, g, z);
        BlockState floor = dig.level.getBlockState(at), slab = plate(floor);
        if (step && slab != null && dig.random.nextFloat() < 0.55f && dig.level.getBlockState(at.above()).isAir() && clear(dig.level, at.above())) {
            Destruction.shape(dig.level, at.above(), slab);
        } else if (floor.is(Blocks.DIRT) && dig.random.nextInt(6) == 0) {
            Destruction.shape(dig.level, at, Blocks.COARSE_DIRT.defaultBlockState());
        }
    }

    /** Slabs stand up on the rim, and cracks run out from it. Only half blocks, so nobody trips. */
    private static void dress(Dig dig, Vec3 center, int foot, double wide, Kind kind) {
        int w = (int) Math.ceil(wide * 1.3) + 1;
        double inner = wide * 0.86, outer = wide * 1.16 + 0.8;
        for (int x = Mth.floor(center.x) - w; x <= center.x + w; x++) {
            for (int z = Mth.floor(center.z) - w; z <= center.z + w; z++) {
                double d = Math.hypot(x + 0.5 - center.x, z + 0.5 - center.z);
                if (d > inner && d < outer && dig.random.nextFloat() < kind.rim && !dig.touched.contains(BlockPos.asLong(x, 0, z))) {
                    raise(dig, x, foot, z);
                }
            }
        }
        double turn = dig.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < kind.cracks; i++) {
            crack(dig, center, foot, turn + Math.PI * 2 * i / kind.cracks + (dig.random.nextDouble() - 0.5) * 0.5, wide * 0.9,
                    wide * (1 + kind.reach * (0.6 + 0.6 * dig.random.nextDouble())) + 1);
        }
    }

    private static void raise(Dig dig, int x, int foot, int z) {
        int g = top(dig.level, x, foot, z, 2, 3);
        if (g == NOTHING || dig.memory.remembered(x, z) != null) {
            return; // it stands up once, not once per blow
        }
        BlockPos on = new BlockPos(x, g + 1, z);
        BlockState top = dig.level.getBlockState(on.below()), slab = plate(top);
        if (slab != null && (dig.level.getBlockState(on).isAir() || Destruction.isFragile(dig.level.getBlockState(on))) && clear(dig.level, on)) {
            dig.memory.ground(dig.level, x, z, g, top);
            Destruction.shape(dig.level, on, slab);
        }
    }

    private static void crack(Dig dig, Vec3 center, int foot, double angle, double from, double to) {
        for (double d = from; d < to; d += 0.7) {
            angle += (dig.random.nextDouble() - 0.5) * 0.34;
            int x = Mth.floor(center.x + Math.cos(angle) * d), z = Mth.floor(center.z + Math.sin(angle) * d);
            groove(dig, x, foot, z);
        }
    }

    /** A crack: the top half of the ground block is gone. */
    private static void groove(Dig dig, int x, int foot, int z) {
        int g = top(dig.level, x, foot, z, 2, 3);
        if (g == NOTHING) {
            return;
        }
        BlockPos at = new BlockPos(x, g, z);
        BlockState top = dig.level.getBlockState(at), slab = plate(top);
        if (slab != null && !dig.level.getBlockState(at.above()).getFluidState().isSource()) {
            dig.memory.ground(dig.level, x, z, g, top);
            if (Destruction.isFragile(dig.level.getBlockState(at.above()))) {
                Destruction.dig(dig.level, at.above());
            }
            Destruction.shape(dig.level, at, slab);
        }
    }

    private static boolean clear(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty();
    }

    /** A furrow along the way of a blade of wind or a beam: {@code half} blocks to each side, from {@code from} to {@code to}. */
    public static int furrow(ServerLevel level, Vec3 from, Vec3 to, float half, float power) {
        if (!Destruction.enabled(level)) {
            return 0;
        }
        Dig dig = new Dig(level, Destruction.maxHardness(power), 1);
        Vec3 way = new Vec3(to.x - from.x, 0, to.z - from.z);
        double length = way.length();
        if (length < 0.5) {
            return 0;
        }
        way = way.scale(1 / length);
        int foot = top(level, Mth.floor(from.x), Mth.floor(from.y), Mth.floor(from.z), 2, 4);
        for (double d = 0; d <= length && foot != NOTHING; d += 0.5) {
            double here = half * Math.sin(Math.PI * Mth.clamp((d + 0.6) / (length + 1.2), 0, 1)); // thin at both ends
            for (double s = -here - 0.8; s <= here + 0.8; s += 0.5) {
                int x = Mth.floor(from.x + way.x * d - way.z * s), z = Mth.floor(from.z + way.z * d + way.x * s);
                if (dig.touched.contains(BlockPos.asLong(x, 0, z))) {
                    continue;
                }
                int g = top(level, x, foot, z, 2, 3);
                if (g == NOTHING) {
                    continue;
                }
                if (Math.abs(s) <= here) {
                    dig.column(x, g, z, 1);
                    foot = Math.abs(s) < 0.3 ? g : foot;
                } else if (dig.random.nextInt(3) == 0) {
                    groove(dig, x, g, z);
                }
            }
        }
        finish(dig, from.lerp(to, 0.5), Kind.CUT);
        return dig.broken;
    }

    /** Sound, dust and the pieces in the air: a fixed amount, however big it was. */
    private static void finish(Dig dig, Vec3 center, Kind kind) {
        if (dig.broken == 0) {
            return;
        }
        ServerLevel level = dig.level;
        level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 0.6f, 0.8f);
        int n = dig.from.size();
        for (int i = 0; i < Math.min(n, BURSTS); i++) {
            int at = dig.random.nextInt(n);
            BlockPos pos = dig.from.get(at);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, dig.what.get(at)), pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                    Math.min(16, 4 + n / 12), 0.7, 0.4, 0.7, 0.12);
        }
        if (n < 6) {
            return;
        }
        List<BlockPos> from = new ArrayList<>();
        List<BlockState> what = new ArrayList<>();
        for (int i = 0; i < Math.min(FLYING, 3 + n / 5); i++) {
            int at = dig.random.nextInt(n);
            if (!Destruction.isFragile(dig.what.get(at))) {
                from.add(dig.from.get(at));
                what.add(dig.what.get(at));
            }
        }
        if (!from.isEmpty()) {
            RinnePackets.throwBlocks(level, center.add(0, -0.6, 0), kind.force, from, what);
        }
    }
}
