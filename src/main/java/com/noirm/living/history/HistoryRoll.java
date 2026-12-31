package com.noirm.living.history;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.noirm.Noirm;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.bounty.BingoEvents;
import com.noirm.bounty.Legendary;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.living.LivingData;
import com.noirm.living.Lineage;
import com.noirm.living.news.NewsTier;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterData;
import com.noirm.master.MasterWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Rolls a world's history (docs/WAVE_UNIQUE.md, "The world roll"): a canon base with shuffled details. Everything is
 * drawn from one seed, so {@code /noirm history reroll <seed>} gives the same world story again.
 */
public final class HistoryRoll {
    /** Roles of bingo pages the roll owns (a re-roll removes them). */
    public static final String SWORDSMAN = "swordsman", CAPTAIN = "purge_captain", JINCHURIKI = "jinchuriki";
    public static final String AWAY_PREFIX = "history.";

    private HistoryRoll() {}

    /** Rolls the world now if it never was. Returns whether it rolled. */
    public static boolean ensure(ServerLevel level) {
        WorldHistory h = WorldHistory.get(level.getServer());
        if (h.rolled) {
            return false;
        }
        roll(level, level.getRandom().nextLong());
        return true;
    }

    /** Forgets the old roll (its pages, caches and away masters) and rolls again from {@code seed}. */
    public static WorldHistory roll(ServerLevel level, long seed) {
        WorldHistory h = WorldHistory.get(level.getServer());
        undo(level, h);
        h.reset();
        h.seed = seed;
        h.rolled = true;
        h.lastDay = Apprentices.day(level);
        RandomSource r = RandomSource.create(seed);
        rollClans(h, r);
        rollSwordsmen(level, h, r);
        rollLegends(level, h, r);
        rollBeasts(level, h, r);
        rollMasters(level, h, r);
        rollPurge(level, h, r);
        rollCaches(level, h, r);
        FamousBlades.roll(level, h, seed);
        h.techAge = com.noirm.science.TechAge.roll(seed); // its own random: older rolls stay the same
        h.setDirty();
        Noirm.LOGGER.info("World history rolled (seed {}): era {}, purge {}, {} caches", seed, h.era, h.purge, h.caches.size());
        return h;
    }

    /** Forgets the roll entirely (its pages, away masters and the saved state): the game tests clean up with this. */
    public static void clear(ServerLevel level) {
        WorldHistory h = WorldHistory.get(level.getServer());
        undo(level, h);
        h.reset();
    }

