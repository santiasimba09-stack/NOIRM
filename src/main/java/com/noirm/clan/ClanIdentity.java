package com.noirm.clan;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Who a player is: their clan and what it gave them. A copy of the clan's details is kept here so
 * it works even without the world's clan list (and survives the clan list changing).
 */
public final class ClanIdentity {
    private String clanId = "";
    private String clanName = "";
    private boolean canon;
    private final EnumMap<Nature, Float> natures = new EnumMap<>(Nature.class);
    private final EnumSet<ClanTrait> traits = EnumSet.noneOf(ClanTrait.class);
    private String kekkeiGenkai = "";
    private AwakeningPath awakening = AwakeningPath.WILL;
    /** What the blood gives ({@code com.noirm.traits.Perk} key → amount): a copy of the clan's perks. */
    private final java.util.Map<String, Float> perks = new java.util.TreeMap<>();
    /** The clan's secret techniques (only members can use them). */
    private final java.util.List<net.minecraft.resources.ResourceLocation> clanJutsu = new java.util.ArrayList<>();
    /** Bumped whenever the clan or its perks change (cached perk totals are rebuilt). */
    private int version;
    /** The house rolled at birth inside a clan that has houses (Hyūga: {@code main} or {@code branch}); empty otherwise. */
    private String house = "";
    /** What the house adds on top of the clan's perks (a copy of the clan file's house perks). */
    private final java.util.Map<String, Float> housePerks = new java.util.TreeMap<>();
    /**
     * The blood (docs/WAVE_UNIQUE.md Part A): one clan or two, where each perk came from, the dormant
     * kekkei genkai, the chakra colour. Old saves have none: they load as pure (their single clan).
     */
    private Bloodline lineage = Bloodline.NONE;
    /** The second clan's name and canon flag (shown without the world's clan list). */
    private String secondName = "";
    private boolean secondCanon;
    /** Whether the second clan's kekkei genkai has awakened, and the crises that didn't wake it. */
    private boolean dormantAwakened;
    private int dormantCrises;
    /** A two-nature release awakened in a crisis ("" none), and the crises that didn't wake one. */
    private String awakenedRelease = "";
    private int releaseCrises;

    public boolean isAssigned() {
        return !clanId.isEmpty();
    }

    public String clanId() {
        return clanId;
    }

    public String clanName() {
        return clanName;
    }

    public boolean isCanon() {
        return canon;
    }

    public Map<Nature, Float> natures() {
        return natures;
    }

    public Set<ClanTrait> traits() {
        return traits;
    }

    public boolean has(ClanTrait trait) {
        return traits.contains(trait);
    }

    public boolean hasSharingan() {
        return hasKekkei("sharingan");
    }

    public boolean hasByakugan() {
        return hasKekkei("byakugan");
    }

    /** The dominant clan's kekkei genkai, or the second clan's once it has awakened. */
    public boolean hasKekkei(String kekkei) {
        return !kekkei.isEmpty() && (kekkei.equals(kekkeiGenkai) || dormantAwakened && kekkei.equals(lineage.dormantKekkei()));
    }

    // ---------------------------------------------------------------- the bloodline (Lineage API: docs/CLANS.md)

    /** The blood: both clans, perk sources, dormant kekkei genkai (a pure, minimal one for old saves). */
    public Bloodline lineage() {
        return lineage.dominant().isEmpty() && !clanId.isEmpty()
                ? new Bloodline(clanId, "", true, List.of(), List.copyOf(traits), Map.copyOf(natures), "", "", false, 0, -1, -1, -1)
                : lineage;
    }

    /** One clan only (old saves always are). */
    public boolean isPure() {
        return lineage.second().isEmpty();
    }

    /** The second (non-dominant) clan's id, or "". */
    public String secondClanId() {
        return lineage.second();
    }

    public String secondClanName() {
        return secondName;
    }

    public boolean isSecondCanon() {
        return secondCanon;
    }

    /** Whether this blood carries {@code clan} (either parent). */
    public boolean hasBlood(String clan) {
        return !clan.isEmpty() && (clan.equals(clanId) || clan.equals(lineage.second()));
    }

    /** A second clan's kekkei genkai is still asleep. */
    public boolean hasDormant() {
        return !lineage.dormantKekkei().isEmpty() && !dormantAwakened;
    }

    public boolean dormantAwakened() {
        return dormantAwakened;
    }

    public int dormantCrises() {
        return dormantCrises;
    }

    public void addDormantCrisis() {
        dormantCrises++;
    }

    public String awakenedRelease() {
        return awakenedRelease;
    }

    public void setAwakenedRelease(String release) {
        awakenedRelease = release == null ? "" : release;
    }

    public int releaseCrises() {
        return releaseCrises;
    }

