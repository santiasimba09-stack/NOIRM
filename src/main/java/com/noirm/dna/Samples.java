package com.noirm.dna;

import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.config.NoirmConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * A DNA sample's data, on the {@code dna_sample} item's NBT (docs/WAVE_DNA.md):
 * {@code Clan} (a canon clan id), {@code Purity} (0–1, as harvested or purified), {@code Aged} (ticks spent open
 * so far), {@code Since} (game time it was last opened; unset = not seen yet), {@code Sealed} (in a jar or the lab:
 * the clock stops). An open sample spoils after {@code dna.spoilDays} and loses up to {@link #DECAY} of its purity
 * on the way.
 */
public final class Samples {
    public static final long DAY = 24000L;
    /** Share of its purity an open sample has lost by the time it spoils. */
    public static final float DECAY = 0.5f;
    /** Purity by the harvested ninja's class, D to S. */
    public static final float[] RANK_PURITY = {0.35f, 0.5f, 0.65f, 0.8f, 0.95f};
    /** A dropped sample (from a death, not a careful harvest) is this pure. */
    public static final float DROP_SHARE = 0.6f;

    private Samples() {}

    public static ItemStack create(String clan, float purity, long now) {
        ItemStack stack = new ItemStack(DnaRegistry.DNA_SAMPLE.get());
        CompoundTag t = stack.getOrCreateTag();
        t.putString("Clan", clan);
        t.putFloat("Purity", Mth.clamp(purity, 0f, 1f));
        t.putLong("Since", now);
        return stack;
    }

    public static boolean isSample(ItemStack stack) {
        return stack.is(DnaRegistry.DNA_SAMPLE.get());
    }

    public static String clan(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getString("Clan") : "";
    }

    public static String clanName(String clan) {
        return ClanData.canon(clan).map(Clan::name).orElse(clan.isEmpty() ? "?" : clan);
    }

    /** The purity it was taken or purified at, before spoiling. */
    public static float basePurity(ItemStack stack) {
        return stack.hasTag() ? stack.getTag().getFloat("Purity") : 0f;
    }

    public static void setBasePurity(ItemStack stack, float purity) {
        stack.getOrCreateTag().putFloat("Purity", Mth.clamp(purity, 0f, 1f));
    }

    public static boolean sealed(ItemStack stack) {
        return stack.hasTag() && stack.getTag().getBoolean("Sealed");
    }

    /** Ticks this sample has spent open, up to {@code now}. */
    public static long exposure(ItemStack stack, long now) {
        if (!stack.hasTag()) {
            return 0L;
        }
        CompoundTag t = stack.getTag();
        long aged = t.getLong("Aged");
        if (t.getBoolean("Sealed") || !t.contains("Since")) {
            return aged;
        }
        return aged + Math.max(0L, now - t.getLong("Since"));
    }

    public static long spoilTicks() {
        return Math.max(1L, Math.round(NoirmConfig.DNA_SPOIL_DAYS.get() * DAY));
    }

    public static boolean spoiled(ItemStack stack, long now) {
        return exposure(stack, now) >= spoilTicks();
    }

    /** The purity it has now (0 once spoiled). */
    public static float purity(ItemStack stack, long now) {
        long exposure = exposure(stack, now);
        if (exposure >= spoilTicks()) {
            return 0f;
        }
        return basePurity(stack) * (1f - DECAY * exposure / (float) spoilTicks());
    }

    /** Fraction of its life left while open (1 fresh, 0 spoiled). */
    public static float freshness(ItemStack stack, long now) {
        return 1f - Mth.clamp(exposure(stack, now) / (float) spoilTicks(), 0f, 1f);
    }

    /** Stops its clock (a jar, the lab). */
    public static void seal(ItemStack stack, long now) {
        CompoundTag t = stack.getOrCreateTag();
        if (t.getBoolean("Sealed")) {
            return;
        }
        t.putLong("Aged", exposure(stack, now));
        t.putBoolean("Sealed", true);
    }

    /** Starts its clock again. */
    public static void unseal(ItemStack stack, long now) {
        CompoundTag t = stack.getOrCreateTag();
        t.putBoolean("Sealed", false);
        t.putLong("Since", now);
    }

    /** A sample from a loot chest or a shop has no clock yet: it starts when someone first holds it. */
    public static void startClock(ItemStack stack, long now) {
        CompoundTag t = stack.getOrCreateTag();
        if (!t.contains("Since")) {
            t.putLong("Since", now);
        }
    }

    /** Ages a sample by {@code ticks} open (tests). */
    public static void age(ItemStack stack, long ticks) {
        CompoundTag t = stack.getOrCreateTag();
        t.putLong("Aged", t.getLong("Aged") + ticks);
    }
}
