package com.noirm.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a player keeps from the combat redesign (part of {@code ShinobiData}, saved as {@code "Flow"}): the moves
 * they put in each position's deck slots, how often each move has landed (move mastery, B22), and Garou's learned
 * moves, the ones pinned to Mimic's buttons, and fragments (GA6, GA25, GA27: the style book). Rules live in {@link FlowSystem} and {@link GarouStyle}; this holds data.
 */
public final class FlowBook {
    /** {@code style|position|slot} -> the move put there (absent = the style's default). */
    private final Map<String, String> deck = new LinkedHashMap<>();
    /** Move id -> hits landed with it (all time). */
    private final Map<String, Integer> hits = new LinkedHashMap<>();
    /** Garou: move id -> times landed with it since it was learned (practice; dark red from {@link GarouStyle#PRACTICE_MASTERED}). */
    private final Map<String, Integer> learned = new LinkedHashMap<>();
    /** Garou: style id -> the one move kept from it as a trophy. */
    private final Map<String, String> fragments = new LinkedHashMap<>();
    /** Garou: the fragment equipped in the last Mimic slot (a style id), or "". */
    private String equippedFragment = "";
    /** Garou: Mimic slot (0 light, 1 heavy, 2 third) -> a learned move pinned there; unpinned slots take the newest. */
    private final Map<Integer, String> mimicPins = new LinkedHashMap<>();

    public static String deckKey(String style, String position, String slot) {
        return style + "|" + position + "|" + slot;
    }

    /** The move put in {@code slot} of {@code style}'s {@code position}, or "" for the default. */
    public String deckMove(String style, String position, String slot) {
        return deck.getOrDefault(deckKey(style, position, slot), "");
    }

    public void setDeckMove(String style, String position, String slot, String move) {
        if (move == null || move.isEmpty()) {
            deck.remove(deckKey(style, position, slot));
        } else {
            deck.put(deckKey(style, position, slot), move);
        }
    }

    public Map<String, String> deck() {
        return Collections.unmodifiableMap(deck);
    }

    public int hits(String move) {
        return hits.getOrDefault(move, 0);
    }

    public void addHit(String move) {
        hits.merge(move, 1, Integer::sum);
    }

    public void setHits(String move, int count) {
        if (count <= 0) {
            hits.remove(move);
        } else {
            hits.put(move, count);
        }
    }

    public Map<String, Integer> allHits() {
        return Collections.unmodifiableMap(hits);
    }

    public boolean hasLearned(String move) {
        return learned.containsKey(move);
    }

    /**
     * The most moves a Garou keeps learned: past it, learning one forgets the oldest that isn't mastered yet (or the
     * oldest of all, if every one is), so the auto-guard can't grow to cover every move in the game.
     */
    public static final int MAX_LEARNED = 12;

    /** Learns {@code move}; false if it was known already. May forget an old one ({@link #MAX_LEARNED}). */
    public boolean learn(String move) {
        if (learned.putIfAbsent(move, 0) != null) {
            return false;
        }
        while (learned.size() > MAX_LEARNED) {
            String drop = null;
            for (Map.Entry<String, Integer> e : learned.entrySet()) {
                if (!e.getKey().equals(move) && e.getValue() < GarouStyle.PRACTICE_MASTERED) {
                    drop = e.getKey();
                    break;
                }
            }
            if (drop == null) {
                drop = learned.keySet().iterator().next();
            }
            learned.remove(drop);
            String dropped = drop;
            mimicPins.values().removeIf(dropped::equals);
        }
        return true;
    }

    /** The learned move pinned to Mimic slot {@code slot}, or "". */
    public String mimicPin(int slot) {
        return mimicPins.getOrDefault(slot, "");
    }

    /**
     * Pins a learned move to a Mimic slot ("" unpins it); a move sits in one slot only. False if the move isn't learned
     * or the slot doesn't exist.
     */
    public boolean pinMimic(int slot, String move, int slots) {
        if (slot < 0 || slot >= slots) {
            return false;
        }
        if (move == null || move.isEmpty()) {
            mimicPins.remove(slot);
            return true;
        }
        if (!learned.containsKey(move)) {
            return false;
        }
        mimicPins.values().removeIf(move::equals);
        mimicPins.put(slot, move);
        return true;
    }

    public Map<Integer, String> mimicPins() {
        return Collections.unmodifiableMap(mimicPins);
    }

    public int practice(String move) {
        return learned.getOrDefault(move, 0);
    }

    public void practise(String move) {
        learned.computeIfPresent(move, (k, v) -> v + 1);
    }

