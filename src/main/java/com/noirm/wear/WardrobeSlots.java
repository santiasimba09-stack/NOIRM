package com.noirm.wear;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The clothes places as slots of the player's own inventory ({@code mixin/InventoryMenuMixin} adds them after Minecraft's 46). */
public final class WardrobeSlots {
    /** Minecraft's own slots come first; ours start here. */
    public static final int FIRST = 46;
    /** The panel stands left of the inventory window: three columns (on the skin, on top, carried). */
    public static final int LEFT = -72, TOP = 22, STEP = 20;
    private static final List<List<WearSlot>> COLUMNS = List.of(
            List.of(WearSlot.UNDER, WearSlot.TOP, WearSlot.HANDS, WearSlot.BOTTOM, WearSlot.LEGS, WearSlot.FEET),
            List.of(WearSlot.FOREHEAD, WearSlot.FACE, WearSlot.NECK, WearSlot.CLOAK, WearSlot.BELT),
            List.of(WearSlot.BACK, WearSlot.LEFT_HIP, WearSlot.RIGHT_HIP, WearSlot.POUCH, WearSlot.WEIGHTS));
    /** This computer's inventory shows the panel now (only ever false on a client). */
    public static boolean shown = true;

    private WardrobeSlots() {}

    public static int x(WearSlot slot) {
        for (int c = 0; c < COLUMNS.size(); c++) {
            if (COLUMNS.get(c).contains(slot)) {
                return LEFT + 5 + c * (STEP + 1);
            }
        }
        return 0;
    }

    public static int y(WearSlot slot) {
        for (List<WearSlot> column : COLUMNS) {
            if (column.contains(slot)) {
                return TOP + column.indexOf(slot) * STEP;
            }
        }
        return 0;
    }

    /** The player's wardrobe as a container; it is looked up each time, since a player's data is attached after their inventory is made. */
    public static final class Rack implements Container {
        private final Player player;

        public Rack(Player player) {
            this.player = player;
        }

        private WardrobeData data() {
            return Wearables.of(player);
        }

        @Override
        public int getContainerSize() {
            return WearSlot.OURS.size();
        }

        @Override
        public boolean isEmpty() {
            WardrobeData data = data();
            return data == null || data.isEmpty();
        }

        @Override
        public ItemStack getItem(int i) {
            WardrobeData data = data();
            return data == null ? ItemStack.EMPTY : data.get(WearSlot.OURS.get(i));
        }

        @Override
        public ItemStack removeItem(int i, int count) {
            return count <= 0 ? ItemStack.EMPTY : removeItemNoUpdate(i);
        }

        @Override
        public ItemStack removeItemNoUpdate(int i) {
            ItemStack was = getItem(i);
            if (!was.isEmpty()) {
                setItem(i, ItemStack.EMPTY);
            }
            return was;
        }

        @Override
        public void setItem(int i, ItemStack stack) {
            WardrobeData data = data();
            if (data != null && !(stack.isEmpty() && data.get(WearSlot.OURS.get(i)).isEmpty())) {
                data.set(WearSlot.OURS.get(i), stack);
            }
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public void setChanged() {}

        @Override
        public boolean stillValid(Player who) {
            return true;
        }

        /** Death and /clear empty the pack; clothes stay on. */
        @Override
        public void clearContent() {}
    }

    /** One place to wear something. */
    public static final class Place extends Slot {
        public final WearSlot slot;

        public Place(Rack rack, WearSlot slot) {
            super(rack, slot.index(), WardrobeSlots.x(slot), WardrobeSlots.y(slot));
            this.slot = slot;
            setBackground(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS, com.noirm.Noirm.id("item/wear/slot_" + slot.key()));
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return Wearables.fits(stack, slot);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean isActive() {
            return shown;
        }
    }
}
