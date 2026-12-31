package com.noirm.living.history;

import com.noirm.living.news.NewsTier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The world roll and everything that happened since (docs/WAVE_UNIQUE.md, "Part B as built"): the clan power map,
 * the Seven Swordsmen's era, the beasts' and masters' starting states, the Bloodline Purge, the caches hidden in ruins
 * and the chronicle. Rolled once per world by {@link HistoryRoll}; saved as {@code noirm_world_history}.
 */
public final class WorldHistory extends SavedData {
    public static final String NAME = "noirm_world_history";
    /** The chronicle keeps this many lines. */
    public static final int CHRONICLE_LINES = 40;

    public enum BeastState { SEALED, FREE, CAPTURED }

    /** One of the Seven Swordsmen of this world's era. */
    public static final class Swordsman {
        public String id = "";
        public String blade = "";
        /** Their bingo page (-1 = none: they fell before the world began, their blade lies in a cache). */
        public int entry = -1;
        public boolean fallen;
        /** Who holds the blade now: "" (the swordsman or a cache), a player's name, or the rival ("rival:<uuid>"). */
        public String holder = "";
        /** Do people know where it is? (FamousBlades: some do, of some nobody can say.) */
        public boolean known = true;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putBoolean("Known", known);
            t.putString("Id", id);
            t.putString("Blade", blade);
            t.putInt("Entry", entry);
            t.putBoolean("Fallen", fallen);
            t.putString("Holder", holder);
            return t;
        }

