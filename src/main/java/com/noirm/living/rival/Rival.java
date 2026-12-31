package com.noirm.living.rival;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** One player's rival (docs/WAVE_UNIQUE.md, "The rival"): who they are, how strong, what they took from you. */
public final class Rival {
    public String name = "";
    public final List<String> clans = new ArrayList<>();
    /** "loyal" or "rogue": the opposite of yours. */
    public String path = "loyal";
    public float level;
    public long lastDay = -1;
    public int wins, losses;
    /** The day they were last seen training. */
    public long trainedDay = -10;
    /** Show up and fight the next time you're out of a village. */
    public boolean showUp;
    /** A challenge's meeting point (null = none) and the day it expires. */
    public BlockPos challenge;
    public long challengeUntil;
    /** What they took (your relic, a blade): back to you when you beat them. */
    public final List<ItemStack> stash = new ArrayList<>();
    /** What they did, as lang keys with one argument ("key|arg"), newest last (for /noirm rival). */
    public final List<String> deeds = new ArrayList<>();

    /** Somebody you grew up with ({@link OldFriend}): how it was between you ("" = a stranger), their face, and where it stands now. */
    public String bond = "", look = "", phase = "";
    /** The day they go, the day of the last spar, stories told, how you parted, and how often you beat them since. */
    public long leaves, sparred = -1;
    public int told, warmth, beaten;

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("Name", name);
        ListTag c = new ListTag();
        clans.forEach(s -> c.add(StringTag.valueOf(s)));
        t.put("Clans", c);
        t.putString("Path", path);
        t.putFloat("Level", level);
        t.putLong("LastDay", lastDay);
        t.putInt("Wins", wins);
        t.putLong("Trained", trainedDay);
        t.putInt("Losses", losses);
        t.putBoolean("ShowUp", showUp);
        if (!bond.isEmpty()) {
            t.putString("Bond", bond);
            t.putString("Look", look);
            t.putString("Phase", phase);
            t.putLong("Leaves", leaves);
            t.putLong("Sparred", sparred);
            t.putIntArray("Friend", new int[] {told, warmth, beaten});
        }
        if (challenge != null) {
            t.put("Challenge", NbtUtils.writeBlockPos(challenge));
            t.putLong("ChallengeUntil", challengeUntil);
        }
        ListTag st = new ListTag();
        stash.forEach(s -> st.add(s.save(new CompoundTag())));
        t.put("Stash", st);
        ListTag d = new ListTag();
        deeds.forEach(s -> d.add(StringTag.valueOf(s)));
        t.put("Deeds", d);
        return t;
    }

    static Rival load(CompoundTag t) {
        Rival r = new Rival();
        r.name = t.getString("Name");
        t.getList("Clans", Tag.TAG_STRING).forEach(s -> r.clans.add(s.getAsString()));
        r.path = t.getString("Path");
        r.level = t.getFloat("Level");
        r.lastDay = t.getLong("LastDay");
        r.wins = t.getInt("Wins");
        r.trainedDay = t.contains("Trained") ? t.getLong("Trained") : -10;
        r.losses = t.getInt("Losses");
        r.showUp = t.getBoolean("ShowUp");
        r.bond = t.getString("Bond");
        r.look = t.getString("Look");
        r.phase = t.getString("Phase");
        r.leaves = t.getLong("Leaves");
        r.sparred = t.contains("Sparred") ? t.getLong("Sparred") : -1;
        int[] f = t.getIntArray("Friend");
        if (f.length == 3) {
            r.told = f[0];
            r.warmth = f[1];
            r.beaten = f[2];
        }
        if (t.contains("Challenge")) {
            r.challenge = NbtUtils.readBlockPos(t.getCompound("Challenge"));
            r.challengeUntil = t.getLong("ChallengeUntil");
        }
        t.getList("Stash", Tag.TAG_COMPOUND).forEach(s -> r.stash.add(ItemStack.of((CompoundTag) s)));
        t.getList("Deeds", Tag.TAG_STRING).forEach(s -> r.deeds.add(s.getAsString()));
        return r;
    }

    void deed(String key, String arg) {
        deeds.add(key + "|" + arg);
        while (deeds.size() > 8) {
            deeds.remove(0);
        }
    }
}
