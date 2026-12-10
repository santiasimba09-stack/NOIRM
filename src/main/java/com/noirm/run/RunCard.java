package com.noirm.run;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * What a character rolled and how rare it was (docs/WAVE_UNIQUE_RUNS.md): kept by the world ({@link RunData}) and shown
 * on the run card. Written when the character creator finishes.
 *
 * @param name         the character's name
 * @param picks        the clan, birth, origin and gifts, each with its chance and tier
 * @param rerollsUsed  rerolls spent in the creator, shared pool included
 * @param rerollsGiven rerolls the settings gave
 * @param childOfFate  took every first roll: no rerolls at all (a title)
 * @param day          the world day the character was made
 */
public record RunCard(String name, List<Pick> picks, int rerollsUsed, int rerollsGiven, boolean childOfFate, long day) {
    /**
     * One rolled thing. {@code label} is a translation key, or the text itself when {@code literal} (generated clans).
     */
    public record Pick(String category, String id, String label, boolean literal, float chance, int tier) {
        public RunSettings.Tier tierEnum() {
            return tier >= 0 && tier < RunSettings.Tier.values().length ? RunSettings.Tier.values()[tier] : RunSettings.Tier.CIVILIAN;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Category", category);
            t.putString("Id", id);
            t.putString("Label", label);
            t.putBoolean("Literal", literal);
            t.putFloat("Chance", chance);
            t.putInt("Tier", tier);
            return t;
        }

        static Pick load(CompoundTag t) {
            return new Pick(t.getString("Category"), t.getString("Id"), t.getString("Label"), t.getBoolean("Literal"),
                    t.getFloat("Chance"), t.getInt("Tier"));
        }

        void write(FriendlyByteBuf buf) {
            buf.writeUtf(category, 32);
            buf.writeUtf(id, 128);
            buf.writeUtf(label, 256);
            buf.writeBoolean(literal);
            buf.writeFloat(chance);
            buf.writeByte(tier);
        }

        static Pick read(FriendlyByteBuf buf) {
            return new Pick(buf.readUtf(32), buf.readUtf(128), buf.readUtf(256), buf.readBoolean(), buf.readFloat(), buf.readByte());
        }
    }

    /** The rarest pick (the highest tier, then the smallest chance), or null. */
    public Pick rarest() {
        Pick best = null;
        for (Pick p : picks) {
            if (best == null || p.tier > best.tier || p.tier == best.tier && p.chance < best.chance) {
                best = p;
            }
        }
        return best;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("Name", name);
        ListTag list = new ListTag();
        picks.forEach(p -> list.add(p.save()));
        t.put("Picks", list);
        t.putInt("Used", rerollsUsed);
        t.putInt("Given", rerollsGiven);
        t.putBoolean("ChildOfFate", childOfFate);
        t.putLong("Day", day);
        return t;
    }

    public static RunCard load(CompoundTag t) {
        List<Pick> picks = new ArrayList<>();
        ListTag list = t.getList("Picks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            picks.add(Pick.load(list.getCompound(i)));
        }
        return new RunCard(t.getString("Name"), List.copyOf(picks), t.getInt("Used"), t.getInt("Given"), t.getBoolean("ChildOfFate"),
                t.getLong("Day"));
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(name, 64);
        buf.writeVarInt(picks.size());
        picks.forEach(p -> p.write(buf));
        buf.writeVarInt(rerollsUsed);
        buf.writeVarInt(rerollsGiven);
        buf.writeBoolean(childOfFate);
        buf.writeVarLong(day);
    }

    public static RunCard read(FriendlyByteBuf buf) {
        String name = buf.readUtf(64);
        int n = Math.min(buf.readVarInt(), 32);
        List<Pick> picks = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            picks.add(Pick.read(buf));
        }
        return new RunCard(name, List.copyOf(picks), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarLong());
    }
}
