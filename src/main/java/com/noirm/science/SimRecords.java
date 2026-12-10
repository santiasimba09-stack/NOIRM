package com.noirm.science;

import com.noirm.bounty.NinjaClass;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.ShadowClone;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The simulator's records (docs/WAVE_SCIENCE.md): the chakra signatures of ninjas you've met. Everyone you trade blows
 * with is recorded, and so is anyone you read with the gauge or a master who spars you. A record keeps what makes the
 * ninja who they are (stats, clan and blood, eyes, style, jutsu, look, gear) so the simulation can build a copy that
 * fights the same way. At most {@link #MAX} records; when full, the oldest one that isn't pinned goes.
 */
public final class SimRecords {
    public static final int MAX = 30;
    /** Saved-data keys that don't belong in a copy: where they live, who they follow, how they're hurt right now. */
    private static final Set<String> STRIP = Set.of("Brain", "Leash", "ActiveEffects", "HurtTime", "HurtByTimestamp", "DeathTime",
            "AbsorptionAmount", "FallFlying", "SleepingX", "SleepingY", "SleepingZ", "Ally", "Leader", "Order", "Waiting", "Resident",
            "Home", "HomeRadius", "VillageRole", "Route", "Tails", "Chakra", "DeathLootTable", "PersistenceRequired", "CanPickUpLoot",
            "Taught", "Creations", "Respect", "Trait", "JutsuXp", "Loadout", "StatXp", "Vitality", "Reserves", "Durability",
            "Yielded", "YieldedUntil", "SimCopy", "Master", "Bond", "ArmorDropChances", "HandDropChances");

    /** One recorded ninja. */
    public record Record(String id, Component name, int classCode, String clan, float power, CompoundTag body, long seen,
                         boolean pinned, int wins, int losses, int bestTicks, String source) {
        public CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Id", id);
            t.putString("Name", Component.Serializer.toJson(name));
            t.putInt("Class", classCode);
            t.putString("Clan", clan);
            t.putFloat("Power", power);
            t.put("Body", body);
            t.putLong("Seen", seen);
            t.putBoolean("Pinned", pinned);
            t.putInt("Wins", wins);
            t.putInt("Losses", losses);
            t.putInt("Best", bestTicks);
            t.putString("Source", source);
            return t;
        }

        public static Record load(CompoundTag t) {
            Component name;
            try {
                name = Component.Serializer.fromJson(t.getString("Name"));
            } catch (RuntimeException e) {
                name = null;
            }
            return new Record(t.getString("Id"), name == null ? Component.literal("?") : name, t.getInt("Class"), t.getString("Clan"),
                    t.getFloat("Power"), t.getCompound("Body"), t.getLong("Seen"), t.getBoolean("Pinned"), t.getInt("Wins"),
                    t.getInt("Losses"), t.getInt("Best"), t.getString("Source"));
        }

        Record with(boolean pinned, int wins, int losses, int bestTicks) {
            return new Record(id, name, classCode, clan, power, body, seen, pinned, wins, losses, bestTicks, source);
        }
    }

    private SimRecords() {}

    private static ListTag listTag(Player player) {
        CompoundTag root = ScienceData.root(player);
        if (!root.contains("Records", Tag.TAG_LIST)) {
            root.put("Records", new ListTag());
        }
        return root.getList("Records", Tag.TAG_COMPOUND);
    }

    /** Every record, oldest first. */
    public static List<Record> list(Player player) {
        List<Record> out = new ArrayList<>();
        for (Tag t : listTag(player)) {
            out.add(Record.load((CompoundTag) t));
        }
        return out;
    }

    /** The record at {@code index} (as {@link #list} orders them), or null. */
    public static Record get(Player player, int index) {
        ListTag list = listTag(player);
        return index < 0 || index >= list.size() ? null : Record.load(list.getCompound(index));
    }

    public static int indexOf(Player player, String id) {
        ListTag list = listTag(player);
        for (int i = 0; i < list.size(); i++) {
            if (id.equals(list.getCompound(i).getString("Id"))) {
                return i;
            }
        }
        return -1;
    }

    /** Whether {@code ninja} can be recorded: a real ninja, not a clone, a copy or a crew mate of the player. */
    public static boolean recordable(Player player, SparringNinja ninja) {
        return ninja != null && !(ninja instanceof ShadowClone) && !ninja.isSimCopy() && ninja.isAlive()
                && !com.noirm.ally.Crew.sameSide(player, ninja);
    }

    /**
     * Records {@code ninja} (or refreshes their record and moves it to the newest place). Returns true if the record is
     * new. {@code source}: "fought", "gauge", "spar" or "command".
     */
    public static boolean record(Player player, SparringNinja ninja, String source) {
        if (player.level().isClientSide() || !recordable(player, ninja)) {
            return false;
        }
        String id = ninja.getUUID().toString();
        ListTag list = listTag(player);
        int at = indexOf(player, id);
        Record old = at < 0 ? null : Record.load(list.getCompound(at));
        if (at >= 0) {
            list.remove(at);
        }
        Record fresh = new Record(id, ninja.getDisplayName().copy(), NinjaClass.code(ninja), ninja.clanId(), NinjaClass.power(ninja),
                snapshot(ninja), player.level().getGameTime(), old != null && old.pinned(), old == null ? 0 : old.wins(),
                old == null ? 0 : old.losses(), old == null ? 0 : old.bestTicks(), old == null ? source : old.source());
        list.add(fresh.save());
        while (list.size() > MAX) {
            int drop = -1;
            for (int i = 0; i < list.size() - 1; i++) {
                if (!list.getCompound(i).getBoolean("Pinned")) {
                    drop = i;
                    break;
                }
            }
            list.remove(drop < 0 ? 0 : drop);
        }
        return old == null;
    }

    /** What a copy is built from: the ninja's saved data, without where they are, who they follow or how hurt they are. */
    public static CompoundTag snapshot(SparringNinja ninja) {
        CompoundTag tag = new CompoundTag();
        ninja.addAdditionalSaveData(tag);
        for (String key : STRIP) {
            tag.remove(key);
        }
        tag.putFloat("Health", ninja.getMaxHealth());
        return tag;
    }

    public static boolean pin(Player player, int index, boolean pinned) {
        Record r = get(player, index);
        if (r == null) {
            return false;
        }
        listTag(player).set(index, r.with(pinned, r.wins(), r.losses(), r.bestTicks()).save());
        return true;
    }

    public static boolean forget(Player player, int index) {
        ListTag list = listTag(player);
        if (index < 0 || index >= list.size()) {
            return false;
        }
        list.remove(index);
        return true;
    }

    public static void clear(Player player) {
        ScienceData.root(player).put("Records", new ListTag());
    }

    /** A sim fight against record {@code id} ended. Returns true if {@code ticks} is a new best time (wins only). */
    public static boolean result(Player player, String id, boolean win, int ticks) {
        int at = indexOf(player, id);
        if (at < 0) {
            return false;
        }
        Record r = Record.load(listTag(player).getCompound(at));
        boolean best = win && (r.bestTicks() <= 0 || ticks < r.bestTicks());
        listTag(player).set(at, r.with(r.pinned(), r.wins() + (win ? 1 : 0), r.losses() + (win ? 0 : 1), best ? ticks : r.bestTicks()).save());
        return best;
    }

    /**
     * Builds a holographic copy of {@code record} in {@code level} (not yet added to it). {@code strength}: 1 = as recorded;
     * 0.75 to 1.5 scales health and fighting stats.
     */
    public static SparringNinja copy(ServerLevel level, Record record, float strength) {
        SparringNinja copy = com.noirm.registry.NoirmEntities.SPARRING_NINJA.get().create(level);
        if (copy == null) {
            return null;
        }
        copy.markSimCopy();
        CompoundTag body = record.body().copy();
        copy.readAdditionalSaveData(body);
        if (strength != 1f) {
            copy.setCombatStats(copy.combatSpeed() * strength, copy.combatTaijutsu() * strength); // health follows the stats (HealthCurve)
        }
        copy.setHealth(copy.getMaxHealth());
        copy.setCustomName(Component.literal("◇ ").append(record.name().copy()));
        copy.setPersistenceRequired();
        return copy;
    }
}
