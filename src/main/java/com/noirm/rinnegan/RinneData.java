package com.noirm.rinnegan;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import java.util.UUID;

import java.util.Locale;

/**
 * What a player's Rinnegan is and how far its waking has come (docs/WAVE_RINNEGAN.md). Part of
 * {@link com.noirm.dojutsu.EyeData}; the rules are in {@link Rinnegan}.
 */
public final class RinneData {
    /** One eye (the other keeps its Mangekyō), both, or a pair that grew in somebody else. */
    public enum Eyes {
        NONE, ONE, BOTH, BORROWED;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        static Eyes byKey(String key) {
            for (Eyes eyes : values()) {
                if (eyes.key().equals(key)) {
                    return eyes;
                }
            }
            return NONE;
        }
    }

    private Eyes eyes = Eyes.NONE;
    /** The day something moved behind the eyes (a brush with death); -1: it hasn't. */
    private long stirred = -1;
    /** How many nights of the wheel have been dreamt, and the day of the last one. */
    private int dreams;
    /** Who fell to them first, and the last one of theirs who fell. */
    private String first = "", lost = "";
    private long lastDream = -1;
    /** The rings are opening: the scene runs, and they are given when it ends. */
    private boolean choosing;
    /** Not saved: since when (game time, -1 unknown), and whether it began in a fight. */
    private long opening = -1;
    private boolean fight;
    /** Standing at the water in front of the Sage, and what his eye was asked for (0: they have never met). See {@link SageGift}. */
    private boolean meeting;
    private int gift;
    private RinnePath path = RinnePath.DEVA;
    /** The rings show when the eyes are open; put away, the eyes are what they were before. */
    private boolean shown = true;
    /** Hearts given to the great powers (in health points), and the day one last came back. */
    private float paid;
    private long lastMend = -1;
    /** The day the wheel last turned once more for its owner ({@link RinneMastery}, the Outer path's last ring). */
    private long lastLife = -100;
    /** The souls that burn beside them ({@link RinneSouls}), the oldest first: pages in {@link WheelDead}. */
    private final java.util.List<UUID> lamps = new java.util.ArrayList<>();
    /** Who takes which of the six paths ({@link WheelDead.Dead#id}; {@link RinneSix#NOBODY}: whoever is best), and whether they stood when their owner left. */
    private final UUID[] places = nobody();
    private boolean sixUp;
    /** The beast that stays at their side ({@link BeastKind}), -1 none. */
    private int stays = -1;
    /** {@link RinneDeed}. */
    private final int[] deeds = new int[RinneDeed.values().length];
    /** What each path has learnt, in tenths of a point ({@link RinneMastery}). */
    private final int[] used = new int[RinnePath.values().length];
    /** The same for the eyes' own power (trading places, or the shadows and the stars). */
    private int own;

    // Not saved: how long each path's two powers still rest (game time), and how long they rest in all.
    private final long[][] restUntil = new long[RinnePath.values().length][2];
    private final int[][] restFor = new int[RinnePath.values().length][2];
    /** Trades made since the eye last rested, and when it will have rested (game time). */
    private int trades, tradeFor = RinneTrade.REST;
    private long tradesBack;
    /** When the shadows and the stars answer again (game time), and how long that rest is in all. */
    private final long[] ownUntil = new long[2];
    private final int[] ownFor = {RinneOwn.SHADES_REST, RinneOwn.STARS_REST};
    /** The places the eye keeps for its doors, where the last one led (a number on the ring), and when the next may open. */
    private final DoorPlaces.Place[] kept = new DoorPlaces.Place[DoorPlaces.KEEPS];
    /** The animal called last ({@link BeastKind}). */
    private int beast;
    private int lastDoor, doorFor = RinneDoors.REST;
    private boolean doorCrew = true;
    private long huskBack;
    private long doorBack;

    private transient float over;
    /** Standing in the Centre ({@link RinneCentre}): never saved. */
    private transient boolean centred;

