package com.noirm.mixin;

import com.noirm.wear.WardrobeSlots;
import com.noirm.wear.WearSlot;
import com.noirm.wear.Wearables;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The player's own inventory gets the clothes places ({@link WardrobeSlots}) after Minecraft's 46 slots; shift-click dresses you. */
@Mixin(InventoryMenu.class)
public abstract class InventoryMenuMixin extends AbstractContainerMenu {
    protected InventoryMenuMixin(MenuType<?> type, int id) {
        super(type, id);
    }

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void noirm$wardrobe(Inventory inventory, boolean active, Player player, CallbackInfo info) {
        WardrobeSlots.Rack rack = new WardrobeSlots.Rack(player);
        for (WearSlot slot : WearSlot.OURS) {
            addSlot(new WardrobeSlots.Place(rack, slot));
        }
    }

    @Inject(method = {"quickMoveStack(Lnet/minecraft/world/entity/player/Player;I)Lnet/minecraft/world/item/ItemStack;",
            "m_7648_(Lnet/minecraft/world/entity/player/Player;I)Lnet/minecraft/world/item/ItemStack;"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void noirm$dress(Player player, int index, CallbackInfoReturnable<ItemStack> result) {
        if (index < 9 || index >= 45) {
            return;
        }
        Slot from = slots.get(index);
        WearSlot place = Wearables.place(from.getItem());
        if (place == null || place.index() < 0 || place.kind == WearSlot.Kind.CARRIED) {
            return;
        }
        Slot to = slots.get(WardrobeSlots.FIRST + place.index());
        if (to instanceof WardrobeSlots.Place && !to.hasItem()) {
            ItemStack stack = from.getItem();
            to.set(stack.split(1));
            from.setChanged();
            result.setReturnValue(ItemStack.EMPTY);
        }
    }
}
