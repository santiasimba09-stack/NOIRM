package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import com.noirm.world.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What leaves the ground while a great push gathers: first leaves and tiles, then pieces of the land, then trees with their roots and whole roofs, and all
 * of it hangs round whoever is about to let go. The blocks are really gone from where they were. Broken off, every one of them falls back to its place;
 * let loose, they go with the push.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
final class RinneLift {
    /** Blocks in the air at most, for one push. */
    private static final int MOST = 1100, PIECE = 130;
    /** How far round their feet things are taken from. */
    private static final int NEAR = 5, FAR = 38;
    /** Ticks they need to fall back. */
    static final int FALLS = 16;

    private record Taken(BlockPos at, BlockState was) {}

    private static final Map<UUID, RinneLift> RUNNING = new HashMap<>();

    private final ServerLevel level;
    private final LivingEntity caster;
    private final Vec3 at;
    private final List<Taken> taken = new ArrayList<>();
    /** Where roofs and trees stand, the nearest first; and where only the roof's skin or the leaves can be reached. */
    private final ArrayDeque<BlockPos> roofs = new ArrayDeque<>(), trees = new ArrayDeque<>();
    private final RandomSource random;
    private int pieces;

    private RinneLift(ServerLevel level, LivingEntity caster, Vec3 at) {
        this.level = level;
        this.caster = caster;
        this.at = at;
        this.random = RandomSource.create(level.getGameTime() ^ caster.getUUID().hashCode());
        look();
    }

    static void begin(ServerLevel level, LivingEntity caster, Vec3 at) {
        if (Destruction.enabled(level) && !RUNNING.containsKey(caster.getUUID())) {
            RUNNING.put(caster.getUUID(), new RinneLift(level, caster, at));
        }
    }

    /** {@code share}: how much of the gathering is over, 0-1. */
    static void gathers(LivingEntity caster, int ticks, float share) {
        RinneLift lift = RUNNING.get(caster.getUUID());
        if (lift != null) {
            lift.tick(ticks, share);
        }
    }

    static boolean lifts(LivingEntity caster) {
        return RUNNING.containsKey(caster.getUUID());
    }

    // ---------------------------------------------------------------- what is there to take

    /** A roof is something that lies over a room; a tree is a trunk with leaves on it. */
    private void look() {
        List<BlockPos> found = new ArrayList<>(), woods = new ArrayList<>();
        for (int dx = -FAR; dx <= FAR; dx += 3) {
            for (int dz = -FAR; dz <= FAR; dz += 3) {
                if (dx * dx + dz * dz > FAR * FAR) {
                    continue;
                }
                int x = Mth.floor(at.x) + dx, z = Mth.floor(at.z) + dz;
                if (!Land.chunkReady(level, x >> 4, z >> 4)) {
                    continue;
                }
                BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
                BlockState state = level.getBlockState(top);
                if (state.is(BlockTags.LEAVES)) {
                    woods.add(top);
                } else if (top.getY() > at.y + 2 && top.getY() < at.y + 34 && !natural(state) && hollow(top)) {
                    found.add(top);
                }
            }
        }
        java.util.Comparator<BlockPos> near = java.util.Comparator.comparingDouble(p -> p.distToCenterSqr(at.x, p.getY(), at.z));
        found.sort(near);
        woods.sort(near);
        apart(found, roofs, 8, 12);
        apart(woods, trees, 6, 9);
    }

    private static void apart(List<BlockPos> from, ArrayDeque<BlockPos> to, int gap, int most) {
        for (BlockPos p : from) {
            if (to.size() < most && to.stream().noneMatch(q -> Math.abs(q.getX() - p.getX()) < gap && Math.abs(q.getZ() - p.getZ()) < gap)) {
                to.add(p);
            }
        }
    }

    private boolean hollow(BlockPos top) {
        for (int down = 1; down < 9; down++) {
            if (level.getBlockState(top.below(down)).isAir()) {
                return true;
            }
        }
        return false;
    }

