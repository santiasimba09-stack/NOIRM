package com.noirm.gear;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What a new character wears: plain clothes from where they grew up ({@code clothes} in {@code data/noirm/living/origins}), and over
 * them what their clan dresses its children in. They are things, not skin: take them off, sell them, lose them. No headband and no
 * vest of rank: those are earned.
 */
public final class StartingClothes {
    private StartingClothes() {}

    /** A clan's own clothes; empty for a clan nobody dresses for. */
    public static List<Item> ofClan(String clan) {
        return switch (clan) {
            case "uchiha" -> List.of(NoirmGear.UCHIHA_TUNIC.get(), NoirmGear.UCHIHA_PANTS.get());
            case "senju" -> List.of(NoirmGear.SENJU_ROBE.get(), NoirmGear.HAKAMA.get());
            case "hyuga" -> List.of(NoirmGear.HYUGA_ROBE.get(), NoirmGear.HYUGA_PANTS.get());
            case "uzumaki" -> List.of(NoirmGear.UZUMAKI_COAT.get());
            case "aburame" -> List.of(NoirmGear.ABURAME_COAT.get(), NoirmGear.ABURAME_GLASSES.get());
            case "nara" -> List.of(NoirmGear.NARA_VEST.get());
            case "akimichi" -> List.of(NoirmGear.AKIMICHI_ARMOR.get());
            case "inuzuka" -> List.of(NoirmGear.INUZUKA_FUR_COAT.get());
            case "yamanaka" -> List.of(NoirmGear.YAMANAKA_WRAP.get());
            case "kaguya" -> List.of(NoirmGear.KAGUYA_ROBE.get(), NoirmGear.KAGUYA_ROBE_HEM.get());
            case "hoshigaki" -> List.of(NoirmGear.HOSHIGAKI_CLOAK.get());
            case "chinoike" -> List.of(NoirmGear.CHINOIKE_ROBE.get(), NoirmGear.HAKAMA.get());
            case "yotsuki" -> List.of(NoirmGear.YOTSUKI_HARNESS.get());
            case "kazekage" -> List.of(NoirmGear.SAND_GOURD.get());
            case "shimura" -> List.of(NoirmGear.ROOT_ROBE.get());
            case "might" -> List.of(NoirmGear.MIGHT_JUMPSUIT.get(), NoirmGear.MIGHT_JUMPSUIT_LEGS.get(), NoirmGear.MIGHT_LEG_WARMERS.get());
            case "yuki" -> List.of(NoirmGear.KIMONO_INDIGO.get(), NoirmGear.KIMONO_INDIGO_HEM.get());
            case "hozuki", "kurogane", "jugo" -> List.of(NoirmGear.HAORI.get(), NoirmGear.HAKAMA.get());
            case "hatake" -> List.of(NoirmGear.CLOTH_MASK.get(), NoirmGear.HIGH_COLLAR_JACKET.get());
            case "sarutobi" -> List.of(NoirmGear.BATTLE_KIMONO.get(), NoirmGear.BATTLE_HAKAMA.get());
            case "kurama" -> List.of(NoirmGear.KIMONO_PLUM.get(), NoirmGear.KIMONO_PLUM_HEM.get());
            case "fuma", "iburi", "kamizuru" -> List.of(NoirmGear.HOODED_CLOAK.get());
            default -> List.of();
        };
    }

    public static List<Item> items(List<String> ids) {
        List<Item> out = new ArrayList<>();
        for (String id : ids) {
            ResourceLocation at = ResourceLocation.tryParse(id);
            Item item = at == null ? null : ForgeRegistries.ITEMS.getValue(at);
            if (item != null && item != Items.AIR) {
                out.add(item);
            }
        }
        return out;
    }

    /** Who wins where both dress the same part: the clan. */
    public static Map<EquipmentSlot, ItemStack> worn(String clan, List<String> plain) {
        Map<EquipmentSlot, ItemStack> out = new EnumMap<>(EquipmentSlot.class);
        for (List<Item> from : List.of(ofClan(clan), items(plain))) {
            for (Item item : from) {
                out.putIfAbsent(LivingEntity.getEquipmentSlotForItem(new ItemStack(item)), new ItemStack(item));
            }
        }
        return out;
    }

    /** Puts them on; what doesn't fit over the clan's goes in the bag, and so does whatever they already wore. */
    public static void dress(ServerPlayer player, String clan, List<String> plain) {
        Map<EquipmentSlot, ItemStack> on = worn(clan, plain);
        on.forEach((slot, stack) -> {
            ItemStack before = player.getItemBySlot(slot);
            if (before.isEmpty()) {
                player.setItemSlot(slot, stack);
            } else {
                give(player, stack);
            }
        });
        for (Item item : items(plain)) {
            if (!on.get(LivingEntity.getEquipmentSlotForItem(new ItemStack(item))).is(item)) {
                give(player, new ItemStack(item));
            }
        }
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.addItem(stack)) {
            player.drop(stack, false);
        }
    }
}
