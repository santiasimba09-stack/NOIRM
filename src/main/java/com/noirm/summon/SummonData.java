package com.noirm.summon;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A player's summons (part of {@code ShinobiData}, server-only: the toad shows its own mood and level over its head):
 * the contracts they signed in blood, their permanent partner from a contract (the toad: like the hound, it has a
 * level, XP, a mood and a name), and where reverse summoning took them from (to go back).
 */
public final class SummonData {
    private final Set<String> contracts = new LinkedHashSet<>();
    /** The partner's contract ("" = no partner yet). */
    public String partnerContract = "";
    public String partnerName = "";
    public int partnerLevel = 1;
    public float partnerXp;
    /** 0..100: 75+ happy, 45+ content, 20+ grumpy, below sulking ({@link Toad#moodName}). */
    public float partnerMood = 60f;
    /** The partner's entity while it's out (null when it's home on its mountain). */
    public UUID partnerEntity;
    /** Knocked out (sent home hurt): no summoning it until this game time. */
    public long partnerHurtUntil;
    public long lastPraise = -100000L;
    public long lastFeed = -100000L;
    /** Reverse summoning: where you were before (to go back), in which dimension ("" = nowhere to go back to). */
    public String returnDimension = "";
    public BlockPos returnPos = BlockPos.ZERO;

    public Set<String> contracts() {
        return Collections.unmodifiableSet(contracts);
    }

    public boolean has(String contract) {
        return contracts.contains(contract);
    }

    public boolean sign(String contract) {
        return contracts.add(contract);
    }

    public void clear() {
        contracts.clear();
        partnerContract = "";
        partnerName = "";
        partnerLevel = 1;
        partnerXp = 0;
        partnerMood = 60f;
        partnerEntity = null;
        partnerHurtUntil = 0;
        lastPraise = -100000L;
        lastFeed = -100000L;
        returnDimension = "";
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        contracts.forEach(c -> list.add(StringTag.valueOf(c)));
        tag.put("Contracts", list);
        tag.putString("Partner", partnerContract);
        tag.putString("Name", partnerName);
        tag.putInt("Level", partnerLevel);
        tag.putFloat("Xp", partnerXp);
        tag.putFloat("Mood", partnerMood);
        if (partnerEntity != null) {
            tag.putUUID("Entity", partnerEntity);
        }
        tag.putLong("HurtUntil", partnerHurtUntil);
        tag.putLong("LastPraise", lastPraise);
        tag.putLong("LastFeed", lastFeed);
        tag.putString("ReturnDim", returnDimension);
        tag.put("ReturnPos", NbtUtils.writeBlockPos(returnPos));
        return tag;
    }

    public void load(CompoundTag tag) {
        clear();
        tag.getList("Contracts", Tag.TAG_STRING).forEach(t -> contracts.add(t.getAsString()));
        partnerContract = tag.getString("Partner");
        partnerName = tag.getString("Name");
        partnerLevel = Math.max(1, tag.getInt("Level"));
        partnerXp = tag.getFloat("Xp");
        partnerMood = tag.contains("Mood") ? tag.getFloat("Mood") : 60f;
        partnerEntity = tag.hasUUID("Entity") ? tag.getUUID("Entity") : null;
        partnerHurtUntil = tag.getLong("HurtUntil");
        lastPraise = tag.contains("LastPraise") ? tag.getLong("LastPraise") : -100000L;
        lastFeed = tag.contains("LastFeed") ? tag.getLong("LastFeed") : -100000L;
        returnDimension = tag.getString("ReturnDim");
        returnPos = NbtUtils.readBlockPos(tag.getCompound("ReturnPos"));
    }
}
