package com.noirm.clanlife;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Where the great clans live, noted down while their quarters are drawn ({@code world/village/ClanCompounds}): the head's
 * seat, the captain's desk, the cells, the seventh mat. What happened to each of them is kept here too.
 */
public final class ClanGrounds extends SavedData {
    public static final String UCHIHA = "uchiha", HYUGA = "hyuga", SHRINE = "shrine";
    private static final String NAME = "noirm_clan_grounds";

    /** One clan's quarters (or a lone shrine: only the spots of the shrine). */
    public static final class Grounds {
        public final String clan;
        public final BlockPos centre;
        private final Map<String, BlockPos> spots = new HashMap<>();
        /** What was done here once: "hall" dug, "gone", … */
        private final Set<String> marks = new HashSet<>();

        Grounds(String clan, BlockPos centre) {
            this.clan = clan;
            this.centre = centre;
        }

        /** Where {@code name} is, or null while nobody has been near enough to see it built. */
        public BlockPos spot(String name) {
            return spots.get(name);
        }

        public Map<String, BlockPos> spots() {
            return Collections.unmodifiableMap(spots);
        }

        public boolean has(String mark) {
            return marks.contains(mark);
        }

        /** The massacre happened here: nobody lives here any more. */
        public boolean gone() {
            return has("gone");
        }

        /** The way its front looks. */
        public Direction front() {
            BlockPos a = spot("centre"), b = spot("gate");
            if (a == null || b == null) {
                BlockPos t = spot("tatami"), s = spot("shrine");
                return t == null || s == null ? Direction.SOUTH : shrineFront();
            }
            return Direction.getNearest(b.getX() - a.getX(), 0, b.getZ() - a.getZ());
        }

        /** The way the shrine's door looks: from the row of mats at its back to its middle. */
        public Direction shrineFront() {
            BlockPos t = spot("tatami"), s = spot("shrine");
            if (t == null || s == null) {
                return Direction.SOUTH;
            }
            // the mat is three to one side and three behind: one turn from (three left, three back) gives the front
            int dx = s.getX() - t.getX(), dz = s.getZ() - t.getZ();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                Direction right = d.getCounterClockWise();
                if (d.getStepX() * 3 + right.getStepX() * 3 == dx && d.getStepZ() * 3 + right.getStepZ() * 3 == dz) {
                    return d;
                }
            }
            return Direction.SOUTH;
        }

        public boolean near(BlockPos pos, int range) {
            return Math.abs(pos.getX() - centre.getX()) <= range && Math.abs(pos.getZ() - centre.getZ()) <= range && Math.abs(pos.getY() - centre.getY()) <= 48;
        }
    }

    private final List<Grounds> all = new ArrayList<>();

    public static ClanGrounds of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(ClanGrounds::load, ClanGrounds::new, NAME);
    }

    /** From the builder (any thread): {@code name} of the quarters round {@code centre} is at {@code pos}. */
    public static void note(WorldGenLevel level, String clan, BlockPos centre, String name, BlockPos pos) {
        ServerLevel world = level.getLevel();
        Runnable work = () -> of(world).put(clan, centre, name, pos);
        if (world.getServer().isSameThread()) {
            work.run();
        } else {
            world.getServer().execute(work);
        }
    }

    /** Notes a spot (the quarters are made with the first one). */
    public Grounds put(String clan, BlockPos centre, String name, BlockPos pos) {
        Grounds at = null;
        for (Grounds g : all) {
            at = g.centre.equals(centre) && g.clan.equals(clan) ? g : at;
        }
        if (at == null) {
            at = new Grounds(clan, centre.immutable());
            all.add(at);
        }
        at.spots.put(name, pos.immutable());
        setDirty();
        return at;
    }

    public void mark(Grounds grounds, String mark) {
        if (grounds.marks.add(mark)) {
            setDirty();
        }
    }

    public void unmark(Grounds grounds, String mark) {
        if (grounds.marks.remove(mark)) {
            setDirty();
        }
    }

    public List<Grounds> all() {
        return Collections.unmodifiableList(all);
    }

    public void remove(Grounds grounds) {
        all.remove(grounds);
        setDirty();
    }

    /** The quarters of {@code clan} (null: any) whose middle is nearest {@code pos}, within {@code range} blocks; or null. */
    public Grounds nearest(String clan, BlockPos pos, int range) {
        Grounds best = null;
        double least = (double) range * range;
        for (Grounds g : all) {
            double dx = g.centre.getX() - pos.getX(), dz = g.centre.getZ() - pos.getZ(), d = dx * dx + dz * dz;
            if ((clan == null || g.clan.equals(clan)) && d <= least) {
                best = g;
                least = d;
            }
        }
        return best;
    }

    /** As {@link #nearest}, but only quarters that have {@code spot}. */
    public Grounds with(String spot, BlockPos pos, int range) {
        Grounds best = null;
        double least = (double) range * range;
        for (Grounds g : all) {
            BlockPos at = g.spot(spot);
            double d = at == null ? Double.MAX_VALUE : at.distSqr(pos);
            if (d <= least) {
                best = g;
                least = d;
            }
        }
        return best;
    }

    public static ClanGrounds load(CompoundTag tag) {
        ClanGrounds out = new ClanGrounds();
        for (Tag t : tag.getList("Grounds", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Grounds g = new Grounds(c.getString("Clan"), BlockPos.of(c.getLong("Centre")));
            CompoundTag spots = c.getCompound("Spots");
            for (String name : spots.getAllKeys()) {
                g.spots.put(name, BlockPos.of(spots.getLong(name)));
            }
            for (Tag m : c.getList("Marks", Tag.TAG_STRING)) {
                g.marks.add(m.getAsString());
            }
            out.all.add(g);
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Grounds g : all) {
            CompoundTag c = new CompoundTag();
            c.putString("Clan", g.clan);
            c.putLong("Centre", g.centre.asLong());
            CompoundTag spots = new CompoundTag();
            g.spots.forEach((name, pos) -> spots.putLong(name, pos.asLong()));
            c.put("Spots", spots);
            ListTag marks = new ListTag();
            g.marks.forEach(m -> marks.add(StringTag.valueOf(m)));
            c.put("Marks", marks);
            list.add(c);
        }
        tag.put("Grounds", list);
        return tag;
    }
}
