package com.noirm.workout;

import com.noirm.Noirm;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.saveddata.SavedData;

/** Running paths: flags in the order they were set, the first is the start and the end. Each keeps its best laps. */
public final class Courses extends SavedData {
    private static final String ID = Noirm.MOD_ID + "_courses";
    /** A flag this near the last one joins its path. */
    public static final int JOINS = 48;
    /** How near a runner has to pass. */
    public static final double PASSES = 3.5;
    public static final int KEPT = 5;

    public record Lap(String who, float seconds) {}

    public static final class Course {
        public final List<BlockPos> flags = new ArrayList<>();
        public final List<Lap> best = new ArrayList<>();
        long lastSet;

        public float metres() {
            double sum = 0;
            for (int i = 0; i < flags.size(); i++) {
                sum += Math.sqrt(flags.get(i).distSqr(flags.get((i + 1) % flags.size())));
            }
            return (float) sum;
        }
    }

    private final List<Course> all = new ArrayList<>();
    private final Map<BlockPos, Course> at = new HashMap<>();

    public static Courses of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Courses::load, Courses::new, ID);
    }

    /** A flag was put down: the next one of the path just being laid out, or the start of a new one. */
    public Course set(ServerLevel level, BlockPos pos) {
        BlockPos p = pos.immutable();
        Course to = null;
        for (Course c : all) {
            BlockPos last = c.flags.get(c.flags.size() - 1);
            if (c.best.isEmpty() && level.getGameTime() - c.lastSet < 12000 && last.closerThan(p, JOINS) && (to == null || c.lastSet > to.lastSet)) {
                to = c;
            }
        }
        if (to == null) {
            to = new Course();
            all.add(to);
        }
        to.flags.add(p);
        to.lastSet = level.getGameTime();
        at.put(p, to);
        setDirty();
        return to;
    }

    public void remove(BlockPos pos) {
        Course c = at.remove(pos);
        if (c != null) {
            c.flags.remove(pos);
            c.best.clear();
            if (c.flags.isEmpty()) {
                all.remove(c);
            }
            setDirty();
        }
    }

    public Course at(BlockPos flag) {
        return at.get(flag);
    }

    /** The start of a path beside them (at least three flags), or null. */
    static BlockPos startNear(ServerPlayer player) {
        for (Course c : of(player.serverLevel()).all) {
            if (c.flags.size() >= 3 && c.flags.get(0).closerToCenterThan(player.position(), 5)) {
                return c.flags.get(0);
            }
        }
        return null;
    }

    /** A runner on a path: have they passed the next flag? */
    static void pass(ServerPlayer player, Running.Run run, Body body) {
        Course c = of(player.serverLevel()).at(run.course);
        if (c == null || c.flags.size() < 3) {
            run.course = null;
            return;
        }
        long now = player.level().getGameTime();
        if (run.next == 0 && run.lapBegan == 0) {
            run.lapBegan = now;
            run.next = 1;
        }
        BlockPos flag = c.flags.get(run.next % c.flags.size());
        double dx = player.getX() - flag.getX() - 0.5, dz = player.getZ() - flag.getZ() - 0.5;
        if (dx * dx + dz * dz > PASSES * PASSES || Math.abs(player.getY() - flag.getY()) > 5) {
            return;
        }
        boolean lap = run.next % c.flags.size() == 0;
        run.next = lap ? 1 : run.next + 1;
        player.playNotifySound(SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 0.9f, lap ? 1.6f : 1.2f);
        if (!lap) {
            run.next = run.next % c.flags.size();
            return;
        }
        run.laps++;
        float seconds = (now - run.lapBegan) / 20f;
        run.lapBegan = now;
        boolean first = c.best.isEmpty() || seconds < c.best.get(0).seconds();
        c.best.add(new Lap(player.getScoreboardName(), seconds));
        c.best.sort((a, b) -> Float.compare(a.seconds(), b.seconds()));
        while (c.best.size() > KEPT) {
            c.best.remove(c.best.size() - 1);
        }
        of(player.serverLevel()).setDirty();
        player.displayClientMessage(Component.translatable(first ? "message.noirm.run.lap_best" : "message.noirm.run.lap", run.laps, String.format(java.util.Locale.ROOT, "%.1f", seconds)), true);
        Gains.work(player, "speed", Math.min(20f, c.metres() / 12f));
        Gains.work(player, "stamina", Math.min(20f, c.metres() / 12f));
        if (first && c.best.size() > 1) {
            player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 1.4f);
            Walls.feat(player, Walls.Of.SPEED);
        }
    }

    private static Courses load(CompoundTag tag) {
        Courses out = new Courses();
        for (Tag t : tag.getList("Courses", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            Course c = new Course();
            for (long l : one.getLongArray("Flags")) {
                BlockPos p = BlockPos.of(l);
                c.flags.add(p);
                out.at.put(p, c);
            }
            for (Tag b : one.getList("Best", Tag.TAG_COMPOUND)) {
                c.best.add(new Lap(((CompoundTag) b).getString("Who"), ((CompoundTag) b).getFloat("Time")));
            }
            if (!c.flags.isEmpty()) {
                out.all.add(c);
            }
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Course c : all) {
            CompoundTag one = new CompoundTag();
            one.put("Flags", new LongArrayTag(c.flags.stream().map(BlockPos::asLong).toList()));
            ListTag best = new ListTag();
            for (Lap lap : c.best) {
                CompoundTag b = new CompoundTag();
                b.putString("Who", lap.who());
                b.putFloat("Time", lap.seconds());
                best.add(b);
            }
            one.put("Best", best);
            list.add(one);
        }
        tag.put("Courses", list);
        return tag;
    }
}
