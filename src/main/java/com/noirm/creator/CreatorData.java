package com.noirm.creator;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * The character creation part of a player's saved data ({@code ShinobiData.creator()}): their
 * look, whether the creation screen is open and in which {@link Mode}, whether they are held in
 * place until they finish, and the genetics rolls they've seen so far.
 *
 * <p>Each roll also remembers every set of talents seen for it ({@link #talentSets}): a talent reroll
 * adds a new set to the chosen roll (same clan, same stats) and the player can switch back to any
 * earlier one, so neither kind of reroll is ever a loss.
 */
public final class CreatorData {
    /** What the creation screen is open for. */
    public enum Mode {
        /** Closed. */
        NONE,
        /** A newcomer: everything, with the clan rolls; held in place until done. */
        FIRST_JOIN,
        /** {@code /noirm creator}: appearance only; the clan and stats stay. */
        APPEARANCE,
        /** {@code /noirm creator reroll} (cheats): everything again, with fresh rolls. */
        FULL,
        /** Scissors in hand: only the hair. */
        HAIR;

        public boolean genetics() {
            return this == FIRST_JOIN || this == FULL;
        }

        public static Mode byId(int id) {
            Mode[] all = values();
            return id >= 0 && id < all.length ? all[id] : NONE;
        }
    }

    private PlayerLook look;
    private Mode mode = Mode.NONE;
    private boolean held;
    private double holdX;
    private double holdY;
    private double holdZ;
    private final List<GeneticRoll> rolls = new ArrayList<>();
    /** Per roll (same index): every talent set seen for it, and which one it holds now. */
    private final List<List<List<String>>> talentSets = new ArrayList<>();
    private final List<Integer> talentChoice = new ArrayList<>();
    private int chosen;
    private int rerollsUsed;
    private int talentRerollsUsed;
    /** The origin rolled on the screen (docs/WAVE_UNIQUE.md, "Origins"), and how many origin rerolls were used. */
    private String origin = "";
    private int originRerollsUsed;
    /** The birth rolled on the Birth tab (docs/WAVE_GENETICS.md G1), its quality, whether it is secret, rerolls used. */
    private String birth = "";
    private float birthQuality = 1f;
    private boolean birthSecret;
    private int birthRerollsUsed;
    /** Who you are beside the blood (docs/WAVE_CREATOR_SCREEN.md): your own name, childhood ({@code moment/choice}) and dream. */
    private String name = "";
    private List<String> moments = List.of();
    private List<String> childhood = List.of();
    private String dream = "";
    private Kin kin = Kin.NOBODY;
    /** The shape of your chakra, picked on the screen; "": as it was born. */
    private String chakra = "";
    private String pose = "", light = "";
    /** The day the hair last grew; -1 before the first look at it. */
    private long hairDay = -1;
    private String shown = "";
    /** Rerolls taken from the run's shared pool once a part's own pool ran dry (docs/WAVE_UNIQUE_RUNS.md). */
    private int sharedUsed;
    /** Pity: rerolls per part since the last Jōnin-tier or rarer result (counted only while the run has pity on). */
    private final int[] misses = new int[com.noirm.run.RunSettings.Part.values().length];

    /** The player's look, or null if they never made one (older characters: their own skin). */
    public PlayerLook look() {
        return look;
    }

    public boolean hasLook() {
        return look != null;
    }

    public void setLook(PlayerLook look) {
        this.look = look == null ? null : look.copy();
    }

    /** The height multiplier (1 without a look). */
    public float height() {
        return look == null ? 1f : look.height();
    }

    public Mode mode() {
        return mode;
    }

    void setMode(Mode mode) {
        this.mode = mode;
    }

    /** Held: frozen, untouchable and unable to act until the creation screen is finished. */
    public boolean held() {
        return held;
    }

    void hold(double x, double y, double z) {
        held = true;
        holdX = x;
        holdY = y;
        holdZ = z;
    }

    void release() {
        held = false;
    }

    public double holdX() {
        return holdX;
    }

    public double holdY() {
        return holdY;
    }

    public double holdZ() {
        return holdZ;
    }

    public List<GeneticRoll> rolls() {
        return List.copyOf(rolls);
    }

    void clearRolls() {
        rolls.clear();
        talentSets.clear();
        talentChoice.clear();
        chosen = 0;
        rerollsUsed = 0;
        talentRerollsUsed = 0;
        sharedUsed = 0;
        java.util.Arrays.fill(misses, 0);
    }

    /** Rolls saved before talents existed get theirs (biased by the roll's clan). */
    void fillMissingTalents(java.util.function.Function<GeneticRoll, java.util.Map<String, Float>> bias, net.minecraft.util.RandomSource random) {
        for (int i = 0; i < rolls.size(); i++) {
            GeneticRoll roll = rolls.get(i);
            if (roll.talents().isEmpty()) {
                GeneticRoll filled = roll.withTalents(com.noirm.traits.Talents.rollBorn(random, bias.apply(roll)));
                rolls.set(i, filled);
                talentSets.set(i, new ArrayList<>(List.of(filled.talents())));
                talentChoice.set(i, 0);
            }
        }
    }

    public void addRoll(GeneticRoll roll) {
        rolls.add(roll);
        talentSets.add(new ArrayList<>(List.of(roll.talents())));
        talentChoice.add(0);
    }

    /** How many talent sets the roll at {@code index} has seen (1 = only its first). */
    public int talentSetCount(int index) {
        return index >= 0 && index < talentSets.size() ? talentSets.get(index).size() : 0;
    }

    /** Which of its talent sets the roll at {@code index} holds now (0-based). */
    public int talentChoice(int index) {
        return index >= 0 && index < talentChoice.size() ? talentChoice.get(index) : 0;
    }

    /** Every talent set the roll at {@code index} has seen. */
    public List<List<String>> talentSets(int index) {
        return index >= 0 && index < talentSets.size() ? List.copyOf(talentSets.get(index)) : List.of();
    }

    /** A new talent set for the chosen roll (its clan and stats stay); it now holds it. */
    void addTalentSet(List<String> talents) {
        if (chosen < 0 || chosen >= rolls.size()) {
            return;
        }
        talentSets.get(chosen).add(List.copyOf(talents));
        selectTalentSet(talentSets.get(chosen).size() - 1);
    }

    /** The chosen roll goes back to one of the talent sets it has seen. Returns whether it changed. */
    boolean selectTalentSet(int set) {
        if (chosen < 0 || chosen >= rolls.size() || set < 0 || set >= talentSets.get(chosen).size()) {
            return false;
        }
        talentChoice.set(chosen, set);
        rolls.set(chosen, rolls.get(chosen).withTalents(talentSets.get(chosen).get(set)));
        return true;
    }

    public int talentRerollsUsed() {
        return talentRerollsUsed;
    }

    void useTalentReroll() {
        talentRerollsUsed++;
    }

    /** Gift (talent) rerolls left in its own pool (the run's settings). */
    public int talentRerollsLeft() {
        return own(com.noirm.run.RunSettings.Part.GIFTS);
    }

    public int chosen() {
        return chosen;
    }

    public void setChosen(int index) {
        chosen = index;
    }

    public GeneticRoll chosenRoll() {
        return chosen >= 0 && chosen < rolls.size() ? rolls.get(chosen) : null;
    }

    public int rerollsUsed() {
        return rerollsUsed;
    }

    void useReroll() {
        rerollsUsed++;
    }

    /** Clan rerolls left in its own pool (the run's settings). */
    public int rerollsLeft() {
        return own(com.noirm.run.RunSettings.Part.CLAN);
    }

    // ---------------------------------------------------------------- the run's pools (docs/WAVE_UNIQUE_RUNS.md)

    private int used(com.noirm.run.RunSettings.Part part) {
        return switch (part) {
            case CLAN -> rerollsUsed;
            case GIFTS -> talentRerollsUsed;
            case ORIGIN -> originRerollsUsed;
            case BIRTH -> birthRerollsUsed;
        };
    }

    /** What's left of a part's own pool. */
    public int own(com.noirm.run.RunSettings.Part part) {
        return Math.max(0, com.noirm.run.RunSettings.current().rolls(part) - used(part));
    }

    /** What's left of the shared pool. */
    public int sharedLeft() {
        return Math.max(0, com.noirm.run.RunSettings.current().shared() - sharedUsed);
    }

    public int sharedUsed() {
        return sharedUsed;
    }

    /** A reroll of this part is possible: its own pool, then the shared one. */
    public boolean canReroll(com.noirm.run.RunSettings.Part part) {
        return own(part) > 0 || sharedLeft() > 0;
    }

    /** {@code spins} rerolls of this part are left, both pools together. */
    public boolean canReroll(com.noirm.run.RunSettings.Part part, int spins) {
        return own(part) + sharedLeft() >= spins;
    }

    /** Spends a reroll of this part: its own pool first, then the shared one. */
    void spend(com.noirm.run.RunSettings.Part part) {
        if (own(part) > 0) {
            switch (part) {
                case CLAN -> rerollsUsed++;
                case GIFTS -> talentRerollsUsed++;
                case ORIGIN -> originRerollsUsed++;
                case BIRTH -> birthRerollsUsed++;
            }
        } else {
            sharedUsed++;
        }
    }

    /** Every reroll spent on this character, shared pool included (0 = Child of Fate). */
    public int totalUsed() {
        return Math.max(0, rerollsUsed + talentRerollsUsed + originRerollsUsed + birthRerollsUsed + sharedUsed);
    }

    public int misses(com.noirm.run.RunSettings.Part part) {
        return misses[part.ordinal()];
    }

    /** After a reroll: a rare result clears this part's pity, anything else adds a miss (only while pity is on). */
    void pityAfter(com.noirm.run.RunSettings.Part part, boolean rare) {
        if (!com.noirm.run.RunSettings.current().pity()) {
            return;
        }
        misses[part.ordinal()] = rare ? 0 : misses[part.ordinal()] + 1;
    }

    public String origin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin == null ? "" : origin;
    }

    /** Origin rerolls left in its own pool (the run's settings). */
    public int originRerollsLeft() {
        return own(com.noirm.run.RunSettings.Part.ORIGIN);
    }

    public String birth() {
        return birth;
    }

    public float birthQuality() {
        return birthQuality;
    }

    public boolean birthSecret() {
        return birthSecret;
    }

    public void setBirth(String birth, float quality, boolean secret) {
        this.birth = birth == null ? "" : birth;
        this.birthQuality = quality;
        this.birthSecret = secret;
    }

    /** Birth rerolls left in its own pool (the run's settings). */
    public int birthRerollsLeft() {
        return own(com.noirm.run.RunSettings.Part.BIRTH);
    }

    void useBirthReroll() {
        birthRerollsUsed++;
    }

    /** One origin reroll becomes one more birth reroll (the owner's idea, 2026-12-09). */
    boolean tradeOriginForBirth() {
        if (originRerollsLeft() <= 0) {
            return false;
        }
        originRerollsUsed++;
        birthRerollsUsed--;
        return true;
    }

    void resetBirthRerolls() {
        birthRerollsUsed = 0;
    }

    void useOriginReroll() {
        originRerollsUsed++;
    }

    void resetOriginRerolls() {
        originRerollsUsed = 0;
    }

    /** On a client: the whole name the server sent for this player ({@code CreatorPackets.LookSync}). */
    public String shown() {
        return shown;
    }

    public void setShown(String name) {
        shown = name;
    }

    /** Your ninja name without the clan's, or "". */
    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = NinjaNames.clean(name);
    }

    /** The three moments of childhood this character was asked about. */
    public List<String> moments() {
        return moments;
    }

    void setMoments(List<String> ids) {
        moments = List.copyOf(ids);
    }

    /** The people you already know. */
    public Kin kin() {
        return kin;
    }

    void setKin(Kin kin) {
        this.kin = kin;
    }

    public String chakra() {
        return chakra;
    }

    void setChakra(String texture) {
        chakra = texture;
    }

    /** What you did in them: {@code moment/choice}. */
    public List<String> childhood() {
        return childhood;
    }

    /** Keeps the answers that fit the moments rolled for you, one each. */
    public void setChildhood(List<String> answers) {
        List<String> kept = new ArrayList<>();
        for (String moment : moments) {
            answers.stream().filter(a -> a.startsWith(moment + "/") && Childhood.choice(a) != null).findFirst().ifPresent(kept::add);
        }
        childhood = List.copyOf(kept);
    }

    public String dream() {
        return dream;
    }

    public void setDream(String dream) {
        this.dream = Dreams.known(dream) ? dream : "";
    }

    /** How your ninja card shows you: the pose and the light you left the creator in. */
    public String pose() {
        return pose;
    }

    public String light() {
        return light;
    }

    long hairDay() {
        return hairDay;
    }

    void setHairDay(long day) {
        hairDay = day;
    }

    void setPicture(String pose, String light) {
        this.pose = pose;
        this.light = light;
    }

    private static ListTag strings(List<String> list) {
        ListTag tag = new ListTag();
        list.forEach(s -> tag.add(net.minecraft.nbt.StringTag.valueOf(s)));
        return tag;
    }

    private static List<String> strings(ListTag tag) {
        return tag.stream().map(Tag::getAsString).toList();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", name);
        tag.put("Moments", strings(moments));
        tag.put("Childhood", strings(childhood));
        tag.putString("Dream", dream);
        tag.put("Kin", kin.save());
        tag.putString("Chakra", chakra);
        tag.putLong("HairDay", hairDay);
        tag.putString("Pose", pose);
        tag.putString("Light", light);
        if (look != null) {
            tag.put("Look", look.save());
        }
        tag.putByte("Mode", (byte) mode.ordinal());
        tag.putBoolean("Held", held);
        tag.putDouble("HoldX", holdX);
        tag.putDouble("HoldY", holdY);
        tag.putDouble("HoldZ", holdZ);
        ListTag list = new ListTag();
        rolls.forEach(r -> list.add(r.save()));
        tag.put("Rolls", list);
        tag.putInt("Chosen", chosen);
        tag.putInt("RerollsUsed", rerollsUsed);
        ListTag sets = new ListTag();
        for (int i = 0; i < talentSets.size(); i++) {
            CompoundTag entry = new CompoundTag();
            ListTag seen = new ListTag();
            for (List<String> set : talentSets.get(i)) {
                ListTag ids = new ListTag();
                set.forEach(t -> ids.add(net.minecraft.nbt.StringTag.valueOf(t)));
                seen.add(ids);
            }
            entry.put("Seen", seen);
            entry.putInt("Choice", talentChoice.get(i));
            sets.add(entry);
        }
        tag.put("TalentSets", sets);
        tag.putInt("TalentRerollsUsed", talentRerollsUsed);
        tag.putString("Origin", origin);
        tag.putInt("OriginRerollsUsed", originRerollsUsed);
        tag.putString("Birth", birth);
        tag.putFloat("BirthQuality", birthQuality);
        tag.putBoolean("BirthSecret", birthSecret);
        tag.putInt("BirthRerollsUsed", birthRerollsUsed);
        tag.putInt("SharedUsed", sharedUsed);
        tag.putIntArray("PityMisses", misses.clone());
        return tag;
    }

    public void load(CompoundTag tag) {
        look = tag.contains("Look") ? PlayerLook.load(tag.getCompound("Look")) : null;
        name = tag.getString("Name");
        moments = strings(tag.getList("Moments", Tag.TAG_STRING));
        childhood = strings(tag.getList("Childhood", Tag.TAG_STRING));
        dream = tag.getString("Dream");
        kin = Kin.load(tag.getCompound("Kin"));
        chakra = tag.getString("Chakra");
        hairDay = tag.contains("HairDay") ? tag.getLong("HairDay") : -1;
        pose = tag.getString("Pose");
        light = tag.getString("Light");
        mode = Mode.byId(tag.getByte("Mode"));
        held = tag.getBoolean("Held");
        holdX = tag.getDouble("HoldX");
        holdY = tag.getDouble("HoldY");
        holdZ = tag.getDouble("HoldZ");
        rolls.clear();
        for (Tag entry : tag.getList("Rolls", Tag.TAG_COMPOUND)) {
            rolls.add(GeneticRoll.load((CompoundTag) entry));
        }
        chosen = tag.getInt("Chosen");
        rerollsUsed = tag.getInt("RerollsUsed");
        talentRerollsUsed = tag.getInt("TalentRerollsUsed");
        origin = tag.getString("Origin");
        originRerollsUsed = tag.getInt("OriginRerollsUsed");
        birth = tag.getString("Birth");
        birthQuality = tag.contains("BirthQuality") ? tag.getFloat("BirthQuality") : 1f;
        birthSecret = tag.getBoolean("BirthSecret");
        birthRerollsUsed = tag.getInt("BirthRerollsUsed");
        sharedUsed = tag.getInt("SharedUsed");
        int[] m = tag.getIntArray("PityMisses");
        for (int i = 0; i < misses.length; i++) {
            misses[i] = i < m.length ? Math.max(0, m[i]) : 0;
        }
        // Talent sets per roll; rolls saved before talent rerolls existed start with their own set.
        talentSets.clear();
        talentChoice.clear();
        ListTag sets = tag.getList("TalentSets", Tag.TAG_COMPOUND);
        for (int i = 0; i < rolls.size(); i++) {
            List<List<String>> seen = new ArrayList<>();
            int choice = 0;
            if (i < sets.size()) {
                CompoundTag entry = sets.getCompound(i);
                for (Tag set : entry.getList("Seen", Tag.TAG_LIST)) {
                    List<String> ids = new ArrayList<>();
                    for (Tag id : (ListTag) set) {
                        ids.add(id.getAsString());
                    }
                    seen.add(List.copyOf(ids));
                }
                choice = entry.getInt("Choice");
            }
            if (seen.isEmpty() || choice < 0 || choice >= seen.size() || !seen.get(choice).equals(rolls.get(i).talents())) {
                seen = new ArrayList<>(List.of(rolls.get(i).talents()));
                choice = 0;
            }
            talentSets.add(new ArrayList<>(seen));
            talentChoice.add(choice);
        }
    }
}
