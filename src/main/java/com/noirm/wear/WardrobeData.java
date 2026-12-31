package com.noirm.wear;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** What a player wears in the places Minecraft doesn't have ({@link WearSlot#OURS}), and which worn things are not shown. Kept through death. */
public final class WardrobeData {
    private final NonNullList<ItemStack> worn = NonNullList.withSize(WearSlot.OURS.size(), ItemStack.EMPTY);
    private int hidden;
    /** Goes up with every change, so whoever draws or counts it knows to look again. */
    private int revision;

    public ItemStack get(WearSlot slot) {
        return slot.index() < 0 ? ItemStack.EMPTY : worn.get(slot.index());
    }

    public void set(WearSlot slot, ItemStack stack) {
        worn.set(slot.index(), stack);
        revision++;
    }

    /** Is this place's thing worn but not shown? (Any place, armour too.) */
    public boolean hidden(WearSlot slot) {
        return (hidden >> slot.ordinal() & 1) != 0;
    }

    public void setHidden(WearSlot slot, boolean hide) {
        hidden = hide ? hidden | 1 << slot.ordinal() : hidden & ~(1 << slot.ordinal());
        revision++;
    }

    /** Something about a worn thing changed (its sleeves, its colours). */
    public void touch() {
        revision++;
    }

    public int revision() {
        return revision;
    }

    public boolean isEmpty() {
        return worn.stream().allMatch(ItemStack::isEmpty);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (WearSlot slot : WearSlot.OURS) {
            if (!get(slot).isEmpty()) {
                CompoundTag one = get(slot).save(new CompoundTag());
                one.putString("Place", slot.key());
                list.add(one);
            }
        }
        tag.put("Worn", list);
        tag.putInt("Hidden", hidden);
        return tag;
    }

    public void load(CompoundTag tag) {
        for (int i = 0; i < worn.size(); i++) {
            worn.set(i, ItemStack.EMPTY);
        }
        ListTag list = tag.getList("Worn", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag one = list.getCompound(i);
            for (WearSlot slot : WearSlot.OURS) {
                if (slot.key().equals(one.getString("Place"))) {
                    worn.set(slot.index(), ItemStack.of(one));
                }
            }
        }
        hidden = tag.getInt("Hidden");
        revision++;
    }
}