    public Eyes eyes() {
        return eyes;
    }

    public void setEyes(Eyes eyes) {
        this.eyes = eyes;
        robbed = false;
        shown = true;
        if (eyes != Eyes.NONE) {
            choosing = false;
        }
    }

    /** Are the rings the ones that show? Somebody else's never leave the eye they grew into. */
    public boolean shown() {
        return shown || eyes == Eyes.BORROWED;
    }

    public void setShown(boolean shown) {
        this.shown = shown;
    }

    /** Do these eyes have rings on that side (shown or put away)? */
    public boolean covers(com.noirm.dojutsu.EyeSide side) {
        return eyes == Eyes.BOTH || eyes == Eyes.BORROWED || eyes == Eyes.ONE && side == com.noirm.dojutsu.EyeSide.LEFT;
    }

    public boolean has() {
        return eyes != Eyes.NONE;
    }

    public long stirred() {
        return stirred;
    }

    public void setStirred(long day) {
        stirred = day;
        dreams = 0;
        lastDream = -1;
    }

    public int dreams() {
        return dreams;
    }

    public long lastDream() {
        return lastDream;
    }

    public void dreamt(long day) {
        dreams++;
        lastDream = day;
    }

    public boolean choosing() {
        return choosing;
    }

    public void setChoosing(boolean choosing) {
        this.choosing = choosing;
    }

    void opens(long now, boolean inFight) {
        choosing = true;
        opening = now;
        fight = inFight;
    }

    long opening() {
        return opening;
    }

    public boolean meeting() {
        return meeting;
    }

    void meets(long now) {
        meeting = true;
        opening = now;
    }

    public int gift() {
        return gift;
    }

    void given(int answer) {
        meeting = false;
        gift = answer;
    }

    boolean openedInFight() {
        return opening >= 0 && fight;
    }

    public RinnePath path() {
        return path;
    }

    public void setPath(RinnePath path) {
        this.path = path;
    }

    /** Chakra past the brim ({@link RinneHunger}): it is spent first, and never kept over a night. */
    public float over() {
        return over;
    }

    public void setOver(float much) {
        over = much;
    }

    public boolean centred() {
        return centred;
    }

    void setCentred(boolean on) {
        centred = on;
    }

    public float paid() {
        return paid;
    }

    public void setPaid(float health) {
        paid = Math.max(0f, health);
    }

    public UUID[] places() {
        return places;
    }

    public boolean sixUp() {
        return sixUp;
    }

    void setSixUp(boolean up) {
        sixUp = up;
    }

    public int stays() {
        return stays;
    }

    void setStays(int beast) {
        stays = beast;
    }

    public int[] deeds() {
        return deeds.clone();
    }

    public int deed(RinneDeed deed) {
        return deeds[deed.ordinal()];
    }

    public void did(RinneDeed deed, int times) {
        deeds[deed.ordinal()] = Math.max(0, deeds[deed.ordinal()] + times);
    }

    /** The most of it at once. */
    public void most(RinneDeed deed, int much) {
        deeds[deed.ordinal()] = Math.max(deeds[deed.ordinal()], much);
    }

    public java.util.List<UUID> lamps() {
        return lamps;
    }

    long lastLife() {
        return lastLife;
    }

    void lived(long day) {
        lastLife = day;
    }

    public long lastMend() {
        return lastMend;
    }

    public void setLastMend(long day) {
        lastMend = day;
    }

    public int used(RinnePath path) {
        return used[path.ordinal()];
    }

    public void use(RinnePath path, int points) {
        used[path.ordinal()] = Mth.clamp(used[path.ordinal()] + points, 0, 1_000_000);
    }

    /** Ticks {@code path}'s power (0 the first key, 1 the second) still rests. */
    public int rest(RinnePath path, int which, long now) {
        return (int) Mth.clamp(restUntil[path.ordinal()][which] - now, 0, Integer.MAX_VALUE);
    }

