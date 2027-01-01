package com.noirm.talk;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/** What people remember of a player, the plan they gave, the words that still ring in the ears, and how the last fights went. Kept on the server, over death. */
public final class TalkData {
    /** What one person knows about you. */
    public static final class Memory {
        /** The day you met, the day you last spoke, and how often. */
        public long met = -1, last = -1;
        public int talks;
        /** How much an ordinary person likes you (masters keep their bond in the apprentice record). */
        public float liking;
        /** What you answered, what happened: {@code youth=burn}, {@code spar=won}. */
        public final Map<String, String> flags = new HashMap<>();

        CompoundTag save() {
            CompoundTag t = new CompoundTag(), f = new CompoundTag();
            t.putLong("met", met);
            t.putLong("last", last);
            t.putInt("talks", talks);
            t.putFloat("liking", liking);
            flags.forEach(f::putString);
            t.put("flags", f);
            return t;
        }

        static Memory load(CompoundTag t) {
            Memory m = new Memory();
            m.met = t.getLong("met");
            m.last = t.getLong("last");
            m.talks = t.getInt("talks");
            m.liking = t.getFloat("liking");
            CompoundTag f = t.getCompound("flags");
            f.getAllKeys().forEach(k -> m.flags.put(k, f.getString(k)));
            return m;
        }
    }

    /** What to practise against a weakness: who asked, how much, how far, until when, and how bad it was. */
    public static final class Plan {
        public String weakness = "", by = "", event = "";
        public int target, done;
        public long until;
        /** The share of blows (or whatever the weakness counts) when it was seen, in percent. */
        public int before;
        /** Fights since then are counted afresh. */
        public boolean ready;

        public boolean on() {
            return !weakness.isEmpty();
        }

        void clear() {
            weakness = by = event = "";
            target = done = before = 0;
            ready = false;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("weakness", weakness);
            t.putString("by", by);
            t.putString("event", event);
            t.putIntArray("n", new int[] {target, done, before, ready ? 1 : 0});
            t.putLong("until", until);
            return t;
        }

        void load(CompoundTag t) {
            weakness = t.getString("weakness");
            by = t.getString("by");
            event = t.getString("event");
            int[] n = java.util.Arrays.copyOf(t.getIntArray("n"), 4);
            target = n[0];
            done = n[1];
            before = n[2];
            ready = n[3] == 1;
            until = t.getLong("until");
        }
    }

    private static final int REMEMBERED = 400, CROWD = 160;

    private final Map<String, Memory> people = new HashMap<>();
    /** Which line was heard on which day (oldest first). */
    private final Map<String, Long> heard = new LinkedHashMap<>(64, 0.75f, true);
    public final Plan plan = new Plan();
    public final FightEye fights = new FightEye();
    /** Who spoke the words you carry into your next fights, until when (game time), and the day you last heard each. */
    public String wordsBy = "";
    public long wordsUntil;
    public long wordsDay = -1;
    /** Whose lasting gift you carry. */
    private final Set<String> gifts = new LinkedHashSet<>();
    private int changes;

    public Memory of(String person) {
        Memory m = people.get(person);
        if (m == null) {
            if (people.size() >= CROWD) { // the stranger you spoke to longest ago, and who taught you nothing, is forgotten
                people.entrySet().stream().filter(e -> e.getKey().startsWith("u:")).min(java.util.Comparator.comparingInt((Map.Entry<String, Memory> e) -> e.getValue().flags.size())
                        .thenComparingLong(e -> e.getValue().last)).map(Map.Entry::getKey).ifPresent(people::remove);
            }
            people.put(person, m = new Memory());
        }
        return m;
    }

    public Memory ifKnown(String person) {
        return people.get(person);
    }

    public Map<String, Memory> people() {
        return people;
    }

    public long heard(String line) {
        return heard.getOrDefault(line, -1L);
    }

    public void hear(String line, long day) {
        heard.put(line, day);
        while (heard.size() > REMEMBERED) {
            heard.remove(heard.keySet().iterator().next());
        }
    }

    public Set<String> gifts() {
        return gifts;
    }

    /** Nobody remembers them, and nobody taught them anything. */
    public void forget() {
        people.clear();
        heard.clear();
        gifts.clear();
        plan.clear();
        wordsBy = "";
        wordsUntil = 0;
        wordsDay = -1;
        touch();
    }

    public void touch() {
        changes++;
    }

    /** Grows whenever what it gives changes ({@code Perks} caches by it). */
    public int changes() {
        return changes;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag(), p = new CompoundTag(), h = new CompoundTag();
        people.forEach((k, v) -> p.put(k, v.save()));
        heard.forEach(h::putLong);
        t.put("people", p);
        t.put("heard", h);
        t.put("plan", plan.save());
        t.put("fights", fights.save());
        t.putString("wordsBy", wordsBy);
        t.putLong("wordsUntil", wordsUntil);
        t.putLong("wordsDay", wordsDay);
        ListTag g = new ListTag();
        gifts.forEach(s -> g.add(StringTag.valueOf(s)));
        t.put("gifts", g);
        return t;
    }

    public void load(CompoundTag t) {
        people.clear();
        heard.clear();
        gifts.clear();
        CompoundTag p = t.getCompound("people"), h = t.getCompound("heard");
        p.getAllKeys().forEach(k -> people.put(k, Memory.load(p.getCompound(k))));
        h.getAllKeys().forEach(k -> heard.put(k, h.getLong(k)));
        plan.load(t.getCompound("plan"));
        fights.load(t.getCompound("fights"));
        wordsBy = t.getString("wordsBy");
        wordsUntil = t.getLong("wordsUntil");
        wordsDay = t.contains("wordsDay") ? t.getLong("wordsDay") : -1;
        t.getList("gifts", Tag.TAG_STRING).forEach(s -> gifts.add(s.getAsString()));
        changes++;
    }
}
