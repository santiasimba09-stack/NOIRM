package com.noirm.rinnegan;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a door can lead: the world below, the End, home, and three places the eye was told to keep. Worlds it has never stood in
 * stay dark. A marked place is kept with the eyes ({@link RinneData}).
 */
public final class DoorPlaces {
    public enum Kind {WORLD, END, HOME, KEPT}

    /** How many places the eye keeps. */
    public static final int KEEPS = 3;

    /** One place on the ring. {@code at}: null for one that isn't known yet or a kept one that is still empty. */
    public record Place(Kind kind, ResourceKey<Level> level, BlockPos at, String biome) {
        public boolean known() {
            return at != null;
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Level", level.location().toString());
            tag.putLong("At", at.asLong());
            tag.putString("Biome", biome);
            return tag;
        }

        static Place load(CompoundTag tag) {
            ResourceLocation level = ResourceLocation.tryParse(tag.getString("Level"));
            return level == null ? null : new Place(Kind.KEPT, ResourceKey.create(Registries.DIMENSION, level), BlockPos.of(tag.getLong("At")), tag.getString("Biome"));
        }
    }

    /** What a door is looking for: about here. {@code exact}: it was stood on before. */
    public record Goal(ResourceKey<Level> level, Vec3 at, boolean exact) {}

    /** And what it found: the ground, and the way the door looks there. */
    public record Spot(Vec3 at, float facing) {}

    /** So many steps of ground are looked for before the other door. */
    private static final int WALK = 5;

    private DoorPlaces() {}

    // ---------------------------------------------------------------- the ring

    /** May a door open here at all? The worlds behind somebody's eyes, and other closed places, keep theirs shut. */
    static boolean allows(Level level) {
        return !level.dimension().location().getNamespace().equals(com.noirm.Noirm.MOD_ID);
    }

    /** Everything on {@code player}'s ring, in order: the other world, the End, home, and the kept ones. */
    public static List<Place> of(ServerPlayer player, RinneData rinne) {
        List<Place> all = new ArrayList<>();
        ServerLevel level = player.serverLevel();
        boolean below = level.dimension() == Level.NETHER;
        BlockPos me = player.blockPosition();
        ServerLevel over = level.getServer().overworld();
        if (level.dimension() == Level.OVERWORLD || below) { // eight steps up here are one down there
            ServerLevel to = below ? over : level.getServer().getLevel(Level.NETHER);
            double scale = to == null ? 1 : level.dimensionType().coordinateScale() / to.dimensionType().coordinateScale();
            boolean may = to != null && (below || seen(player, "story/enter_the_nether"));
            all.add(new Place(Kind.WORLD, below ? Level.OVERWORLD : Level.NETHER, may ? BlockPos.containing(me.getX() * scale, below ? 70 : Mth.clamp(me.getY(), 40, 96), me.getZ() * scale) : null, ""));
        } else {
            all.add(new Place(Kind.WORLD, Level.OVERWORLD, over.getSharedSpawnPos(), ""));
        }
        all.add(new Place(Kind.END, Level.END, seen(player, "story/enter_the_end") && level.dimension() != Level.END ? new BlockPos(62, 62, 0) : null, ""));
        BlockPos bed = player.getRespawnPosition();
        all.add(new Place(Kind.HOME, bed == null ? Level.OVERWORLD : player.getRespawnDimension(), bed == null ? over.getSharedSpawnPos() : bed, ""));
        for (int i = 0; i < KEEPS; i++) {
            Place kept = rinne.kept(i);
            all.add(kept == null ? new Place(Kind.KEPT, Level.OVERWORLD, null, "") : kept);
        }
        return all;
    }

    /** Has {@code player} ever stood in that world? (In creative every world is known.) */
    private static boolean seen(ServerPlayer player, String advancement) {
        if (player.getAbilities().instabuild) {
            return true;
        }
        var found = player.server.getAdvancements().getAdvancement(new ResourceLocation(advancement));
        return found != null && player.getAdvancements().getOrStartProgress(found).isDone();
    }

    /** The place {@code player} stands on now, to be kept. */
    static Place here(ServerPlayer player) {
        String biome = player.level().getBiome(player.blockPosition()).unwrapKey().map(k -> k.location().toString()).orElse("");
        return new Place(Kind.KEPT, player.level().dimension(), player.blockPosition(), biome);
    }

    static ListTag save(Place[] kept) {
        ListTag list = new ListTag();
        for (Place place : kept) {
            list.add(place == null ? new CompoundTag() : place.save());
        }
        return list;
    }

    static void load(Place[] kept, ListTag list) {
        for (int i = 0; i < kept.length; i++) {
            CompoundTag tag = i < list.size() ? list.getCompound(i) : new CompoundTag();
            kept[i] = tag.contains("Level", Tag.TAG_STRING) ? Place.load(tag) : null;
        }
    }

    static Goal goal(Place place) {
        return new Goal(place.level(), Vec3.atBottomCenterOf(place.at()), place.kind() == Kind.KEPT || place.kind() == Kind.HOME);
    }

    // ---------------------------------------------------------------- the ground on the other side