    public int restFor(RinnePath path, int which) {
        return Math.max(1, restFor[path.ordinal()][which]);
    }

    public void rest(RinnePath path, int which, long now, int ticks) {
        restUntil[path.ordinal()][which] = now + ticks;
        restFor[path.ordinal()][which] = ticks;
    }

    public void clearRests() {
        for (long[] two : restUntil) {
            two[0] = two[1] = 0;
        }
        trades = 0;
        tradesBack = 0;
        doorBack = 0;
        huskBack = 0;
        ownUntil[0] = ownUntil[1] = 0;
    }

    /** Ticks until Utsuro can be called again. */
    public int huskRest(long now) {
        return (int) Mth.clamp(huskBack - now, 0, Integer.MAX_VALUE);
    }

    public void huskRest(long now, int ticks) {
        huskBack = now + ticks;
    }

    /** Ticks until the shadows (0) or the stars (1) answer again. */
    public int ownRest(int which, long now) {
        return (int) Mth.clamp(ownUntil[which] - now, 0, Integer.MAX_VALUE);
    }

    public int ownFor(int which) {
        return ownFor[which];
    }

    public void restOwn(int which, long now, int ticks) {
        ownUntil[which] = now + ticks;
        ownFor[which] = Math.max(1, ticks);
    }

    /** Exactly so much learnt ({@code /noirm rinnegan master}). */
    public void learnt(RinnePath path, int tenths) {
        used[path.ordinal()] = Math.max(0, tenths);
    }

    public void learntOwn(int tenths) {
        own = Math.max(0, tenths);
    }

    public int usedOwn() {
        return own;
    }

    public void useOwn(int points) {
        own = Mth.clamp(own + points, 0, 1_000_000);
    }

    /** How many places can still be traded before the eye has to rest. */
    public int trades(long now) {
        return now >= tradesBack ? mostTrades() : mostTrades() - trades;
    }

    /** How many places the eye trades before it rests. */
    public int mostTrades() {
        return RinneTrade.THREE + (gift == SageGift.END ? SageGift.END_TRADES : 0);
    }

    /** Ticks until it can trade again (0: it can). */
    public int tradeRest(long now) {
        return trades(now) > 0 ? 0 : (int) Mth.clamp(tradesBack - now, 0, Integer.MAX_VALUE);
    }

    /** Ticks until all of them are back. */
    public int tradesBack(long now) {
        return (int) Mth.clamp(tradesBack - now, 0, Integer.MAX_VALUE);
    }

    public int tradeFor() {
        return tradeFor;
    }

    /** One more trade: {@code rest} ticks after the last one all of them are back. */
    public void traded(long now, int rest) {
        trades = now >= tradesBack ? 1 : trades + 1;
        tradesBack = now + rest;
        tradeFor = Math.max(1, rest);
    }

    /** One of the {@link DoorPlaces#KEEPS} places the eye keeps, or null. */
    public DoorPlaces.Place kept(int i) {
        return kept[i];
    }

    public void keep(int i, DoorPlaces.Place place) {
        kept[i] = place;
    }

    public int beast() {
        return beast;
    }

    void beast(int which) {
        beast = which;
    }

    /** Does the crew come along through a door? */
    public boolean doorCrew() {
        return doorCrew;
    }

    void doorCrew(boolean comes) {
        doorCrew = comes;
    }

    public int lastDoor() {
        return lastDoor;
    }

    /** A door to number {@code which} of the ring was opened; the next one may in {@code rest} ticks. */
    public void opened(int which, long now, int rest) {
        lastDoor = which;
        doorBack = now + rest;
        doorFor = Math.max(1, rest);
    }

    public int doorRest(long now) {
        return (int) Mth.clamp(doorBack - now, 0, Integer.MAX_VALUE);
    }

    public int doorFor() {
        return doorFor;
    }