        static Swordsman load(CompoundTag t) {
            Swordsman s = new Swordsman();
            s.id = t.getString("Id");
            s.blade = t.getString("Blade");
            s.entry = t.getInt("Entry");
            s.fallen = t.getBoolean("Fallen");
            s.holder = t.getString("Holder");
            s.known = !t.contains("Known") || t.getBoolean("Known");
            return s;
        }
    }

    /** Something hidden in a ruin: a clan's relic (kind "relic", what = clan id) or a lost blade ("blade", what = item id). */
    public static final class Cache {
        public String kind = "relic";
        public String what = "";
        public BlockPos pos = BlockPos.ZERO;
        public boolean built;
        public boolean taken;
        public String takenBy = "";

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Kind", kind);
            t.putString("What", what);
            t.put("Pos", NbtUtils.writeBlockPos(pos));
            t.putBoolean("Built", built);
            t.putBoolean("Taken", taken);
            t.putString("TakenBy", takenBy);
            return t;
        }

        static Cache load(CompoundTag t) {
            Cache c = new Cache();
            c.kind = t.getString("Kind");
            c.what = t.getString("What");
            c.pos = NbtUtils.readBlockPos(t.getCompound("Pos"));
            c.built = t.getBoolean("Built");
            c.taken = t.getBoolean("Taken");
            c.takenBy = t.getString("TakenBy");
            return c;
        }
    }

    /** A refugee camp of the purge. */
    public static final class Camp {
        public BlockPos pos = BlockPos.ZERO;
        public int left;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.put("Pos", NbtUtils.writeBlockPos(pos));
            t.putInt("Left", left);
            return t;
        }

        static Camp load(CompoundTag t) {
            Camp c = new Camp();
            c.pos = NbtUtils.readBlockPos(t.getCompound("Pos"));
            c.left = t.getInt("Left");
            return c;
        }
    }

    // ---------------------------------------------------------------- state
    public boolean rolled;
    public long seed;
    public String era = "";
    /** The tech age (docs/WAVE_SCIENCE.md): "classic" (the Naruto era) or "modern" (the Boruto era); "" until rolled. */
    public String techAge = "";
    public final Map<String, ClanPower> power = new TreeMap<>();
    public final List<Swordsman> swordsmen = new ArrayList<>();
    /** The six great weapons that are not the Mist's ({@link FamousBlades}): id = the weapon's path. */
    public final List<Swordsman> legends = new ArrayList<>();
    public final BeastState[] beasts = new BeastState[10];
    public final BlockPos[] beastPos = new BlockPos[10];
    public final int[] beastEntry = new int[10];
    /** Master id → "present", "wandering" or "away". */
    public final Map<String, String> masters = new LinkedHashMap<>();
    /** Master id → the day they come back (away masters). */
    public final Map<String, Long> masterReturn = new LinkedHashMap<>();
    public boolean purge;
    public boolean purgeEnded;
    public String purgeVillage = "MIST";
    public int rescued;
    public int captainEntry = -1;
    public final List<Camp> camps = new ArrayList<>();
    public final List<Cache> caches = new ArrayList<>();
    /** The chronicle: day, tier, text (a component as JSON). */
    public final List<CompoundTag> chronicle = new ArrayList<>();
    public long lastDay = -1;

    public WorldHistory() {
        java.util.Arrays.fill(beasts, BeastState.CAPTURED);
        java.util.Arrays.fill(beastPos, BlockPos.ZERO);
        java.util.Arrays.fill(beastEntry, -1);
    }

    /** The running server's history (for code that has no server at hand, like clan rolls); null when none. */
    private static volatile WorldHistory current;

    public static WorldHistory get(MinecraftServer server) {
        WorldHistory h = server.overworld().getDataStorage().computeIfAbsent(WorldHistory::load, WorldHistory::new, NAME);
        current = h;
        return h;
    }

    /** {@link #weightFactor} of the running world (1 when nothing is rolled or loaded). */
    public static float currentWeightFactor(String clanId) {
        WorldHistory h = current;
        return h == null ? 1f : h.weightFactor(clanId);
    }

    /** Forgets the running world (server stopped). */
    public static void forgetCurrent() {
        current = null;
    }

    /** Forgets everything (before a re-roll). */
    void reset() {
        rolled = false;
        era = "";
        techAge = "";
        power.clear();
        swordsmen.clear();
        legends.clear();
        java.util.Arrays.fill(beasts, BeastState.CAPTURED);
        java.util.Arrays.fill(beastPos, BlockPos.ZERO);
        java.util.Arrays.fill(beastEntry, -1);
        masters.clear();
        masterReturn.clear();
        purge = purgeEnded = false;
        rescued = 0;
        captainEntry = -1;
        camps.clear();
        caches.clear();
        chronicle.clear();
        setDirty();
    }

    public ClanPower powerOf(String clanId) {
        return power.getOrDefault(clanId, ClanPower.SCATTERED);
    }

    /** How much more (or less) often this clan turns up in clan rolls in this world. */
    public float weightFactor(String clanId) {
        if (!rolled || !power.containsKey(clanId)) {
            return 1f;
        }
        return switch (power.get(clanId)) {
            case DOMINANT -> com.noirm.living.LivingData.num("roll.dominant_weight", 1.5f);
            case SCATTERED -> 1f;
            case NEARLY_EXTINCT -> com.noirm.living.LivingData.num("roll.extinct_weight", 0.3f);
        };
    }

    public Swordsman swordsman(String id) {
        return java.util.stream.Stream.concat(swordsmen.stream(), legends.stream()).filter(s -> s.id.equals(id)).findFirst().orElse(null);
    }

    public boolean purgeActive() {
        return purge && !purgeEnded;
    }

    /** Writes a news line in the chronicle (no popup: {@code WorldNews} does both). */
    public void record(NewsTier tier, String key, Object... args) {
        CompoundTag line = new CompoundTag();
        line.putLong("Day", lastDay < 0 ? 0 : lastDay);
        line.putString("Tier", tier.name());
        Object[] safe = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            safe[i] = args[i] instanceof Component c ? c : String.valueOf(args[i]);
        }
        line.putString("Text", Component.Serializer.toJson(Component.translatable(key, safe)));
        chronicle.add(line);
        while (chronicle.size() > CHRONICLE_LINES) {
            chronicle.remove(0);
        }
        setDirty();
    }

    /** The chronicle's line {@code i} as text. */
    public static Component lineText(CompoundTag line) {
        Component c = Component.Serializer.fromJson(line.getString("Text"));
        return c == null ? Component.empty() : c;
    }

    // ---------------------------------------------------------------- saving

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putBoolean("Rolled", rolled);
        tag.putLong("Seed", seed);
        tag.putString("Era", era);
        tag.putString("TechAge", techAge);
        CompoundTag p = new CompoundTag();
        power.forEach((k, v) -> p.putString(k, v.key()));
        tag.put("Power", p);
        ListTag sw = new ListTag();
        swordsmen.forEach(s -> sw.add(s.save()));
        tag.put("Swordsmen", sw);
        ListTag lg = new ListTag();
        legends.forEach(s -> lg.add(s.save()));
        tag.put("Legends", lg);
        ListTag b = new ListTag();
        for (int i = 1; i < 10; i++) {
            CompoundTag t = new CompoundTag();
            t.putString("State", beasts[i].name());
            t.put("Pos", NbtUtils.writeBlockPos(beastPos[i]));
            t.putInt("Entry", beastEntry[i]);
            b.add(t);
        }
        tag.put("Beasts", b);
        CompoundTag m = new CompoundTag();
        masters.forEach(m::putString);
        tag.put("Masters", m);
        CompoundTag mr = new CompoundTag();
        masterReturn.forEach(mr::putLong);
        tag.put("MasterReturn", mr);
        tag.putBoolean("Purge", purge);
        tag.putBoolean("PurgeEnded", purgeEnded);
        tag.putString("PurgeVillage", purgeVillage);
        tag.putInt("Rescued", rescued);
        tag.putInt("Captain", captainEntry);
        ListTag cp = new ListTag();
        camps.forEach(c -> cp.add(c.save()));
        tag.put("Camps", cp);
        ListTag ca = new ListTag();
        caches.forEach(c -> ca.add(c.save()));
        tag.put("Caches", ca);
        ListTag ch = new ListTag();
        ch.addAll(chronicle);
        tag.put("Chronicle", ch);
        tag.putLong("LastDay", lastDay);
        return tag;
    }

    public static WorldHistory load(CompoundTag tag) {
        WorldHistory h = new WorldHistory();
        h.rolled = tag.getBoolean("Rolled");
        h.seed = tag.getLong("Seed");
        h.era = tag.getString("Era");
        h.techAge = tag.getString("TechAge");
        CompoundTag p = tag.getCompound("Power");
        p.getAllKeys().forEach(k -> h.power.put(k, ClanPower.byKey(p.getString(k))));
        tag.getList("Legends", Tag.TAG_COMPOUND).forEach(t -> h.legends.add(Swordsman.load((CompoundTag) t)));
        tag.getList("Swordsmen", Tag.TAG_COMPOUND).forEach(t -> h.swordsmen.add(Swordsman.load((CompoundTag) t)));
        ListTag b = tag.getList("Beasts", Tag.TAG_COMPOUND);
        for (int i = 1; i < 10 && i - 1 < b.size(); i++) {
            CompoundTag t = b.getCompound(i - 1);
            try {
                h.beasts[i] = BeastState.valueOf(t.getString("State"));
            } catch (IllegalArgumentException ignored) {
                h.beasts[i] = BeastState.CAPTURED;
            }
            h.beastPos[i] = NbtUtils.readBlockPos(t.getCompound("Pos"));
            h.beastEntry[i] = t.getInt("Entry");
        }
        CompoundTag m = tag.getCompound("Masters");
        m.getAllKeys().forEach(k -> h.masters.put(k, m.getString(k)));
        CompoundTag mr = tag.getCompound("MasterReturn");
        mr.getAllKeys().forEach(k -> h.masterReturn.put(k, mr.getLong(k)));
        h.purge = tag.getBoolean("Purge");
        h.purgeEnded = tag.getBoolean("PurgeEnded");
        h.purgeVillage = tag.getString("PurgeVillage");
        h.rescued = tag.getInt("Rescued");
        h.captainEntry = tag.contains("Captain") ? tag.getInt("Captain") : -1;
        tag.getList("Camps", Tag.TAG_COMPOUND).forEach(t -> h.camps.add(Camp.load((CompoundTag) t)));
        tag.getList("Caches", Tag.TAG_COMPOUND).forEach(t -> h.caches.add(Cache.load((CompoundTag) t)));
        tag.getList("Chronicle", Tag.TAG_COMPOUND).forEach(t -> h.chronicle.add((CompoundTag) t));
        h.lastDay = tag.contains("LastDay") ? tag.getLong("LastDay") : -1;
        return h;
    }
}
