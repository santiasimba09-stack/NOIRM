package com.noirm.clan;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What one character's blood is (docs/WAVE_UNIQUE.md Part A): one clan (pure) or two (a father's and a
 * mother's), which one is dominant, every perk with the parent it came from, the inherited traits,
 * the rolled nature affinities, the second clan's dormant kekkei genkai, a half-blood special, a rare
 * pair, the chakra colour and the rolled hair, eye and skin colours. Made by {@link Bloodlines#roll}
 * (or {@link #pure} for a single clan exactly as its file says), kept in {@link ClanIdentity} and in
 * each creator roll. Immutable; awakening the dormant blood is tracked by {@link ClanIdentity}.
 *
 * @param dominant       the dominant clan's id (its kekkei genkai works from the start; it is {@code ClanIdentity.clanId()})
 * @param second         the other parent's clan id, or "" for a pure character
 * @param fatherDominant whether the dominant clan is the father's (otherwise the mother's): shown in the creator
 * @param picks          every perk of both clans: its value, where it came from and whether it was inherited
 * @param traits         the clan traits inherited (each from one parent at random)
 * @param natures        nature affinities (rolled, biased by both clans; a pure clan from {@link #pure} keeps its file's)
 * @param dormantKekkei  the second clan's kekkei genkai, asleep until a crisis wakes it ("" none)
 * @param special        a half-blood special's id ("" none)
 * @param rarePair       a rival or very powerful pair (both clans distrust you, hunters notice)
 * @param chakraColor    the character's own chakra colour (0xRRGGBB; 0 = the plain blue)
 * @param hair           rolled hair colour (0xRRGGBB) or -1
 * @param eyes           rolled eye colour or -1
 * @param skin           rolled skin colour or -1
 */
public record Bloodline(String dominant, String second, boolean fatherDominant, List<PerkPick> picks, List<ClanTrait> traits,
                        Map<Nature, Float> natures, String dormantKekkei, String special, boolean rarePair, int chakraColor,
                        int hair, int eyes, int skin) {

    /** Where a perk came from. */
    public static final byte DOMINANT = 0, SECOND = 1, SPECIAL = 2, DORMANT = 3;

    /**
     * One perk of the bloodline: {@code key} with {@code value} from {@code source} ({@link #DOMINANT},
     * {@link #SECOND}, {@link #SPECIAL}, or {@link #DORMANT}: held back with the sleeping kekkei genkai);
     * {@code kept} false = this parent's perk was <i>not</i> inherited (shown greyed in the creator).
     */
    public record PerkPick(String key, float value, byte source, boolean kept) {
        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("K", key);
            t.putFloat("V", value);
            t.putByte("S", source);
            t.putBoolean("In", kept);
            return t;
        }

        static PerkPick load(CompoundTag t) {
            return new PerkPick(t.getString("K"), t.getFloat("V"), t.getByte("S"), t.getBoolean("In"));
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(key, 64);
            buf.writeFloat(value);
            buf.writeByte(source);
            buf.writeBoolean(kept);
        }

        static PerkPick decode(FriendlyByteBuf buf) {
            return new PerkPick(buf.readUtf(64), buf.readFloat(), buf.readByte(), buf.readBoolean());
        }
    }

    public static final Bloodline NONE = new Bloodline("", "", true, List.of(), List.of(), Map.of(), "", "", false, 0, -1, -1, -1);

    /** A pure character of {@code clan}, exactly as its file says (its natures, perks and traits in full). */
    public static Bloodline pure(Clan clan) {
        List<PerkPick> picks = new ArrayList<>();
        new TreeMap<>(clan.perks()).forEach((k, v) -> picks.add(new PerkPick(k, v, DOMINANT, true)));
        return new Bloodline(clan.id(), "", true, List.copyOf(picks), List.copyOf(clan.traits()), Map.copyOf(clan.natures()),
                "", "", false, 0, -1, -1, -1);
    }

    /** One clan only. */
    public boolean isPure() {
        return second.isEmpty();
    }

    /** Whether this is a mix of exactly these two clans. */
    public boolean hasRare(String a, String b) {
        return !second.isEmpty() && (dominant.equals(a) && second.equals(b) || dominant.equals(b) && second.equals(a));
    }

    /** The father's clan id. */
    public String father() {
        return fatherDominant || second.isEmpty() ? dominant : second;
    }

    /** The mother's clan id ("" for a pure character's single clan: both parents share it). */
    public String mother() {
        return second.isEmpty() ? dominant : fatherDominant ? second : dominant;
    }

    /** The perks this blood gives now (inherited and the special; dormant ones not): key → amount. */
    public Map<String, Float> perks() {
        Map<String, Float> out = new TreeMap<>();
        for (PerkPick p : picks) {
            if (p.kept() && p.source() != DORMANT) {
                out.merge(p.key(), p.value(), Float::sum);
            }
        }
        return out;
    }

    /** The perks held back with the dormant kekkei genkai (they arrive when it awakens). */
    public Map<String, Float> dormantPerks() {
        Map<String, Float> out = new TreeMap<>();
        for (PerkPick p : picks) {
            if (p.kept() && p.source() == DORMANT) {
                out.merge(p.key(), p.value(), Float::sum);
            }
        }
        return out;
    }

    /** The same blood with another chakra colour. */
    public Bloodline withChakraColor(int color) {
        return new Bloodline(dominant, second, fatherDominant, picks, traits, natures, dormantKekkei, special, rarePair, color, hair, eyes, skin);
    }

    // ---------------------------------------------------------------- saving

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Dominant", dominant);
        tag.putString("Second", second);
        tag.putBoolean("FatherDominant", fatherDominant);
        ListTag list = new ListTag();
        picks.forEach(p -> list.add(p.save()));
        tag.put("Picks", list);
        ListTag traitList = new ListTag();
        traits.forEach(t -> traitList.add(StringTag.valueOf(t.getSerializedName())));
        tag.put("Traits", traitList);
        CompoundTag natureTag = new CompoundTag();
        natures.forEach((n, a) -> natureTag.putFloat(n.getSerializedName(), a));
        tag.put("Natures", natureTag);
        tag.putString("Dormant", dormantKekkei);
        tag.putString("Special", special);
        tag.putBoolean("RarePair", rarePair);
        tag.putInt("Chakra", chakraColor);
        tag.putIntArray("Look", new int[]{hair, eyes, skin});
        return tag;
    }

    public static Bloodline load(CompoundTag tag) {
        List<PerkPick> picks = new ArrayList<>();
        for (Tag t : tag.getList("Picks", Tag.TAG_COMPOUND)) {
            picks.add(PerkPick.load((CompoundTag) t));
        }
        List<ClanTrait> traits = new ArrayList<>();
        for (Tag t : tag.getList("Traits", Tag.TAG_STRING)) {
            for (ClanTrait trait : ClanTrait.values()) {
                if (trait.getSerializedName().equals(t.getAsString())) {
                    traits.add(trait);
                }
            }
        }
        Map<Nature, Float> natures = new EnumMap<>(Nature.class);
        CompoundTag natureTag = tag.getCompound("Natures");
        for (Nature n : Nature.values()) {
            if (natureTag.contains(n.getSerializedName())) {
                natures.put(n, natureTag.getFloat(n.getSerializedName()));
            }
        }
        int[] look = tag.getIntArray("Look");
        return new Bloodline(tag.getString("Dominant"), tag.getString("Second"), !tag.contains("FatherDominant") || tag.getBoolean("FatherDominant"),
                List.copyOf(picks), List.copyOf(traits), natures.isEmpty() ? Map.of() : Map.copyOf(natures), tag.getString("Dormant"),
                tag.getString("Special"), tag.getBoolean("RarePair"), tag.getInt("Chakra"),
                look.length > 0 ? look[0] : -1, look.length > 1 ? look[1] : -1, look.length > 2 ? look[2] : -1);
    }

    // ---------------------------------------------------------------- network

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(dominant, 64);
        buf.writeUtf(second, 64);
        buf.writeBoolean(fatherDominant);
        buf.writeVarInt(picks.size());
        picks.forEach(p -> p.encode(buf));
        buf.writeVarInt(traits.size());
        traits.forEach(t -> buf.writeVarInt(t.ordinal()));
        buf.writeVarInt(natures.size());
        natures.forEach((n, a) -> {
            buf.writeVarInt(n.ordinal());
            buf.writeFloat(a);
        });
        buf.writeUtf(dormantKekkei, 32);
        buf.writeUtf(special, 64);
        buf.writeBoolean(rarePair);
        buf.writeInt(chakraColor);
        buf.writeInt(hair);
        buf.writeInt(eyes);
        buf.writeInt(skin);
    }

    public static Bloodline decode(FriendlyByteBuf buf) {
        String dominant = buf.readUtf(64);
        String second = buf.readUtf(64);
        boolean fatherDominant = buf.readBoolean();
        int n = Math.min(buf.readVarInt(), 256);
        List<PerkPick> picks = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            picks.add(PerkPick.decode(buf));
        }
        int t = Math.min(buf.readVarInt(), 32);
        List<ClanTrait> traits = new ArrayList<>();
        for (int i = 0; i < t; i++) {
            int o = buf.readVarInt();
            if (o >= 0 && o < ClanTrait.values().length) {
                traits.add(ClanTrait.values()[o]);
            }
        }
        int m = Math.min(buf.readVarInt(), 32);
        Map<Nature, Float> natures = new LinkedHashMap<>();
        for (int i = 0; i < m; i++) {
            int o = buf.readVarInt();
            float a = buf.readFloat();
            if (o >= 0 && o < Nature.values().length) {
                natures.put(Nature.values()[o], a);
            }
        }
        return new Bloodline(dominant, second, fatherDominant, List.copyOf(picks), List.copyOf(traits), natures, buf.readUtf(32),
                buf.readUtf(64), buf.readBoolean(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt());
    }
}