    public String first() {
        return first;
    }

    public String lost() {
        return lost;
    }

    /** Somebody died: by their hand, or one of their own. */
    public void died(String name, boolean theirs) {
        if (theirs) {
            lost = name;
        } else if (first.isEmpty()) {
            first = name;
        }
    }

    /** What a moon that stays takes of all the chakra they could hold ({@link KeptMoons}). */
    private float moonTakes;

    public float moonTakes() {
        return moonTakes;
    }

    void setMoonTakes(float takes) {
        moonTakes = takes;
    }

    /** The warm bell they have hung up at home. */
    private UUID homeBell;

    public UUID homeBell() {
        return homeBell;
    }

    void setHomeBell(UUID id) {
        homeBell = id;
    }

    /** The day they opened (-1: before anybody wrote it down), how often its bearer has stood in front of the Sage, and whether they told him the truth. */
    private long since = -1;
    private int sages;
    private boolean honest;
    /** Somebody has the right one of the two. */
    private boolean robbed;
    private String robber = "";
    /** The day each of the three great talks happened, by name. */
    private final java.util.Map<String, Integer> told = new java.util.HashMap<>();

    /** The day the rings opened; {@code today}, if nobody knows. */
    long since(long today) {
        if (since < 0) {
            since = today;
        }
        return since;
    }

    void opened(long day) {
        since = day;
    }

    /** 1: not again yet (whoever opened their own has the one meeting before them); 2: that too. */
    public int sages() {
        return Math.max(1, sages);
    }

    void metAgain(boolean truth) {
        sages = 2;
        honest = truth;
    }

    public boolean honest() {
        return honest;
    }

    public boolean robbed() {
        return robbed;
    }

    /** Who has it. */
    String robber() {
        return robber;
    }

    void rob(String by) {
        robbed = true;
        robber = by;
        eyes = Eyes.ONE;
    }

    void unrob() {
        robbed = false;
        eyes = Eyes.BOTH;
    }

    /** A small thing that is remembered by its name. */
    public int note(String key) {
        return told.getOrDefault(key, 0);
    }

    public void note(String key, int value) {
        told.put(key, value);
    }

    private static UUID[] nobody() {
        UUID[] out = new UUID[RinneSix.COUNT];
        java.util.Arrays.fill(out, RinneSix.NOBODY);
        return out;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Eyes", eyes.key());
        tag.putLong("Stirred", stirred);
        tag.putInt("Dreams", dreams);
        tag.putString("First", first);
        tag.putString("Lost", lost);
        tag.putLong("LastDream", lastDream);
        tag.putBoolean("Choosing", choosing);
        tag.putString("Path", path.key());
        tag.putBoolean("Away", !shown);
        tag.putFloat("Paid", paid);
        tag.putLong("LastMend", lastMend);
        tag.putLong("LastLife", lastLife);
        net.minecraft.nbt.ListTag chosen = new net.minecraft.nbt.ListTag();
        for (UUID place : places) {
            chosen.add(net.minecraft.nbt.NbtUtils.createUUID(place));
        }
        tag.put("Places", chosen);
        net.minecraft.nbt.ListTag souls = new net.minecraft.nbt.ListTag();
        lamps.forEach(id -> souls.add(net.minecraft.nbt.NbtUtils.createUUID(id)));
        tag.put("Lamps", souls);
        if (homeBell != null) {
            tag.putUUID("HomeBell", homeBell);
        }
        tag.putFloat("MoonTakes", moonTakes);
        tag.putBoolean("SixUp", sixUp);
        tag.putIntArray("Deeds", deeds);
        tag.putInt("Stays", stays);
        tag.putIntArray("Learnt", used);
        tag.putInt("LearntOwn", own);
        tag.put("Kept", DoorPlaces.save(kept));
        tag.putInt("LastDoor", lastDoor);
        tag.putBoolean("DoorAlone", !doorCrew);
        tag.putInt("Beast", beast);
        tag.putBoolean("Meeting", meeting);
        tag.putInt("Gift", gift);
        tag.putLong("Since", since);
        tag.putInt("Sages", sages);
        tag.putBoolean("Honest", honest);
        tag.putBoolean("Robbed", robbed);
        tag.putString("Robber", robber);
        CompoundTag notes = new CompoundTag();
        told.forEach(notes::putInt);
        tag.put("Notes", notes);
        return tag;
    }

