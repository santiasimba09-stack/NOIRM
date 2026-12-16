package com.noirm.dojutsu.kamui;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the Kamui dimension holds, saved with the world (on the overworld's data): which region belongs to which
 * Kamui (one per first owner, see {@link com.noirm.dojutsu.EyeData#kamuiOrigin()}), what each one stores, who is
 * held inside, and where each Kamui user went in from.
 */
public final class KamuiData extends SavedData {
    private static final String NAME = "noirm_kamui";
    /** Items one Kamui can keep (Obito's store of giant shuriken and kunai, ch. 598, 628). */
    public static final int STORAGE_SLOTS = 27;

    /** Someone the Kamui took and holds. */
    public record Captive(UUID entity, UUID origin, ResourceKey<Level> fromDim, Vec3 from, long takenAt, boolean player, String name) {
        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putUUID("Entity", entity);
            t.putUUID("Origin", origin);
            t.putString("Dim", fromDim.location().toString());
            t.putDouble("X", from.x);
            t.putDouble("Y", from.y);
            t.putDouble("Z", from.z);
            t.putLong("At", takenAt);
            t.putBoolean("Player", player);
            t.putString("Name", name);
            return t;
        }

        static Captive load(CompoundTag t) {
            ResourceLocation dim = ResourceLocation.tryParse(t.getString("Dim"));
            return new Captive(t.getUUID("Entity"), t.getUUID("Origin"),
                    ResourceKey.create(Registries.DIMENSION, dim == null ? Level.OVERWORLD.location() : dim),
                    new Vec3(t.getDouble("X"), t.getDouble("Y"), t.getDouble("Z")), t.getLong("At"), t.getBoolean("Player"), t.getString("Name"));
        }
    }

    /** Where a Kamui user stepped in from (they come out relative to it). */
    public record Entry(ResourceKey<Level> dim, Vec3 at, Vec3 arrival) {
        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Dim", dim.location().toString());
            t.putDouble("X", at.x);
            t.putDouble("Y", at.y);
            t.putDouble("Z", at.z);
            t.putDouble("AX", arrival.x);
            t.putDouble("AY", arrival.y);
            t.putDouble("AZ", arrival.z);
            return t;
        }

        static Entry load(CompoundTag t) {
            ResourceLocation dim = ResourceLocation.tryParse(t.getString("Dim"));
            return new Entry(ResourceKey.create(Registries.DIMENSION, dim == null ? Level.OVERWORLD.location() : dim),
                    new Vec3(t.getDouble("X"), t.getDouble("Y"), t.getDouble("Z")), new Vec3(t.getDouble("AX"), t.getDouble("AY"), t.getDouble("AZ")));
        }
    }

    private final Map<UUID, Integer> slots = new HashMap<>();
    private final Map<UUID, SimpleContainer> storage = new HashMap<>();
    private final Map<UUID, Captive> captives = new LinkedHashMap<>();
    private final Map<UUID, Entry> entries = new HashMap<>();
    /** Regions whose arrival platform has been built. */
    private final java.util.Set<Integer> built = new java.util.HashSet<>();

    public static KamuiData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(KamuiData::load, KamuiData::new, NAME);
    }

    /** The region slot of one Kamui (handed out in order the first time it opens). */
    public int slot(UUID origin) {
        Integer slot = slots.get(origin);
        if (slot == null) {
            slot = slots.size();
            slots.put(origin, slot);
            setDirty();
        }
        return slot;
    }

    /** Which Kamui a region slot belongs to (null if none). */
    public UUID originOfSlot(int slot) {
        for (Map.Entry<UUID, Integer> e : slots.entrySet()) {
            if (e.getValue() == slot) {
                return e.getKey();
            }
        }
        return null;
    }

    public boolean isBuilt(int slot) {
        return built.contains(slot);
    }

    public void markBuilt(int slot) {
        built.add(slot);
        setDirty();
    }

    /** The Kamui's store of things (made on first use). Changes mark the world for saving. */
    public SimpleContainer storage(UUID origin) {
        return storage.computeIfAbsent(origin, o -> {
            SimpleContainer c = new SimpleContainer(STORAGE_SLOTS);
            c.addListener(x -> setDirty());
            return c;
        });
    }

    /** Puts {@code stack} in the store; returns what didn't fit. */
    public ItemStack store(UUID origin, ItemStack stack) {
        ItemStack left = storage(origin).addItem(stack);
        setDirty();
        return left;
    }

    public void capture(Captive captive) {
        captives.put(captive.entity(), captive);
        setDirty();
    }

    public Captive captive(UUID entity) {
        return captives.get(entity);
    }

    public Captive free(UUID entity) {
        Captive c = captives.remove(entity);
        if (c != null) {
            setDirty();
        }
        return c;
    }

    public List<Captive> captivesOf(UUID origin) {
        List<Captive> list = new ArrayList<>();
        for (Captive c : captives.values()) {
            if (c.origin().equals(origin)) {
                list.add(c);
            }
        }
        return list;
    }

    public List<Captive> allCaptives() {
        return new ArrayList<>(captives.values());
    }

    public void enter(UUID user, Entry entry) {
        entries.put(user, entry);
        setDirty();
    }

    public Entry entry(UUID user) {
        return entries.get(user);
    }

    public Entry leave(UUID user) {
        Entry e = entries.remove(user);
        if (e != null) {
            setDirty();
        }
        return e;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag slotList = new ListTag();
        slots.forEach((origin, slot) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID("Origin", origin);
            t.putInt("Slot", slot);
            t.putBoolean("Built", built.contains(slot));
            SimpleContainer c = storage.get(origin);
            if (c != null) {
                NonNullList<ItemStack> items = NonNullList.withSize(c.getContainerSize(), ItemStack.EMPTY);
                for (int i = 0; i < c.getContainerSize(); i++) {
                    items.set(i, c.getItem(i));
                }
                t.put("Storage", ContainerHelper.saveAllItems(new CompoundTag(), items));
            }
            slotList.add(t);
        });
        tag.put("Kamui", slotList);
        ListTag caps = new ListTag();
        captives.values().forEach(c -> caps.add(c.save()));
        tag.put("Captives", caps);
        ListTag ents = new ListTag();
        entries.forEach((user, e) -> {
            CompoundTag t = e.save();
            t.putUUID("User", user);
            ents.add(t);
        });
        tag.put("Entries", ents);
        return tag;
    }

    private static KamuiData load(CompoundTag tag) {
        KamuiData data = new KamuiData();
        for (Tag raw : tag.getList("Kamui", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) raw;
            UUID origin = t.getUUID("Origin");
            int slot = t.getInt("Slot");
            data.slots.put(origin, slot);
            if (t.getBoolean("Built")) {
                data.built.add(slot);
            }
            if (t.contains("Storage")) {
                NonNullList<ItemStack> items = NonNullList.withSize(STORAGE_SLOTS, ItemStack.EMPTY);
                ContainerHelper.loadAllItems(t.getCompound("Storage"), items);
                SimpleContainer c = data.storage(origin);
                for (int i = 0; i < items.size(); i++) {
                    c.setItem(i, items.get(i));
                }
            }
        }
        for (Tag raw : tag.getList("Captives", Tag.TAG_COMPOUND)) {
            Captive c = Captive.load((CompoundTag) raw);
            data.captives.put(c.entity(), c);
        }
        for (Tag raw : tag.getList("Entries", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) raw;
            data.entries.put(t.getUUID("User"), Entry.load(t));
        }
        return data;
    }

    /** Unused by the loader: the arrival block of a slot (kept here so both sides agree). */
    static BlockPos arrivalBlock(int slot) {
        return new BlockPos(slot * KamuiSpace.REGION_SPACING, KamuiSpace.ARRIVAL_Y, 0);
    }
}
