package com.noirm.living.history;

import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.bounty.BingoEvents;
import com.noirm.living.LivingData;
import com.noirm.living.Lineage;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.world.event.WorldEvents;
import com.noirm.world.village.VillagePalette;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Things that happen without you (docs/WAVE_UNIQUE.md, "World news"): each new day rolls up to
 * {@code chronicle.events_per_day_max} background events, each posted as world news and some changing the world:
 * raids (which can hurt parents), clan feuds (the power map shifts), beast sightings (a beast moves or breaks
 * free), swordsman duels (one falls, the blade is lost in a ruin), a legend's deed and, rarely, a Kage's death.
 */
public final class Chronicle {
    public enum Kind { RAID, FEUD, BEAST, DUEL, DEED, KAGE }

    private Chronicle() {}

    /** Rolls today's background events. Returns what happened. */
    public static List<Kind> rollDay(ServerLevel level, WorldHistory h, RandomSource r) {
        List<Kind> happened = new ArrayList<>();
        if (!h.rolled) {
            return happened;
        }
        int max = LivingData.integer("chronicle.events_per_day_max", 2);
        for (int i = 0; i < max; i++) {
            if (r.nextFloat() >= LivingData.num("chronicle.event_chance", 0.6f)) {
                continue;
            }
            Kind kind = r.nextFloat() < LivingData.num("chronicle.kage_dies_chance", 0.04f) ? Kind.KAGE
                    : Kind.values()[r.nextInt(Kind.KAGE.ordinal())];
            if (happen(level, h, kind, r)) {
                happened.add(kind);
            }
        }
        return happened;
    }

    /** Makes {@code kind} happen now (also {@code /noirm history event}). Returns whether it could. */
    public static boolean happen(ServerLevel level, WorldHistory h, Kind kind, RandomSource r) {
        var server = level.getServer();
        VillagePalette[] villages = VillagePalette.values();
        switch (kind) {
            case RAID -> {
                VillagePalette v = villages[r.nextInt(villages.length)];
                WorldNews.post(server, NewsTier.LOCAL, "living.news.raid", WorldEvents.sideName(v));
                com.noirm.living.origin.Parents.raid(level, r);
                return true;
            }
            case FEUD -> {
                List<String> clans = new ArrayList<>(h.power.keySet());
                if (clans.size() < 2) {
                    return false;
                }
                String a = clans.remove(r.nextInt(clans.size())), b = clans.get(r.nextInt(clans.size()));
                // a wins: it grows, b shrinks a step (never below nearly extinct)
                if (h.powerOf(a) == ClanPower.SCATTERED) {
                    h.power.put(a, ClanPower.DOMINANT);
                }
                if (h.powerOf(b) == ClanPower.DOMINANT) {
                    h.power.put(b, ClanPower.SCATTERED);
                }
                h.setDirty();
                WorldNews.post(server, NewsTier.REGIONAL, "living.news.feud",
                        Lineage.clanName(server, a), Lineage.clanName(server, b));
                return true;
            }
            case BEAST -> {
                List<Integer> free = new ArrayList<>(), captured = new ArrayList<>();
                for (int t = 1; t <= 9; t++) {
                    (h.beasts[t] == WorldHistory.BeastState.FREE ? free : h.beasts[t] == WorldHistory.BeastState.CAPTURED ? captured : new ArrayList<Integer>()).add(t);
                }
                int min = LivingData.integer("roll.beast_min_distance", 900), max = LivingData.integer("roll.beast_max_distance", 3000);
                if (!captured.isEmpty() && (free.isEmpty() || r.nextInt(3) == 0)) {
                    int t = captured.get(r.nextInt(captured.size()));
                    h.beasts[t] = WorldHistory.BeastState.FREE;
                    h.beastPos[t] = BingoBook.pickArea(level, r, min, max);
                    h.setDirty();
                    WorldNews.post(server, NewsTier.WORLD, "living.news.beast_free", com.noirm.biju.BijuSystem.beastName(t));
                    return true;
                }
                if (free.isEmpty()) {
                    return false;
                }
                int t = free.get(r.nextInt(free.size()));
                h.beastPos[t] = BingoBook.pickArea(level, r, min, max);
                h.setDirty();
                WorldNews.post(server, NewsTier.REGIONAL, "living.news.beast_sighted", com.noirm.biju.BijuSystem.beastName(t),
                        h.beastPos[t].getX(), h.beastPos[t].getZ());
                return true;
            }
            case DUEL -> {
                BingoBook book = BingoBook.get(server);
                List<WorldHistory.Swordsman> alive = new ArrayList<>();
                for (WorldHistory.Swordsman s : h.swordsmen) {
                    BingoEntry e = book.find(s.entry);
                    if (!s.fallen && e != null && e.active() && BingoEvents.body(e) == null) {
                        alive.add(s);
                    }
                }
                if (alive.size() < 2) {
                    return false;
                }
                WorldHistory.Swordsman winner = alive.remove(r.nextInt(alive.size())), loser = alive.get(r.nextInt(alive.size()));
                BingoEntry w = book.find(winner.entry), l = book.find(loser.entry);
                l.status = BingoEntry.Status.CLAIMED;
                l.claimedBy = w.given;
                l.claimedAt = level.getGameTime();
                loser.fallen = true;
                WorldHistory.Cache c = new WorldHistory.Cache();
                c.kind = "blade";
                c.what = loser.blade;
                c.pos = l.area;
                h.caches.add(c);
                book.setDirty();
                h.setDirty();
                WorldNews.post(server, NewsTier.REGIONAL, "living.news.duel", Component.literal(w.given), Component.literal(l.given));
                return true;
            }
            case DEED -> {
                List<BingoEntry> legends = BingoBook.get(server).entries().stream().filter(e -> e.legendary && e.active()).toList();
                if (legends.isEmpty()) {
                    return false;
                }
                WorldNews.post(server, NewsTier.LOCAL, "living.chronicle.deed." + r.nextInt(6), legends.get(r.nextInt(legends.size())).name());
                return true;
            }
            case KAGE -> {
                VillagePalette v = villages[r.nextInt(villages.length)];
                WorldNews.post(server, NewsTier.WORLD, "living.news.kage_died", WorldEvents.sideName(v));
                return true;
            }
        }
        return false;
    }

    /** For commands: a kind by name. */
    public static Kind byName(String name) {
        for (Kind k : Kind.values()) {
            if (k.name().equalsIgnoreCase(name)) {
                return k;
            }
        }
        return null;
    }

}
