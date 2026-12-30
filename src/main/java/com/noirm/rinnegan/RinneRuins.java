package com.noirm.rinnegan;

import com.noirm.world.Destruction;
import com.noirm.world.village.VillageLoot;
import com.noirm.vfx.Vfx;
import com.noirm.world.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What comes down after a great wave has passed: trees that lie flat and all point away from the middle, boulders that were thrown up and land one after another,
 * heaps of what the houses were made of (there may be something under them), and now and then a chest, half buried.
 */
final class RinneRuins {
    private static final int MOST_TREES = 90, MOST_EMBERS = 160, KEEPS = 90;

    private record Trunk(BlockPos foot, List<BlockState> logs, Direction to) {}

    private final ServerLevel level;
    private final Vec3 at;
    private final RinneCrater crater;
    private final RandomSource random;
    /** A handful of what the houses were built from. */
    private final List<BlockState> walls = new ArrayList<>();
    private final List<Trunk> trunks = new ArrayList<>();
    private final List<BlockPos> embers = new ArrayList<>();
    private int built, water = Integer.MIN_VALUE, wet;

    RinneRuins(ServerLevel level, Vec3 at, RinneCrater crater) {
        this.level = level;
        this.at = at;
        this.crater = crater;
        this.random = RandomSource.create(BlockPos.containing(at).asLong() ^ level.getGameTime());
    }

    /** {@code state} stood in its way. */
    void was(BlockState state) {
        if (GroundWave.earth(state) || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || !GroundWave.flies(state) || !state.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                || state.is(Blocks.GLOWSTONE)) {
            return;
        }
        built++;
        if (walls.size() < KEEPS) {
            walls.add(state);
        } else if (random.nextInt(built) < KEEPS) { // (every block has the same chance to be one of them)
            walls.set(random.nextInt(KEEPS), state);
        }
    }

    void ember(BlockPos pos) {
        if (embers.size() < MOST_EMBERS) {
            embers.add(pos);
        } else {
            embers.set(random.nextInt(MOST_EMBERS), pos);
        }
    }

    /** There is water beside it, up to {@code y}. */
    void wet(int y) {
        wet++;
        water = Math.max(water, y);
    }

