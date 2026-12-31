package com.noirm.gear;

import com.noirm.creator.PlayerLook;
import com.noirm.wear.WearSlot;
import com.noirm.wear.Wearables;
import com.noirm.wear.Worn;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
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

    /**
     * What somebody starts in: the set they chose in the creator, or else their clan's clothes and under them the plain ones of where they
     * grew up; and the necklace they chose. One thing in a place: the first in the list wears it.
     */
    public static List<ItemStack> outfit(String clan, List<String> plain, PlayerLook look) {
        List<ItemStack> out = new ArrayList<>();
        List<String> chosen = look == null ? List.of() : sets().getOrDefault(look.id(PlayerLook.Slot.OUTFIT), List.of());
        if (chosen.isEmpty()) {
            for (List<Item> from : List.of(ofClan(clan), items(plain))) {
                from.forEach(item -> out.add(new ItemStack(item)));
            }
        } else {
            chosen.forEach(one -> out.add(read(one)));
        }
        if (look != null && look.get(PlayerLook.Slot.NECKLACE) > 0) {
            out.add(read(look.id(PlayerLook.Slot.NECKLACE)));
        }
        out.removeIf(ItemStack::isEmpty);
        return out;
    }

    /** {@link #outfit} without what doesn't fit over something before it: how they look in it. */
    public static List<ItemStack> worn(List<ItemStack> outfit) {
        java.util.Set<WearSlot> taken = java.util.EnumSet.noneOf(WearSlot.class);
        return outfit.stream().filter(s -> Wearables.place(s) != null && taken.add(Wearables.place(s))).toList();
    }

    /** "item#main#second#trim" of this mod, or a whole item id. */
    public static ItemStack read(String one) {
        String[] a = one.split("#", -1);
        ResourceLocation at = ResourceLocation.tryParse(a[0].indexOf(':') < 0 ? "noirm:" + a[0] : a[0]);
        Item item = at == null ? null : ForgeRegistries.ITEMS.getValue(at);
        if (item == null || item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item);
        for (int i = 1; i < a.length && i <= 3; i++) {
            if (!a[i].isEmpty()) {
                stack.getOrCreateTagElement(Worn.TAG).putInt(String.valueOf((char) ('A' + i - 1)), Integer.parseInt(a[i], 16));
            }
        }
        return stack;
    }

    /** The other way round. */
    public static String write(ItemStack stack) {
        StringBuilder out = new StringBuilder(String.valueOf(ForgeRegistries.ITEMS.getKey(stack.getItem())));
        var tag = stack.getTagElement(Worn.TAG);
        for (char c = 'A'; tag != null && c <= 'C'; c++) {
            out.append('#').append(tag.contains(String.valueOf(c)) ? Integer.toHexString(tag.getInt(String.valueOf(c)) & 0xFFFFFF) : "");
        }
        return out.toString();
    }

    private static Map<String, List<String>> sets;

    /** The sets of the creator's clothes page. */
    public static synchronized Map<String, List<String>> sets() {
        if (sets == null) {
            Map<String, List<String>> out = new java.util.LinkedHashMap<>();
            try (var in = new java.io.InputStreamReader(StartingClothes.class.getResourceAsStream("/data/noirm/wear/first_clothes.json"), java.nio.charset.StandardCharsets.UTF_8)) {
                com.google.gson.JsonParser.parseReader(in).getAsJsonObject().getAsJsonObject("sets").entrySet().forEach(e -> {
                    List<String> things = new ArrayList<>();
                    e.getValue().getAsJsonArray().forEach(t -> things.add(t.getAsString()));
                    out.put(e.getKey(), things);
                });
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            sets = out;
        }
        return sets;
    }

    /** Puts them on; what doesn't fit over the first goes in the bag, and so does whatever they already wore. */
    public static void dress(ServerPlayer player, String clan, List<String> plain) {
        PlayerLook look = com.noirm.player.ShinobiCapability.get(player).map(d -> d.creator().hasLook() ? d.creator().look() : null).orElse(null);
        for (ItemStack stack : outfit(clan, plain, look)) {
            Wearables.wear(player, stack);
        }
    }
}