    /** Takes back what a previous roll put into the world. */
    private static void undo(ServerLevel level, WorldHistory h) {
        BingoBook book = BingoBook.get(level.getServer());
        for (BingoEntry e : new ArrayList<>(book.entries())) {
            if (SWORDSMAN.equals(e.role) || CAPTAIN.equals(e.role) || JINCHURIKI.equals(e.role)) {
                var body = BingoEvents.body(e);
                if (body != null) {
                    body.discard();
                }
                book.remove(e);
            }
        }
        MasterWorld masters = MasterWorld.of(level.getServer());
        for (String id : h.masters.keySet()) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null && masters.awayReason(rl).startsWith(AWAY_PREFIX)) {
                masters.setAway(rl, "");
            }
        }
    }

    // ---------------------------------------------------------------- clans

    static void rollClans(WorldHistory h, RandomSource r) {
        float dominant = LivingData.num("roll.dominant_share", 0.3f), extinct = LivingData.num("roll.extinct_share", 0.2f);
        List<String> lean = new ArrayList<>();
        for (JsonElement el : leanList()) {
            lean.add(el.getAsString());
        }
        for (Clan clan : ClanData.canonClans()) {
            float x = r.nextFloat();
            float e = lean.contains(clan.id()) ? Math.min(0.8f, extinct * 2.5f) : extinct;
            ClanPower p = x < e ? ClanPower.NEARLY_EXTINCT : x < e + dominant ? ClanPower.DOMINANT : ClanPower.SCATTERED;
            h.power.put(clan.id(), p);
        }
        int extinctCount = (int) h.power.values().stream().filter(p -> p == ClanPower.NEARLY_EXTINCT).count();
        h.record(NewsTier.REGIONAL, "living.chronicle.clans", extinctCount,
                (int) h.power.values().stream().filter(p -> p == ClanPower.DOMINANT).count());
    }

    private static com.google.gson.JsonArray leanList() {
        JsonObject roll = LivingData.obj(tuningRoot(), "roll");
        return LivingData.arr(roll, "extinct_lean");
    }

    private static JsonObject tuningRoot() {
        return LivingData.tuning();
    }

    // ---------------------------------------------------------------- the Seven Swordsmen

    static void rollSwordsmen(ServerLevel level, WorldHistory h, RandomSource r) {
        Map<String, JsonObject> eras = LivingData.eras();
        if (eras.isEmpty()) {
            return;
        }
        float total = 0;
        for (JsonObject e : eras.values()) {
            total += Math.max(0f, LivingData.num(e, "weight", 1f));
        }
        float pick = r.nextFloat() * total;
        String chosen = eras.keySet().iterator().next();
        for (Map.Entry<String, JsonObject> e : eras.entrySet()) {
            pick -= Math.max(0f, LivingData.num(e.getValue(), "weight", 1f));
            if (pick <= 0) {
                chosen = e.getKey();
                break;
            }
        }
        h.era = chosen;
        BingoBook book = BingoBook.get(level.getServer());
        float min = LivingData.num("swordsmen.strength_min", 120f), max = LivingData.num("swordsmen.strength_max", 170f);
        int minD = LivingData.integer("swordsmen.min_distance", 900), maxD = LivingData.integer("swordsmen.max_distance", 3000);
        boolean anyFallen = false;
        for (JsonElement el : LivingData.arr(eras.get(chosen), "members")) {
            JsonObject m = el.getAsJsonObject();
            WorldHistory.Swordsman s = new WorldHistory.Swordsman();
            s.id = LivingData.str(m, "id", "swordsman");
            s.blade = LivingData.str(m, "blade", "noirm:kubikiribocho");
            BlockPos area = BingoBook.pickArea(level, r, minD, maxD);
            if (!anyFallen && r.nextFloat() < LivingData.num("swordsmen.fallen_chance", 0.14f)) {
                anyFallen = true; // at most one fell before the world began: their blade waits in a ruin
                s.fallen = true;
                WorldHistory.Cache c = new WorldHistory.Cache();
                c.kind = "blade";
                c.what = s.blade;
                c.pos = area;
                h.caches.add(c);
                h.swordsmen.add(s);
                h.record(NewsTier.REGIONAL, "living.chronicle.swordsman_fell", swordsmanName(m, s));
                continue;
            }
            Legendary.Kind kind;
            try {
                kind = Legendary.Kind.valueOf(LivingData.str(m, "kind", "SHADOW"));
            } catch (IllegalArgumentException ex) {
                kind = Legendary.Kind.SHADOW;
            }
            // the page's own details (name, clan) draw from their own source: the world's clan list changes as clans are
            // generated, and must not shift the rest of the roll (the same seed rolls the same history)
            BingoEntry e = book.add(level, RandomSource.create(r.nextLong()), true, kind, area);
            e.role = SWORDSMAN;
            e.roleData = s.id;
            String given = LivingData.str(m, "given", "");
            e.given = given.isEmpty() ? BingoBook.name(r) : given;
            e.epithet = "swordsman." + s.id;
            e.tails = 0;
            e.mangekyo = false;
            e.strength = (min + r.nextFloat() * (max - min)) * LivingData.num(m, "strength", 1f);
            e.bounty = LivingData.integer("swordsmen.bounty", 9000);
            String clan = LivingData.str(m, "clan", "");
            Clan c = clan.isEmpty() ? null : ClanData.canon(clan).orElse(null);
            if (c != null) {
                e.clanId = c.id();
                e.clanName = c.name();
            }
            e.extraNature = com.noirm.clan.Nature.WATER;
            s.entry = e.id;
            h.swordsmen.add(s);
        }
        book.setDirty();
        h.record(NewsTier.REGIONAL, "living.chronicle.era", Component.translatable("living.era." + chosen));
    }

    static Component swordsmanName(JsonObject m, WorldHistory.Swordsman s) {
        String given = LivingData.str(m, "given", "");
        return given.isEmpty() ? Component.translatable("living.swordsman.unnamed") : Component.literal(given);
    }

    // ---------------------------------------------------------------- legends, beasts, masters

    static void rollLegends(ServerLevel level, WorldHistory h, RandomSource r) {
        BingoBook book = BingoBook.get(level.getServer());
        book.seed(level, level.getRandom());
        for (BingoEntry e : book.entries()) {
            if (e.legendary && e.role.isEmpty()) {
                h.record(NewsTier.LOCAL, "living.chronicle.deed." + r.nextInt(6), e.name());
            }
        }
    }

    static void rollBeasts(ServerLevel level, WorldHistory h, RandomSource r) {
        BingoBook book = BingoBook.get(level.getServer());
        float sealed = LivingData.num("roll.beast_sealed_chance", 0.45f), free = LivingData.num("roll.beast_free_chance", 0.4f);
        boolean neverSealed = com.noirm.run.RunRules.has(com.noirm.run.RunSettings.Rule.FREE_BEASTS);
        if (neverSealed) {
            sealed = 0f; // the beasts were never sealed (docs/WAVE_UNIQUE_RUNS.md): all nine roam
            free = 1f;
        }
        int minD = LivingData.integer("roll.beast_min_distance", 900), maxD = LivingData.integer("roll.beast_max_distance", 3000);
        for (int t = 1; t <= 9; t++) {
            final int tails = t;
            // Each beast draws from its own stream, taken before anything can skip it: a beast that is
            // already held (its page from an earlier roll) used to skip its draws and shift every
            // later beast, so the same seed rolled different beasts the second time.
            RandomSource br = RandomSource.create(r.nextLong());
            BingoEntry held = book.entries().stream().filter(e -> e.active() && e.tails == tails).findFirst().orElse(null);
            if (held != null && !neverSealed) {
                h.beasts[t] = WorldHistory.BeastState.SEALED;
                h.beastEntry[t] = held.id;
                continue;
            }
            float x = br.nextFloat();
            if (x < sealed) {
                RandomSource page = RandomSource.create(br.nextLong()); // as for the swordsmen: the page can't shift the roll
                BingoEntry e = book.add(level, page, true, Legendary.Kind.BEAST, BingoBook.pickArea(level, br, minD, maxD));
                e.tails = t;
                e.role = JINCHURIKI;
                e.roleData = String.valueOf(t);
                h.beasts[t] = WorldHistory.BeastState.SEALED;
                h.beastEntry[t] = e.id;
            } else if (x < sealed + free) {
                h.beasts[t] = WorldHistory.BeastState.FREE;
                h.beastPos[t] = BingoBook.pickArea(level, br, minD, maxD);
            } else {
                h.beasts[t] = WorldHistory.BeastState.CAPTURED;
            }
        }
        book.setDirty();
        h.record(NewsTier.REGIONAL, "living.chronicle.beasts", count(h, WorldHistory.BeastState.SEALED),
                count(h, WorldHistory.BeastState.FREE), count(h, WorldHistory.BeastState.CAPTURED));
    }

    static int count(WorldHistory h, WorldHistory.BeastState state) {
        int n = 0;
        for (int t = 1; t <= 9; t++) {
            n += h.beasts[t] == state ? 1 : 0;
        }
        return n;
    }

    static void rollMasters(ServerLevel level, WorldHistory h, RandomSource r) {
        MasterWorld world = MasterWorld.of(level.getServer());
        float away = LivingData.num("roll.master_away_chance", 0.25f), wander = LivingData.num("roll.master_wandering_chance", 0.15f);
        int minDays = LivingData.integer("roll.master_away_days_min", 2), maxDays = LivingData.integer("roll.master_away_days_max", 8);
        long today = Apprentices.day(level);
        List<ResourceLocation> ids = new ArrayList<>(MasterData.all().keySet());
        ids.sort(java.util.Comparator.comparing(ResourceLocation::toString));
        for (ResourceLocation id : ids) {
            if (!Apprentices.isCanon(MasterData.get(id))) {
                continue;
            }
            float x = r.nextFloat();
            if (x < away && !world.isAway(id)) {
                int reason = r.nextInt(4);
                long back = today + minDays + r.nextInt(Math.max(1, maxDays - minDays + 1));
                world.setAway(id, AWAY_PREFIX + reason);
                h.masters.put(id.toString(), "away");
                h.masterReturn.put(id.toString(), back);
                h.record(NewsTier.LOCAL, "living.chronicle.master_away." + reason, Component.translatable("master.noirm." + id.getPath()));
            } else if (x < away + wander) {
                h.masters.put(id.toString(), "wandering");
            } else {
                h.masters.put(id.toString(), "present");
            }
        }
    }

    // ---------------------------------------------------------------- the purge and the caches

    static void rollPurge(ServerLevel level, WorldHistory h, RandomSource r) {
        if (r.nextFloat() >= LivingData.num("purge.chance", 0.3f)) {
            return;
        }
        startPurge(level, h, r);
    }

    /** Starts the Bloodline Purge (the roll, or {@code /noirm history purge start}). */
    public static void startPurge(ServerLevel level, WorldHistory h, RandomSource r) {
        h.purge = true;
        h.purgeEnded = false;
        h.rescued = 0;
        h.purgeVillage = "MIST";
        h.camps.clear();
        int camps = LivingData.integer("purge.camps", 4);
        int minD = LivingData.integer("purge.camp_min_distance", 300), maxD = LivingData.integer("purge.camp_max_distance", 1400);
        for (int i = 0; i < camps; i++) {
            WorldHistory.Camp c = new WorldHistory.Camp();
            c.pos = BingoBook.pickArea(level, r, minD, maxD);
            c.left = LivingData.integer("purge.refugees_per_camp", 3);
            h.camps.add(c);
        }
        BingoBook book = BingoBook.get(level.getServer());
        BingoEntry e = book.add(level, RandomSource.create(r.nextLong()), false, null, BingoBook.pickArea(level, r, 600, 1600));
        e.role = CAPTAIN;
        e.given = BingoBook.name(r);
        e.strength = LivingData.num("purge.captain_strength", 150f);
        e.bounty = LivingData.integer("purge.captain_bounty", 8000);
        h.captainEntry = e.id;
        book.setDirty();
        h.setDirty();
    }

    static void rollCaches(ServerLevel level, WorldHistory h, RandomSource r) {
        int per = LivingData.integer("last_of_clan.caches", 3);
        int minD = LivingData.integer("last_of_clan.cache_min_distance", 250), maxD = LivingData.integer("last_of_clan.cache_max_distance", 1200);
        for (Map.Entry<String, ClanPower> e : h.power.entrySet()) {
            if (e.getValue() != ClanPower.NEARLY_EXTINCT) {
                continue;
            }
            for (int i = 0; i < per; i++) {
                WorldHistory.Cache c = new WorldHistory.Cache();
                c.kind = "relic";
                c.what = e.getKey();
                c.pos = BingoBook.pickArea(level, r, minD, maxD);
                h.caches.add(c);
            }
        }
    }

    /** The name of a clan for news. */
    static String clanName(ServerLevel level, String id) {
        return Lineage.clanName(level.getServer(), id);
    }
}