    public void addReleaseCrisis() {
        releaseCrises++;
    }

    /** The chakra colour (0xRRGGBB), 0 for the plain blue. */
    public int chakraColor() {
        return lineage.chakraColor();
    }

    public void setChakraColor(int color) {
        lineage = (lineage.dominant().isEmpty() ? lineage() : lineage).withChakraColor(color & 0xFFFFFF);
    }

    /** The dormant kekkei genkai wakes: its held-back perks arrive (the caller grants natures, jutsu and eyes). */
    public void awakenDormant() {
        if (!hasDormant()) {
            return;
        }
        dormantAwakened = true;
        lineage.dormantPerks().forEach((k, v) -> perks.merge(k, v, Float::sum));
        if ("sharingan".equals(lineage.dormantKekkei()) && awakening == AwakeningPath.WILL) {
            awakening = AwakeningPath.SHARINGAN; // later crises raise the Sharingan as an Uchiha's would
        }
        version++;
    }

    public AwakeningPath awakening() {
        return awakening;
    }

    public String kekkeiGenkai() {
        return kekkeiGenkai;
    }

    public java.util.Map<String, Float> perks() {
        return java.util.Collections.unmodifiableMap(perks);
    }

    public java.util.List<net.minecraft.resources.ResourceLocation> clanJutsu() {
        return java.util.Collections.unmodifiableList(clanJutsu);
    }

    public int version() {
        return version;
    }

    /** The house rolled at birth ({@code ""}: none, or not rolled yet). */
    public String house() {
        return house;
    }

    public java.util.Map<String, Float> housePerks() {
        return java.util.Collections.unmodifiableMap(housePerks);
    }

    /** Puts the member in a house (ClanHouses), with what it adds. */
    public void setHouse(String house, java.util.Map<String, Float> perks) {
        this.house = house == null ? "" : house;
        housePerks.clear();
        housePerks.putAll(perks);
        version++;
    }

    /** Takes the clan's current perks and clan jutsu (old saves, a clan file that changed). */
    public void refreshPerks(Clan clan) {
        perks.clear();
        perks.putAll(clan.perks());
        clanJutsu.clear();
        clanJutsu.addAll(clan.clanJutsu());
        version++;
    }

    /** Adds a clan jutsu to what this blood may use (a woken second clan's). */
    public void addClanJutsu(net.minecraft.resources.ResourceLocation id) {
        if (!clanJutsu.contains(id)) {
            clanJutsu.add(id);
            version++;
        }
    }

    /** Sets one perk directly (commands, tests); 0 removes it. */
    public void setPerk(String key, float amount) {
        if (amount == 0f) {
            perks.remove(key);
        } else {
            perks.put(key, amount);
        }
        version++;
    }

    /** 0 if the player doesn't have this nature at all. */
    public float affinity(Nature nature) {
        return natures.getOrDefault(nature, 0f);
    }

    /** Gives a nature (from training etc.), keeping whichever affinity is higher. */
    public void addNature(Nature nature, float affinity) {
        natures.merge(nature, affinity, Math::max);
    }

    /**
     * Takes a rolled bloodline: the dominant clan's name, kekkei genkai, awakening path and clan jutsu, the
     * rolled natures, the inherited traits and perks. The second clan's clan jutsu come too unless it has a
     * kekkei genkai (then they wait for it to awaken).
     */
    public void setFrom(Bloodline blood, Clan dominant, Clan second) {
        clanId = dominant.id();
        clanName = dominant.name();
        canon = dominant.canon();
        natures.clear();
        natures.putAll(blood.natures());
        traits.clear();
        traits.addAll(blood.traits());
        kekkeiGenkai = dominant.kekkeiGenkai().orElse("");
        awakening = dominant.awakening();
        perks.clear();
        perks.putAll(blood.perks());
        clanJutsu.clear();
        clanJutsu.addAll(dominant.clanJutsu());
        // Hiden arts aren't born (a parent or origin teaches them: Bloodlines.teachHiden), a family has none
        // (clan revision); a partnership's bond comes with the blood.
        if (second != null && second.kekkeiGenkai().isEmpty() && Bloodlines.bornWithJutsu(second)) {
            second.clanJutsu().stream().filter(id -> !clanJutsu.contains(id)).forEach(clanJutsu::add);
        }
        house = ""; // the dominant clan's house (Hyūga) is rolled again
        housePerks.clear();
        lineage = blood;
        secondName = second == null ? "" : second.name();
        secondCanon = second != null && second.canon();
        dormantAwakened = false;
        dormantCrises = 0;
        awakenedRelease = "";
        releaseCrises = 0;
        version++;
    }

