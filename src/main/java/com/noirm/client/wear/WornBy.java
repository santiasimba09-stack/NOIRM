package com.noirm.client.wear;

import com.noirm.wear.Wardrobe;
import com.noirm.wear.WardrobeData;
import com.noirm.wear.WearSlot;
import com.noirm.wear.Wearables;
import com.noirm.wear.Worn;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What somebody wears, as this client draws it: worked out from their armour slots and clothes places, and kept until one of them changes. */
public final class WornBy {
    private static final Map<LivingEntity, Seen> SEEN = com.noirm.data.BodyMaps.weak();

    /** What hung out of its owner's hotbar when a shadow clone was made. */
    private static final Map<LivingEntity, Map<WearSlot, ItemStack>> HUNG = com.noirm.data.BodyMaps.weak();

    private record Seen(ItemStack[] armour, int[] tags, int revision, List<Worn> clothes, Map<WearSlot, ItemStack> carried, Set<String> hides) {}

    private WornBy() {}

    /** Its garments, bottom first. */
    public static List<Worn> of(LivingEntity entity) {
        return seen(entity).clothes;
    }

    /** The weapons that hang on somebody's back and hips. */
    public static Map<WearSlot, ItemStack> carried(LivingEntity entity) {
        return seen(entity).carried;
    }

    /** Whose picture is being drawn without their weapons, if anybody's. */
    public static LivingEntity unarmed;

    /** The weapons that hang there out of the hotbar ({@link com.noirm.wear.Carry#hang}), or a resting ninja's own. */
    public static Map<WearSlot, ItemStack> hung(LivingEntity entity) {
        if (entity == unarmed) {
            return Map.of();
        }
        if (entity instanceof Player player) {
            WardrobeData data = Wearables.of(player);
            return data == null ? Map.of() : data.hung();
        }
        seen(entity);
        Map<WearSlot, ItemStack> others = HUNG.getOrDefault(entity, Map.of());
        ItemStack held = entity.getMainHandItem();
        WearSlot at = com.noirm.wear.Carry.place(held);
        if (at == null || others.containsKey(at)) {
            return others;
        }
        if (others.isEmpty()) {
            return Map.of(at, held);
        }
        Map<WearSlot, ItemStack> all = new EnumMap<>(others);
        all.put(at, held);
        return all;
    }

    /** Where this weapon hangs, or null if nowhere. */
    public static WearSlot hangs(LivingEntity entity, ItemStack weapon) {
        for (Map<WearSlot, ItemStack> place : List.of(hung(entity), carried(entity))) {
            for (Map.Entry<WearSlot, ItemStack> e : place.entrySet()) {
                if (ItemStack.isSameItem(e.getValue(), weapon)) {
                    return e.getKey();
                }
            }
        }
        return com.noirm.wear.Carry.place(weapon);
    }

    /** Is this part of the body covered whole ("feet", "hands", "hair", "crown", "face")? */
    public static boolean hides(LivingEntity entity, String what) {
        return seen(entity).hides.contains(what);
    }

    private static Seen seen(LivingEntity entity) {
        com.noirm.client.Likeness.Copy copy = com.noirm.client.Likeness.of(entity);
        if (copy != null) { // a shadow clone wears what its owner wore when it was made
            Seen same = SEEN.get(entity);
            if (same == null) {
                SEEN.put(entity, same = seen(copy.owner()));
                HUNG.put(entity, Map.copyOf(hung(copy.owner())));
            }
            return same;
        }
        WardrobeData data = entity instanceof Player player ? Wearables.of(player) : null;
        int revision = data != null ? data.revision() : entity instanceof com.noirm.wear.Folk.Dressed folk ? folk.clothes().hashCode() : 0;
        Seen seen = SEEN.get(entity);
        if (seen != null && seen.revision == revision) {
            boolean same = true;
            for (int i = 0; i < 4 && same; i++) {
                ItemStack now = entity.getItemBySlot(Wearables.ARMOUR[i]);
                same = now == seen.armour[i] && tag(now) == seen.tags[i];
            }
            if (same) {
                return seen;
            }
        }
        seen = look(entity, data, revision);
        SEEN.put(entity, seen);
        return seen;
    }

    private static int tag(ItemStack stack) {
        return stack.isEmpty() || !stack.hasTag() ? 0 : System.identityHashCode(stack.getTag()) * 31 + stack.getTag().size();
    }

