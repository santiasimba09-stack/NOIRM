package com.noirm.dna;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The gene lab's store (docs/WAVE_DNA.md): up to {@link #SLOTS} samples (or cells), sealed while inside (nothing
 * spoils), slowly purified: +{@link #PURIFY_PER_DAY} purity an in-game day, up to {@link #PURIFY_CAP}. Purifying is
 * worked out when the store is looked at, from the game time each sample went in. The running procedure lives in
 * {@link LabProcedure}.
 */
public class GeneLabBlockEntity extends BlockEntity {
    public static final int SLOTS = 6;
    public static final float PURIFY_PER_DAY = 0.1f;
    public static final float PURIFY_CAP = 0.95f;

    private final List<ItemStack> samples = new ArrayList<>();

    public GeneLabBlockEntity(BlockPos pos, BlockState state) {
        super(DnaRegistry.GENE_LAB_ENTITY.get(), pos, state);
    }

    public List<ItemStack> samples() {
        refresh();
        return Collections.unmodifiableList(samples);
    }

    public boolean full() {
        return samples.size() >= SLOTS;
    }

    /** Takes {@code stack} in (one item). Returns whether there was room. */
    public boolean store(ItemStack stack) {
        if (full() || level == null) {
            return false;
        }
        ItemStack copy = stack.copyWithCount(1);
        long now = level.getGameTime();
        if (Samples.isSample(copy)) {
            Samples.startClock(copy, now);
            Samples.seal(copy, now);
        }
        copy.getOrCreateTag().putLong("LabSince", now);
        samples.add(copy);
        setChanged();
        return true;
    }

    /** Takes the last one out (open again, so its clock runs). Empty if none. */
    public ItemStack takeLast() {
        refresh();
        if (samples.isEmpty() || level == null) {
            return ItemStack.EMPTY;
        }
        ItemStack out = samples.remove(samples.size() - 1);
        out.getOrCreateTag().remove("LabSince");
        if (Samples.isSample(out)) {
            Samples.unseal(out, level.getGameTime());
        }
        setChanged();
        return out;
    }

    /** Purifies every stored sample up to now. */
    public void refresh() {
        if (level == null) {
            return;
        }
        long now = level.getGameTime();
        boolean changed = false;
        for (ItemStack stack : samples) {
            CompoundTag t = stack.getOrCreateTag();
            long since = t.getLong("LabSince");
            if (Samples.isSample(stack) && now > since) {
                float purity = Samples.basePurity(stack);
                if (purity < PURIFY_CAP) {
                    Samples.setBasePurity(stack, Math.min(PURIFY_CAP, purity + PURIFY_PER_DAY * (now - since) / (float) Samples.DAY));
                }
                t.putLong("LabSince", now);
                changed = true;
            }
        }
        if (changed) {
            setChanged();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ListTag list = new ListTag();
        samples.forEach(s -> list.add(s.save(new CompoundTag())));
        tag.put("Samples", list);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        samples.clear();
        tag.getList("Samples", Tag.TAG_COMPOUND).forEach(t -> {
            ItemStack stack = ItemStack.of((CompoundTag) t);
            if (!stack.isEmpty()) {
                samples.add(stack);
            }
        });
    }

    /** Everything inside, for dropping when the lab is broken. */
    public List<ItemStack> drain() {
        List<ItemStack> out = new ArrayList<>();
        while (!samples.isEmpty()) {
            out.add(takeLast());
        }
        return out;
    }
}
