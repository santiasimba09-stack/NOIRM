package com.noirm.creator;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * One roll of the "genetics" dice on the creation screen: a clan (from this world's clan list),
 * the blank starting values of the five rolled stats (before the clan's traits and perks change
 * them: reserves, taijutsu, speed, chakra control and willpower; vitality isn't rolled), and the
 * character's personal talents (biased by the clan, {@code com.noirm.traits.Talents#roll}).
 */
public record GeneticRoll(String clanId, int reserves, int taijutsu, int speed, int control, int willpower, List<String> talents,
                          com.noirm.clan.Bloodline blood, String birth, float birthQuality) {

    /** A roll without a birth (old saves, tests): an ordinary village birth (docs/WAVE_GENETICS.md G1). */
    public GeneticRoll(String clanId, int reserves, int taijutsu, int speed, int control, int willpower, List<String> talents,
                       com.noirm.clan.Bloodline blood) {
        this(clanId, reserves, taijutsu, speed, control, willpower, talents, blood, "", 1f);
    }

    public GeneticRoll(String clanId, int reserves, int taijutsu, int speed, int control, int willpower) {
        this(clanId, reserves, taijutsu, speed, control, willpower, List.of());
    }

    /** A roll without a bloodline (old saves, tests): the clan exactly as its file says. */
    public GeneticRoll(String clanId, int reserves, int taijutsu, int speed, int control, int willpower, List<String> talents) {
        this(clanId, reserves, taijutsu, speed, control, willpower, talents, com.noirm.clan.Bloodline.NONE);
    }

    /** Whether this roll carries a rolled bloodline (two clans, or a pure clan with rolled natures). */
    public boolean hasBlood() {
        return blood != null && !blood.dominant().isEmpty();
    }

    public int[] stats() {
        return new int[]{reserves, taijutsu, speed, control, willpower};
    }

    public GeneticRoll withTalents(List<String> talents) {
        return new GeneticRoll(clanId, reserves, taijutsu, speed, control, willpower, List.copyOf(talents), blood, birth, birthQuality);
    }

    public GeneticRoll withBirth(String birth, float quality) {
        return new GeneticRoll(clanId, reserves, taijutsu, speed, control, willpower, talents, blood, birth, quality);
    }

    /** The birth id, the village if none was rolled. */
    public String birthId() {
        return com.noirm.dna.Births.orVillage(birth);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Clan", clanId);
        tag.putIntArray("Stats", stats());
        ListTag list = new ListTag();
        talents.forEach(t -> list.add(StringTag.valueOf(t)));
        tag.put("Talents", list);
        if (hasBlood()) {
            tag.put("Blood", blood.save());
        }
        tag.putString("Birth", birth == null ? "" : birth);
        tag.putFloat("BirthQuality", birthQuality);
        return tag;
    }

    public static GeneticRoll load(CompoundTag tag) {
        int[] s = tag.getIntArray("Stats");
        int[] v = new int[5];
        for (int i = 0; i < 5; i++) {
            v[i] = i < s.length ? s[i] : CharacterCreator.STAT_MIN;
        }
        List<String> talents = new ArrayList<>();
        for (Tag t : tag.getList("Talents", Tag.TAG_STRING)) {
            talents.add(t.getAsString());
        }
        return new GeneticRoll(tag.getString("Clan"), v[0], v[1], v[2], v[3], v[4], List.copyOf(talents),
                tag.contains("Blood") ? com.noirm.clan.Bloodline.load(tag.getCompound("Blood")) : com.noirm.clan.Bloodline.NONE,
                tag.getString("Birth"), tag.contains("BirthQuality") ? tag.getFloat("BirthQuality") : 1f);
    }
}
