package com.noirm.clan;

import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.Optional;

/**
 * What a canon clan hands a member once, after the character is made (clan revision, docs/CLANS.md): the house they
 * were born into (the Hyūga main or branch house, {@code "houses"} in the clan file) and the family heirlooms
 * ({@code "start_items"}). Old saves get both at their next login. Called from {@code traits.PerkEvents}.
 */
public final class ClanHouses {
    /** Persisted player tag: the clan whose heirlooms were already handed over. */
    public static final String KIT_TAG = "noirm_clan_kit";

    private ClanHouses() {}

    /** Rolls the house and hands the heirlooms if that hasn't happened yet. Returns whether anything changed. */
    public static boolean ensure(Player player, ShinobiData data, Clan clan) {
        boolean changed = false;
        ClanIdentity identity = data.identity();
        if (!clan.info().houses().isEmpty() && identity.house().isEmpty()) {
            String house = roll(clan, player.getRandom());
            if (house != null) {
                identity.setHouse(house, clan.info().houses().get(house).perks());
                player.sendSystemMessage(Component.translatable("message.noirm.clan.house." + clan.id() + "." + house)
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
                changed = true;
            }
        } else if (!identity.house().isEmpty()) {
            Clan.House house = clan.info().houses().get(identity.house());
            if (house != null && !house.perks().equals(identity.housePerks())) {
                identity.setHouse(identity.house(), house.perks()); // the clan file was tuned since
                changed = true;
            }
        }
        if (!clan.info().startItems().isEmpty()) {
            CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
            if (!clan.id().equals(persisted.getString(KIT_TAG))) {
                for (ResourceLocation id : clan.info().startItems()) {
                    Item item = ForgeRegistries.ITEMS.getValue(id);
                    if (item != null && item != net.minecraft.world.item.Items.AIR) {
                        ItemStack stack = new ItemStack(item);
                        if (!player.getInventory().add(stack)) {
                            player.drop(stack, false);
                        }
                    }
                }
                persisted.putString(KIT_TAG, clan.id());
                player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
                player.sendSystemMessage(Component.translatable("message.noirm.clan.heirloom", clan.name()).withStyle(ChatFormatting.GOLD));
                changed = true;
            }
        }
        if (changed) {
            data.markDirty();
            data.markPowersDirty();
        }
        return changed;
    }

    /** A house by the houses' chances (null if the clan has none). */
    public static String roll(Clan clan, RandomSource random) {
        Map<String, Clan.House> houses = clan.info().houses();
        float total = 0f;
        for (Clan.House h : houses.values()) {
            total += Math.max(0f, h.chance());
        }
        if (houses.isEmpty() || total <= 0f) {
            return null;
        }
        float pick = random.nextFloat() * total;
        String last = null;
        for (Map.Entry<String, Clan.House> e : new java.util.TreeMap<>(houses).entrySet()) {
            last = e.getKey();
            pick -= Math.max(0f, e.getValue().chance());
            if (pick < 0f) {
                return e.getKey();
            }
        }
        return last;
    }

    /** The canon clan a player belongs to, if any. */
    public static Optional<Clan> canonClan(ShinobiData data) {
        return data.identity().isCanon() ? ClanData.canon(data.identity().clanId()) : Optional.empty();
    }
}