    void load(CompoundTag tag) {
        eyes = Eyes.byKey(tag.getString("Eyes"));
        stirred = tag.contains("Stirred") ? tag.getLong("Stirred") : -1;
        dreams = tag.getInt("Dreams");
        first = tag.getString("First");
        lost = tag.getString("Lost");
        lastDream = tag.contains("LastDream") ? tag.getLong("LastDream") : -1;
        choosing = tag.getBoolean("Choosing");
        path = RinnePath.byKey(tag.getString("Path"));
        shown = !tag.getBoolean("Away");
        paid = Math.max(0f, tag.getFloat("Paid"));
        lastMend = tag.contains("LastMend") ? tag.getLong("LastMend") : -1;
        lastLife = tag.contains("LastLife") ? tag.getLong("LastLife") : -100;
        net.minecraft.nbt.ListTag chosen = tag.getList("Places", net.minecraft.nbt.Tag.TAG_INT_ARRAY);
        for (int i = 0; i < places.length; i++) {
            places[i] = i < chosen.size() ? net.minecraft.nbt.NbtUtils.loadUUID(chosen.get(i)) : RinneSix.NOBODY;
        }
        lamps.clear();
        tag.getList("Lamps", net.minecraft.nbt.Tag.TAG_INT_ARRAY).forEach(id -> lamps.add(net.minecraft.nbt.NbtUtils.loadUUID(id)));
        homeBell = tag.hasUUID("HomeBell") ? tag.getUUID("HomeBell") : null;
        moonTakes = tag.getFloat("MoonTakes");
        sixUp = tag.getBoolean("SixUp");
        stays = tag.contains("Stays") ? tag.getInt("Stays") : -1;
        int[] did = tag.getIntArray("Deeds");
        System.arraycopy(did, 0, deeds, 0, Math.min(did.length, deeds.length));
        own = tag.contains("LearntOwn") ? tag.getInt("LearntOwn") : RinneMastery.fromUses(tag.getInt("Own"));
        DoorPlaces.load(kept, tag.getList("Kept", net.minecraft.nbt.Tag.TAG_COMPOUND));
        beast = tag.getInt("Beast");
        lastDoor = Mth.clamp(tag.getInt("LastDoor"), 0, 2 + DoorPlaces.KEEPS);
        doorCrew = !tag.getBoolean("DoorAlone");
        meeting = tag.getBoolean("Meeting");
        gift = tag.getInt("Gift");
        since = tag.contains("Since") ? tag.getLong("Since") : -1;
        sages = tag.getInt("Sages");
        honest = tag.getBoolean("Honest");
        robbed = tag.getBoolean("Robbed");
        robber = tag.getString("Robber");
        told.clear();
        CompoundTag notes = tag.getCompound("Notes");
        notes.getAllKeys().forEach(key -> told.put(key, notes.getInt(key)));
        boolean old = !tag.contains("Learnt"); // (before 0.58 they grew by use alone)
        int[] saved = tag.getIntArray(old ? "Used" : "Learnt");
        for (int i = 0; i < Math.min(saved.length, used.length); i++) {
            used[i] = old ? RinneMastery.fromUses(saved[i]) : saved[i];
        }
    }

    /** For {@link com.noirm.dojutsu.EyeData}, which lives in another package. */
    public static CompoundTag save(RinneData data) {
        return data.save();
    }

    public static void load(RinneData data, CompoundTag tag) {
        data.load(tag);
    }
}