    /** A free place for the other door as near to {@code goal} as there is one; where there is none, a little ground is made. */
    static Spot spot(ServerLevel level, Goal goal) {
        BlockPos want = BlockPos.containing(goal.at());
        boolean roof = level.dimensionType().hasCeiling();
        if (!goal.exact() && !roof) {
            want = new BlockPos(want.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, want.getX(), want.getZ()), want.getZ());
        }
        int low = Math.max(level.getMinBuildHeight() + 1, roof ? 32 : want.getY() - 24), high = roof ? 112 : Math.min(level.getMaxBuildHeight() - 6, want.getY() + 24);
        BlockPos best = null;
        double least = Double.MAX_VALUE, brink = goal.exact() ? 4 : 64;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                for (int y = low; y <= high; y++) {
                    double far = dx * dx + dz * dz + 1.6 * (y - want.getY()) * (y - want.getY());
                    if (far >= least) {
                        continue;
                    }
                    at.set(want.getX() + dx, y, want.getZ() + dz);
                    if (!ground(level, at)) {
                        continue;
                    }
                    boolean south = room(level, at, Direction.SOUTH), west = room(level, at, Direction.WEST);
                    if (!south && !west) {
                        continue;
                    }
                    // somebody comes out of it walking: a brink right before it is worth looking eight blocks further for
                    // (two at a place that was chosen, or the door to one's own bedroom would stand in the street)
                    boolean walks = south && (walk(level, at, Direction.SOUTH) >= WALK || walk(level, at, Direction.NORTH) >= WALK)
                            || west && (walk(level, at, Direction.WEST) >= WALK || walk(level, at, Direction.EAST) >= WALK);
                    if (walks || far + brink < least) {
                        least = walks ? far : far + brink;
                        best = at.immutable();
                    }
                }
            }
        }
        if (best == null) {
            best = made(level, new BlockPos(want.getX(), Mth.clamp(want.getY(), low + 4, high), want.getZ()));
        }
        Vec3 stands = Vec3.atBottomCenterOf(best), eye = stands.add(0, 1.6, 0);
        Direction faces = Direction.SOUTH;
        double most = -1;
        for (Direction side : Direction.Plane.HORIZONTAL) { // it looks the way there is most to see
            double much = room(level, best, side) ? view(level, eye, side) * (walk(level, best, side) >= WALK ? 1 : 0.2) : 0;
            if (much > most) {
                most = much;
                faces = side;
            }
        }
        return new Spot(stands, faces.toYRot());
    }

    /** Something to stand on that doesn't burn. */
    private static boolean ground(ServerLevel level, BlockPos feet) {
        BlockPos under = feet.below();
        BlockState state = level.getBlockState(under);
        return state.isFaceSturdy(level, under, Direction.UP) && !state.is(Blocks.MAGMA_BLOCK) && !state.is(Blocks.BEDROCK) && free(level, feet);
    }

    private static boolean free(ServerLevel level, BlockPos at) {
        BlockState state = level.getBlockState(at);
        return state.getCollisionShape(level, at).isEmpty() && !state.getFluidState().is(FluidTags.LAVA) && !state.is(Blocks.FIRE) && !state.getFluidState().is(FluidTags.WATER);
    }

    /** Three wide, four high, with ground to step on before and behind. */
    private static boolean room(ServerLevel level, BlockPos at, Direction side) {
        Direction across = side.getClockWise();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos foot = at.relative(across, x).relative(side, z);
                for (int y = 0; y < 4; y++) {
                    if (!free(level, foot.above(y))) {
                        return false;
                    }
                }
                if (x == 0 && !ground(level, foot)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** How many steps one can go on from there towards {@code side}, up or down no more than a block at each. */
    private static int walk(ServerLevel level, BlockPos at, Direction side) {
        BlockPos foot = at;
        for (int i = 1; i <= WALK; i++) {
            BlockPos next = foot.relative(side);
            next = ground(level, next) ? next : ground(level, next.below()) ? next.below() : ground(level, next.above()) ? next.above() : null;
            if (next == null || !free(level, next.above())) {
                return i - 1;
            }
            foot = next;
        }
        return WALK;
    }

    /** How good the view is: land some way off counts for more than a wall at one's nose, and more than nothing at all. */
    private static double view(ServerLevel level, Vec3 eye, Direction side) {
        double much = 0;
        for (int i = -3; i <= 3; i++) {
            for (int up = -1; up <= 2; up++) {
                Vec3 way = Vec3.atLowerCornerOf(side.getNormal()).yRot(i * 0.17f).add(0, up * 0.16, 0).normalize().scale(DoorSight.FAR);
                HitResult hit = level.clip(new ClipContext(eye, eye.add(way), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, null));
                double far = hit.getLocation().distanceTo(eye);
                much += hit.getType() == HitResult.Type.MISS ? up > 0 ? 14 : 9 : far < 5 ? far * 0.5 : Math.min(far, 24);
            }
        }
        return much;
    }

    private static BlockPos made(ServerLevel level, BlockPos at) {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                if (Math.abs(x) + Math.abs(z) > 3) {
                    continue;
                }
                level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.POLISHED_BLACKSTONE.defaultBlockState());
                for (int y = 0; y < 4; y++) {
                    if (!level.getBlockState(at.offset(x, y, z)).isAir()) {
                        level.setBlockAndUpdate(at.offset(x, y, z), Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
        return at;
    }
}
