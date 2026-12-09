package com.noirm.traits;

import net.minecraft.nbt.CompoundTag;

/**
 * A Hōzuki's body water (v0.35.1, owner): the meter that hydrification spends, like Suigetsu's water
 * bottle. 0..{@link BodyWater#MAX}. Saved in ShinobiData ("BodyWater"), synced in SyncPowers.
 */
public final class BodyWaterData {
    private float water = BodyWater.MAX;

    public float water() {
        return water;
    }

    public void setWater(float value) {
        water = Float.isFinite(value) ? Math.max(0f, Math.min(BodyWater.MAX, value)) : BodyWater.MAX;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putFloat("Water", water);
        return tag;
    }

    public void load(CompoundTag tag) {
        setWater(tag.contains("Water") ? tag.getFloat("Water") : BodyWater.MAX);
    }
}