    static boolean natural(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.SAND) || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)
                || state.is(net.minecraft.world.level.block.Blocks.GRAVEL) || state.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK) || !state.getFluidState().isEmpty();
    }

    /** Can it be carried through the air as it is? */
    private boolean goes(BlockPos p, BlockState state) {
        return !state.isAir() && GroundWave.flies(state) && !state.hasBlockEntity() && state.getDestroySpeed(level, p) >= 0 && state.getDestroySpeed(level, p) < 30
                && !(state.getBlock() instanceof DoorBlock) && !(state.getBlock() instanceof BedBlock) && !(state.getBlock() instanceof DoublePlantBlock);
    }

    // ---------------------------------------------------------------- one after another

    private void tick(int ticks, float share) {
        if (taken.size() >= MOST || share >= 0.97f) {
            return;
        }
        if (ticks % 3 == 0 && share > 0.04f) { // leaves and tiles
            BlockPos p = loose();
            if (p != null) {
                piece(List.of(p), 5 + 12 * random.nextFloat(), 4 + 16 * random.nextFloat());
            }
        }
        if (share > 0.26f && ticks % (share > 0.6f ? 7 : 12) == 0) { // the land itself
            ground(share);
        }
        if (share > 0.36f && ticks % 22 == 4 && !trees.isEmpty()) {
            piece(tree(trees.poll()), 15 + 9 * random.nextFloat(), 6 + 10 * random.nextFloat());
        }
        if (share > 0.52f && ticks % 13 == 6 && !roofs.isEmpty()) {
            List<BlockPos> roof = roof(roofs.poll());
            if (roof.size() > 8) {
                piece(roof, 13 + 12 * random.nextFloat(), 10 + 12 * random.nextFloat());
                RinneArts.sound(level, Vec3.atCenterOf(roof.get(0)), NoirmSounds.RINNE_BEAST_SPLIT.get(), 2.2f, 0.55f + 0.2f * random.nextFloat());
                Vfx.quake(level, at, 0.25f, 60);
            }
        }
    }

    private BlockPos loose() {
        for (int i = 0; i < 6; i++) {
            float a = random.nextFloat() * Mth.TWO_PI, d = NEAR + (FAR - NEAR) * Mth.sqrt(random.nextFloat());
            int x = Mth.floor(at.x + Mth.cos(a) * d), z = Mth.floor(at.z + Mth.sin(a) * d);
            if (!Land.chunkReady(level, x >> 4, z >> 4)) {
                continue;
            }
            BlockPos p = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
            BlockState state = level.getBlockState(p);
            if (Math.abs(p.getY() - at.y) < 32 && goes(p, state) && (state.is(BlockTags.LEAVES) || p.getY() > at.y + 2 && !natural(state) || random.nextInt(3) == 0)) {
                return p;
            }
        }
        return null;
    }

    /** A lump of what they stand on, larger the longer it goes on. */
    private void ground(float share) {
        float a = random.nextFloat() * Mth.TWO_PI, d = NEAR + (FAR * 0.7f - NEAR) * random.nextFloat();
        int x = Mth.floor(at.x + Mth.cos(a) * d), z = Mth.floor(at.z + Mth.sin(a) * d);
        if (!Land.chunkReady(level, x >> 4, z >> 4)) {
            return;
        }
        BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        if (Math.abs(top.getY() - at.y) > 12 || !natural(level.getBlockState(top))) {
            return;
        }
        float r = 0.8f + 1.9f * share * random.nextFloat();
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(top.offset(-3, -3, -3), top.offset(3, 1, 3))) {
            float rx = p.getX() - x, ry = (p.getY() - top.getY()) * 1.1f, rz = p.getZ() - z;
            if (rx * rx + ry * ry + rz * rz <= r * r * (0.75f + 0.5f * random.nextFloat())) {
                out.add(p.immutable());
            }
        }
        piece(out, 7 + 14 * random.nextFloat(), 2 + 16 * random.nextFloat());
        level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, level.getBlockState(top.below(2))), x + 0.5, top.getY() + 1, z + 0.5, 18, r * 0.5, 0.2, r * 0.5, 0.05);
        level.playSound(null, x, top.getY(), z, net.minecraft.sounds.SoundEvents.ROOTED_DIRT_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1.6f, 0.5f + 0.2f * random.nextFloat());
    }

    /** The top of a house: everything of it that hangs together, from its ridge three blocks down. */
    private List<BlockPos> roof(BlockPos top) {
        return together(top, p -> p.getY() > top.getY() - 5 && Math.abs(p.getX() - top.getX()) <= 5 && Math.abs(p.getZ() - top.getZ()) <= 5
                && p.getY() > at.y + 2 && !natural(level.getBlockState(p)), PIECE, false);
    }

    private List<BlockPos> tree(BlockPos top) {
        List<BlockPos> out = together(top, p -> {
            BlockState state = level.getBlockState(p);
            return (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) && Math.abs(p.getX() - top.getX()) <= 4 && Math.abs(p.getZ() - top.getZ()) <= 4;
        }, PIECE, true);
        BlockPos foot = out.stream().filter(p -> level.getBlockState(p).is(BlockTags.LOGS)).min(java.util.Comparator.comparingInt(BlockPos::getY)).orElse(null);
        if (foot != null) { // with the ground its roots are in
            for (BlockPos p : BlockPos.betweenClosed(foot.offset(-1, -2, -1), foot.offset(1, -1, 1))) {
                if (natural(level.getBlockState(p)) && (p.getY() == foot.getY() - 1 || p.getX() == foot.getX() && p.getZ() == foot.getZ())) {
                    out.add(p.immutable());
                }
            }
        }
        return out;
    }

    private List<BlockPos> together(BlockPos from, java.util.function.Predicate<BlockPos> in, int most, boolean corners) {
        List<BlockPos> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(from));
        while (!next.isEmpty() && out.size() < most) {
            BlockPos p = next.poll();
            if (!seen.add(p) || !in.test(p) || !goes(p, level.getBlockState(p))) {
                continue;
            }
            out.add(p);
            for (Direction side : Direction.values()) {
                next.add(p.relative(side));
                if (corners && side.getAxis().isHorizontal()) {
                    next.add(p.relative(side).above());
                }
            }
        }
        return out;
    }

    /** {@code blocks} leave the world and hang there, {@code far} from the middle and {@code up} over the ground. */
    private void piece(List<BlockPos> blocks, float far, float up) {
        List<BlockPos> where = new ArrayList<>();
        List<BlockState> what = new ArrayList<>();
        for (BlockPos p : blocks) {
            BlockState state = level.getBlockState(p);
            if (goes(p, state) && where.size() + taken.size() < MOST) {
                where.add(p);
                what.add(state);
            }
        }
        if (where.isEmpty()) {
            return;
        }
        for (int i = 0; i < where.size(); i++) {
            taken.add(new Taken(where.get(i), what.get(i)));
            level.setBlock(where.get(i), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        BlockPos pivot = where.get(where.size() / 2);
        double a = Math.atan2(pivot.getZ() + 0.5 - at.z, pivot.getX() + 0.5 - at.x) + (random.nextFloat() - 0.5f) * 0.5f;
        Vec3 hang = at.add(Math.cos(a) * far, up, Math.sin(a) * far);
        Rinnegan.near(level, at, 256, RinnePackets.Hang.up(caster.getId(), pieces++, at, pivot, where, what, hang));
    }

    // ---------------------------------------------------------------- and then

    /** It is let loose: all of that goes with it. */
    static void loose(LivingEntity caster, float force) {
        RinneLift lift = RUNNING.remove(caster.getUUID());
        if (lift != null) {
            Rinnegan.near(lift.level, lift.at, 256, RinnePackets.Hang.ends(caster.getId(), lift.at, force));
        }
    }

    /** It was broken off: everything falls, and lies where it was. */
    static void drop(LivingEntity caster) {
        RinneLift lift = RUNNING.remove(caster.getUUID());
        if (lift != null) {
            Rinnegan.near(lift.level, lift.at, 256, RinnePackets.Hang.ends(caster.getId(), lift.at, 0f));
            RinneClock.later(lift.level, FALLS, lift::back);
            FALLING.add(lift);
        }
    }

    private static final List<RinneLift> FALLING = new ArrayList<>();

    private void back() {
        for (Taken one : taken) {
            if (level.getBlockState(one.at).isAir() || level.getBlockState(one.at).canBeReplaced()) {
                level.setBlock(one.at, one.was, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        if (!taken.isEmpty() && level.players().size() > 0) {
            RinneArts.sound(level, at, NoirmSounds.RINNE_HUSK_STEP.get(), 3f, 0.8f);
            Vfx.quake(level, at, 0.6f, 60);
        }
        taken.clear();
        FALLING.remove(this);
    }

    /** Nothing may stay in the air when the world is put away. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void liftStops(ServerStoppingEvent event) {
        List.copyOf(RUNNING.values()).forEach(RinneLift::back);
        List.copyOf(FALLING).forEach(RinneLift::back);
        RUNNING.clear();
        FALLING.clear();
    }
}