    /** The tree that stands at {@code foot} goes down: its leaves are blown away, its trunk will lie there. */
    void fell(ServerLevel level, BlockPos foot, List<BlockPos> gone, List<BlockState> what) {
        if (trunks.size() >= MOST_TREES) {
            return;
        }
        List<BlockState> logs = new ArrayList<>();
        BlockPos top = foot;
        while (logs.size() < 24 && level.getBlockState(top).is(BlockTags.LOGS)) {
            logs.add(level.getBlockState(top));
            top = top.above();
        }
        if (!level.getBlockState(top).is(BlockTags.LEAVES) && !level.getBlockState(top.above()).is(BlockTags.LEAVES) && !level.getBlockState(top.north()).is(BlockTags.LEAVES)) {
            return; // a post of a house
        }
        int r = logs.size() > 9 ? 5 : 3;
        for (BlockPos p : BlockPos.betweenClosed(foot.offset(-r, 0, -r), top.offset(r, 4, r))) {
            BlockState state = level.getBlockState(p);
            if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) && p.getY() > foot.getY() || state.is(Blocks.VINE)) {
                BlockPos leaf = p.immutable();
                if (Destruction.uproot(level, leaf, 3f) && random.nextInt(5) == 0) {
                    gone.add(leaf);
                    what.add(state);
                }
            }
        }
        double dx = foot.getX() + 0.5 - at.x, dz = foot.getZ() + 0.5 - at.z;
        Direction to = Math.abs(dx) > Math.abs(dz) * (0.7 + 0.6 * random.nextDouble()) ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
        trunks.add(new Trunk(foot.immutable(), logs, to));
    }

    // ---------------------------------------------------------------- when the wave has passed

    /** The wave is over: everything else comes down in the next seconds, and the world remembers the place. */
    void settle(LivingEntity caster) {
        RinneScars.Scar scar = RinneScars.of(level.getServer()).made(level, caster, at, crater, wet > 30 ? water : Integer.MIN_VALUE, embers, built);
        ArrayDeque<Runnable> next = new ArrayDeque<>();
        trunks.forEach(trunk -> next.add(() -> lie(trunk)));
        int rocks = Mth.clamp(Math.round(crater.ground / 6f), 4, 18), heaps = built < 60 ? 0 : Mth.clamp(built / 260, 3, 26);
        for (int i = 0; i < rocks; i++) {
            float a = (i + random.nextFloat()) * Mth.TWO_PI / rocks, u = 1.05f + 0.5f * random.nextFloat() * random.nextFloat();
            next.add(() -> thrown(a, u, 1.1f + 1.5f * random.nextFloat() * Math.min(1f, crater.ground / 40f)));
        }
        for (int i = 0; i < heaps; i++) {
            float a = random.nextFloat() * Mth.TWO_PI, u = i % 3 == 0 ? 0.6f + 0.3f * random.nextFloat() : 1.02f + 0.4f * random.nextFloat();
            boolean chest = i % 9 == 4;
            next.add(() -> heap(a, u, 1.5f + 1.3f * random.nextFloat(), scar, chest));
        }
        int every = 2;
        for (int i = 0; !next.isEmpty(); i++) {
            Runnable one = next.poll();
            RinneClock.later(level, 2 + i * every, one);
        }
    }

    private BlockPos ground(float a, float u) {
        int dx = Math.round(Mth.cos(a) * 100), dz = Math.round(Mth.sin(a) * 100);
        float d = crater.edge(dx, dz) * u;
        int x = Mth.floor(at.x + Mth.cos(a) * d), z = Mth.floor(at.z + Mth.sin(a) * d);
        return Land.chunkReady(level, x >> 4, z >> 4) ? new BlockPos(x, GroundWave.soil(level, x, z), z) : null;
    }

    private void lie(Trunk trunk) {
        BlockPos p = trunk.foot;
        int gap = random.nextInt(3) == 0 ? 0 : 1; // a stump, and then the trunk
        int y = Integer.MIN_VALUE;
        for (int i = 0; i < trunk.logs.size(); i++) {
            BlockPos on = p.relative(trunk.to, i + 1 + gap);
            int land = GroundWave.soil(level, on.getX(), on.getZ()) + 1;
            y = y == Integer.MIN_VALUE ? land : Mth.clamp(land, y - 1, y + 1);
            if (Math.abs(land - y) > 2) {
                return;
            }
            BlockPos spot = new BlockPos(on.getX(), Math.max(y, land), on.getZ());
            BlockState log = trunk.logs.get(i);
            if (log.hasProperty(RotatedPillarBlock.AXIS) && level.getBlockState(spot).canBeReplaced() && level.getFluidState(spot).isEmpty()) {
                Destruction.lay(level, spot, log.setValue(RotatedPillarBlock.AXIS, trunk.to.getAxis()));
            }
        }
        if (random.nextInt(6) == 0) {
            level.playSound(null, p, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 2.5f, 0.5f + 0.2f * random.nextFloat());
        }
    }

    private BlockState rock(BlockPos p) {
        BlockState state = crater.heaped(p.getX() + p.getY() * 3, p.getZ() - p.getY() * 5, false);
        return state.is(Blocks.ROOTED_DIRT) || state.is(Blocks.DIRT) ? Blocks.COBBLESTONE.defaultBlockState() : state;
    }

    /** A boulder that has been up there all the while comes down. */
    private void thrown(float a, float u, float r) {
        BlockPos to = ground(a, u);
        if (to == null || !level.getFluidState(to.above()).isEmpty()) {
            return;
        }
        List<BlockPos> where = new ArrayList<>();
        List<BlockState> what = new ArrayList<>();
        int n = Mth.ceil(r);
        for (BlockPos p : BlockPos.betweenClosed(-n, -n, -n, n, n, n)) {
            if (p.getX() * p.getX() + p.getY() * p.getY() * 1.3f + p.getZ() * p.getZ() <= r * r * (0.8f + 0.4f * random.nextFloat())) {
                where.add(to.offset(p));
                what.add(rock(to.offset(p)));
            }
        }
        if (where.isEmpty()) {
            return;
        }
        int ticks = 30 + random.nextInt(22);
        Rinnegan.near(level, at, 256, RinnePackets.Hang.over(at.add(0, 2, 0), to, where, what, Vec3.atCenterOf(to), ticks));
        RinneClock.later(level, ticks, () -> {
            for (int i = 0; i < where.size(); i++) {
                BlockState there = level.getBlockState(where.get(i));
                if (there.canBeReplaced() || GroundWave.earth(there)) {
                    Destruction.lay(level, where.get(i), what.get(i));
                }
            }
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, what.get(0)), to.getX() + 0.5, to.getY() + 1.2, to.getZ() + 0.5, 50, r * 0.6, 0.4, r * 0.6, 0.2);
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, to.getX() + 0.5, to.getY() + 1, to.getZ() + 0.5, 9, r * 0.6, 0.2, r * 0.6, 0.02);
            level.playSound(null, to, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 1.6f, 0.5f + 0.2f * random.nextFloat());
            Vfx.quake(level, Vec3.atCenterOf(to), 0.3f, 26);
        });
    }

    /** What is left of a house. */
    private void heap(float a, float u, float r, RinneScars.Scar scar, boolean chest) {
        BlockPos to = ground(a, u);
        if (to == null || walls.isEmpty() || !level.getFluidState(to.above()).isEmpty()) {
            return;
        }
        Set<BlockPos> laid = new HashSet<>();
        int n = Mth.ceil(r) + 1;
        for (int dx = -n; dx <= n; dx++) {
            for (int dz = -n; dz <= n; dz++) {
                float d = Mth.sqrt(dx * dx + dz * dz) / r;
                int high = Math.round((1.15f - d) * r * (0.6f + 0.7f * random.nextFloat()));
                int y = GroundWave.soil(level, to.getX() + dx, to.getZ() + dz);
                if (Math.abs(y - to.getY()) > 3) {
                    continue;
                }
                for (int k = 1; k <= high; k++) {
                    BlockPos p = new BlockPos(to.getX() + dx, y + k, to.getZ() + dz);
                    if (level.getBlockState(p).canBeReplaced() || Destruction.isFragile(level.getBlockState(p))) {
                        BlockState one = random.nextInt(5) < 3 ? walls.get(random.nextInt(walls.size())) : rock(p);
                        if (Destruction.lay(level, p, one)) {
                            laid.add(p);
                        }
                    }
                }
            }
        }
        if (laid.isEmpty() || !Destruction.scars(level)) {
            return;
        }
        level.playSound(null, to, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.4f, 0.6f);
        if (chest) {
            BlockPos box = new BlockPos(to.getX(), GroundWave.soil(level, to.getX(), to.getZ()) + 1, to.getZ());
            for (int i = 0; i < 6 && !level.getBlockState(box.above()).isAir(); i++) { // it looks out of the top of the heap
                box = box.above();
            }
            level.setBlock(box, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.from2DDataValue(random.nextInt(4))), Block.UPDATE_ALL);
            RandomizableContainerBlockEntity.setLootTable(level, random, box, random.nextBoolean() ? VillageLoot.HOUSE : VillageLoot.STOREHOUSE);
        } else if (scar != null) {
            scar.spot(to.above());
        }
    }
}