    public void setFrom(Clan clan) {
        clanId = clan.id();
        clanName = clan.name();
        canon = clan.canon();
        natures.clear();
        natures.putAll(clan.natures());
        traits.clear();
        traits.addAll(clan.traits());
        kekkeiGenkai = clan.kekkeiGenkai().orElse("");
        awakening = clan.awakening();
        house = ""; // a new clan: its house (if it has houses) is rolled again
        housePerks.clear();
        refreshPerks(clan);
        lineage = Bloodline.pure(clan).withChakraColor(lineage.chakraColor());
        secondName = "";
        secondCanon = false;
        dormantAwakened = false;
        dormantCrises = 0;
        awakenedRelease = "";
        releaseCrises = 0;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Id", clanId);
        tag.putString("Name", clanName);
        tag.putBoolean("Canon", canon);
        CompoundTag natureTag = new CompoundTag();
        natures.forEach((nature, affinity) -> natureTag.putFloat(nature.getSerializedName(), affinity));
        tag.put("Natures", natureTag);
        ListTag traitList = new ListTag();
        traits.forEach(t -> traitList.add(StringTag.valueOf(t.getSerializedName())));
        tag.put("Traits", traitList);
        tag.putString("KekkeiGenkai", kekkeiGenkai);
        tag.putString("Awakening", awakening.getSerializedName());
        CompoundTag perkTag = new CompoundTag();
        perks.forEach(perkTag::putFloat);
        tag.put("Perks", perkTag);
        ListTag jutsuList = new ListTag();
        clanJutsu.forEach(id -> jutsuList.add(StringTag.valueOf(id.toString())));
        tag.put("ClanJutsu", jutsuList);
        if (!house.isEmpty()) {
            tag.putString("House", house);
            CompoundTag houseTag = new CompoundTag();
            housePerks.forEach(houseTag::putFloat);
            tag.put("HousePerks", houseTag);
        }
        if (!lineage.dominant().isEmpty() || lineage.chakraColor() != 0) {
            CompoundTag blood = lineage.save();
            blood.putString("SecondName", secondName);
            blood.putBoolean("SecondCanon", secondCanon);
            blood.putBoolean("Awakened", dormantAwakened);
            blood.putInt("DormantCrises", dormantCrises);
            blood.putString("Release", awakenedRelease);
            blood.putInt("ReleaseCrises", releaseCrises);
            tag.put("Lineage", blood);
        }
        return tag;
    }

    public void load(CompoundTag tag) {
        clanId = tag.getString("Id");
        clanName = tag.getString("Name");
        canon = tag.getBoolean("Canon");
        natures.clear();
        CompoundTag natureTag = tag.getCompound("Natures");
        for (Nature nature : Nature.values()) {
            if (natureTag.contains(nature.getSerializedName())) {
                natures.put(nature, natureTag.getFloat(nature.getSerializedName()));
            }
        }
        traits.clear();
        for (Tag t : tag.getList("Traits", Tag.TAG_STRING)) {
            for (ClanTrait trait : ClanTrait.values()) {
                if (trait.getSerializedName().equals(t.getAsString())) {
                    traits.add(trait);
                }
            }
        }
        kekkeiGenkai = tag.getString("KekkeiGenkai");
        awakening = AwakeningPath.WILL;
        for (AwakeningPath path : AwakeningPath.values()) {
            if (path.getSerializedName().equals(tag.getString("Awakening"))) {
                awakening = path;
            }
        }
        perks.clear();
        CompoundTag perkTag = tag.getCompound("Perks");
        for (String key : perkTag.getAllKeys()) {
            perks.put(key, perkTag.getFloat(key));
        }
        clanJutsu.clear();
        for (Tag t : tag.getList("ClanJutsu", Tag.TAG_STRING)) {
            net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(t.getAsString());
            if (id != null) {
                clanJutsu.add(id);
            }
        }
        house = tag.getString("House"); // old saves: none, rolled at the next login (ClanHouses)
        housePerks.clear();
        CompoundTag houseTag = tag.getCompound("HousePerks");
        for (String key : houseTag.getAllKeys()) {
            housePerks.put(key, houseTag.getFloat(key));
        }
        // Old saves have no lineage: they stay pure, their single clan (docs/WAVE_UNIQUE.md A.10).
        CompoundTag blood = tag.getCompound("Lineage");
        lineage = tag.contains("Lineage") ? Bloodline.load(blood) : Bloodline.NONE;
        secondName = blood.getString("SecondName");
        secondCanon = blood.getBoolean("SecondCanon");
        dormantAwakened = blood.getBoolean("Awakened");
        dormantCrises = blood.getInt("DormantCrises");
        awakenedRelease = blood.getString("Release");
        releaseCrises = blood.getInt("ReleaseCrises");
        version++;
    }
}