    public void setPractice(String move, int value) {
        if (learned.containsKey(move)) {
            learned.put(move, Math.max(0, value));
        }
    }

    /** Learned moves, oldest first. */
    public List<String> learnedMoves() {
        return new ArrayList<>(learned.keySet());
    }

    public String fragment(String style) {
        return fragments.getOrDefault(style, "");
    }

    /** Keeps {@code move} as the fragment of {@code style}; false if that style already gave one. */
    public boolean keepFragment(String style, String move) {
        return fragments.putIfAbsent(style, move) == null;
    }

    public Map<String, String> fragments() {
        return Collections.unmodifiableMap(fragments);
    }

    public String equippedFragment() {
        return equippedFragment;
    }

    /** Equips {@code style}'s fragment ("" to take it off); false if there is no such fragment. */
    public boolean equipFragment(String style) {
        if (style == null || style.isEmpty()) {
            equippedFragment = "";
            return true;
        }
        if (!fragments.containsKey(style)) {
            return false;
        }
        equippedFragment = style;
        return true;
    }

    // ---- paired scenes (Scenes): spare them, the prompt's countdown, the ones already seen

    private boolean mercy;
    private int finisherPrompts;
    private final java.util.Set<String> seenScenes = new java.util.LinkedHashSet<>();

    /** Finishers never kill (G2): {@code /noirm duel mercy}. */
    public boolean mercy() {
        return mercy;
    }

    public void setMercy(boolean on) {
        mercy = on;
    }

    public int finisherPrompts() {
        return finisherPrompts;
    }

    public void addFinisherPrompt() {
        finisherPrompts++;
    }

    /** Marks a scene as thrown; true the first time. */
    public boolean seeScene(String id) {
        return seenScenes.add(id);
    }

    public void clear() {
        mercy = false;
        finisherPrompts = 0;
        seenScenes.clear();
        deck.clear();
        hits.clear();
        learned.clear();
        fragments.clear();
        equippedFragment = "";
        mimicPins.clear();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        CompoundTag d = new CompoundTag();
        deck.forEach(d::putString);
        tag.put("Deck", d);
        CompoundTag h = new CompoundTag();
        hits.forEach(h::putInt);
        tag.put("Hits", h);
        ListTag l = new ListTag();
        learned.forEach((move, practice) -> {
            CompoundTag e = new CompoundTag();
            e.putString("Id", move);
            e.putInt("Practice", practice);
            l.add(e);
        });
        tag.put("Learned", l);
        CompoundTag f = new CompoundTag();
        fragments.forEach(f::putString);
        tag.put("Fragments", f);
        tag.putString("Equipped", equippedFragment);
        CompoundTag pins = new CompoundTag();
        mimicPins.forEach((slot, move) -> pins.putString(Integer.toString(slot), move));
        tag.put("Pins", pins);
        tag.putBoolean("Mercy", mercy);
        tag.putInt("Prompts", finisherPrompts);
        ListTag seen = new ListTag();
        seenScenes.forEach(id -> seen.add(net.minecraft.nbt.StringTag.valueOf(id)));
        tag.put("Seen", seen);
        return tag;
    }

    public void load(CompoundTag tag) {
        clear();
        mercy = tag.getBoolean("Mercy");
        finisherPrompts = tag.getInt("Prompts");
        tag.getList("Seen", Tag.TAG_STRING).forEach(id -> seenScenes.add(id.getAsString()));
        CompoundTag d = tag.getCompound("Deck");
        for (String k : d.getAllKeys()) {
            deck.put(k, d.getString(k));
        }
        CompoundTag h = tag.getCompound("Hits");
        for (String k : h.getAllKeys()) {
            hits.put(k, h.getInt(k));
        }
        ListTag l = tag.getList("Learned", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag e = l.getCompound(i);
            learned.put(e.getString("Id"), e.getInt("Practice"));
        }
        CompoundTag f = tag.getCompound("Fragments");
        for (String k : f.getAllKeys()) {
            fragments.put(k, f.getString(k));
        }
        equippedFragment = fragments.containsKey(tag.getString("Equipped")) ? tag.getString("Equipped") : "";
        CompoundTag pins = tag.getCompound("Pins");
        for (String k : pins.getAllKeys()) {
            String move = pins.getString(k);
            try {
                int slot = Integer.parseInt(k);
                if (learned.containsKey(move) && !mimicPins.containsValue(move)) {
                    mimicPins.put(slot, move);
                }
            } catch (NumberFormatException ignored) {
                // a hand-edited save: drop the pin
            }
        }
    }
}