    private static Seen look(LivingEntity entity, WardrobeData data, int revision) {
        ItemStack[] armour = new ItemStack[4];
        int[] tags = new int[4];
        List<Worn> clothes = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            armour[i] = entity.getItemBySlot(Wearables.ARMOUR[i]);
            tags[i] = tag(armour[i]);
            if (data == null || !data.hidden(Wearables.armour(Wearables.ARMOUR[i]))) {
                add(clothes, armour[i]);
                if (Wearables.ARMOUR[i] == net.minecraft.world.entity.EquipmentSlot.CHEST) {
                    add(clothes, com.noirm.gear.Drapes.sewnCape(armour[i]));
                }
            }
        }
        Map<WearSlot, ItemStack> carried = Map.of();
        if (data != null) {
            for (WearSlot slot : WearSlot.OURS) {
                ItemStack stack = data.get(slot);
                if (stack.isEmpty() || data.hidden(slot)) {
                    continue;
                }
                if (com.noirm.wear.Carry.way(stack) != null) {
                    if (carried.isEmpty()) {
                        carried = new EnumMap<>(WearSlot.class);
                    }
                    carried.put(slot, stack);
                } else {
                    add(clothes, stack);
                }
            }
        }
        if (entity instanceof com.noirm.wear.Folk.Dressed folk) { // a village's clothes, a ninja's gloves and pouch: where nothing else is worn
            Set<WearSlot> taken = java.util.EnumSet.noneOf(WearSlot.class);
            clothes.forEach(w -> taken.add(w.garment().slot()));
            for (Worn one : com.noirm.wear.Folk.read(folk.clothes())) {
                if (!taken.contains(one.garment().slot())) {
                    clothes.add(one);
                }
            }
        }
        clothes.sort(Comparator.comparing(w -> w.garment().slot())); // stable: what is worn in the same place keeps its order
        Set<String> hides = new HashSet<>();
        clothes.forEach(w -> hides.addAll(w.garment().hides()));
        return new Seen(armour, tags, revision, List.copyOf(clothes), carried, hides);
    }

    private static void add(List<Worn> out, ItemStack stack) {
        Wardrobe.Look look = Wearables.look(stack);
        if (look == null) {
            return;
        }
        for (int i = 0; i < look.garments().size(); i++) { // the colours an item was given are for its first garment
            Worn one = com.noirm.client.wear.SpecialLooks.of(stack, look.garments().get(i));
            if (one != null) {
                out.add(i == 0 ? one.with(stack) : one);
            }
        }
    }

    /** The server says what a player wears. */
    public static void receive(int id, CompoundTag wear) {
        if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(id) instanceof Player player) {
            WardrobeData data = Wearables.of(player);
            if (data != null) {
                data.load(wear);
            }
        }
    }

    /** Dresses somebody on this screen only (a picture in the creator, a developer's line-up). */
    public static void show(LivingEntity entity, List<Worn> clothes, Map<WearSlot, ItemStack> carried) {
        Set<String> hides = new HashSet<>();
        clothes.forEach(w -> hides.addAll(w.garment().hides()));
        ItemStack[] armour = new ItemStack[4];
        int[] tags = new int[4];
        for (int i = 0; i < 4; i++) {
            armour[i] = entity.getItemBySlot(Wearables.ARMOUR[i]);
            tags[i] = tag(armour[i]);
        }
        WardrobeData data = entity instanceof Player player ? Wearables.of(player) : null;
        SEEN.put(entity, new Seen(armour, tags, data == null ? 0 : data.revision(), clothes.stream().sorted(Comparator.comparing(w -> w.garment().slot())).toList(), carried, hides));
    }

    /** Dresses somebody on this screen only in these things, bottom ones first or not: each goes where it belongs. */
    public static void dress(LivingEntity entity, List<ItemStack> things) {
        List<Worn> clothes = new ArrayList<>();
        things.forEach(thing -> add(clothes, thing));
        show(entity, clothes, Map.of());
    }

    /** For one picture: dressed as they are, but with this thing in its place. {@link #forget} afterwards. */
    public static void tryOn(Player player, ItemStack stack) {
        com.noirm.wear.WearSlot at = Wearables.place(stack);
        Seen now = seen(player);
        List<Worn> clothes = new ArrayList<>(now.clothes);
        List<Worn> old = new ArrayList<>(), put = new ArrayList<>();
        add(old, Wearables.worn(player, at));
        add(put, stack);
        old.forEach(o -> clothes.removeIf(c -> c.garment() == o.garment()));
        clothes.addAll(put);
        show(player, clothes, now.carried);
    }

    public static void forget(LivingEntity entity) {
        SEEN.remove(entity);
        HUNG.remove(entity);
    }

    public static void clear() {
        SEEN.clear();
        HUNG.clear();
    }
}
