package com.noirm.client.wear;

import com.noirm.wear.WearSlot;
import com.noirm.wear.Worn;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What somebody wears, as this client knows it: bottom first. */
public final class WornBy {
    private static final Map<UUID, List<Worn>> TRIED = new HashMap<>();

    private static final Map<UUID, Map<WearSlot, ItemStack>> CARRIED = new HashMap<>();

    private WornBy() {}

    /** The weapons that hang on somebody's back and hips. */
    public static Map<WearSlot, ItemStack> carried(LivingEntity entity) {
        return CARRIED.getOrDefault(entity.getUUID(), Map.of());
    }

    public static void carry(LivingEntity entity, Map<WearSlot, ItemStack> weapons) {
        CARRIED.put(entity.getUUID(), weapons);
    }

    public static List<Worn> of(LivingEntity entity) {
        return TRIED.getOrDefault(entity.getUUID(), List.of());
    }

    /** Dresses somebody on this screen only (the mirror, the creator). */
    public static void show(LivingEntity entity, List<Worn> clothes) {
        TRIED.put(entity.getUUID(), clothes.stream().sorted(java.util.Comparator.comparing(w -> w.garment().slot())).toList());
    }
}
