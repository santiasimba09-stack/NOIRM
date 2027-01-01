package com.noirm.living.history;

import com.noirm.Noirm;
import com.noirm.living.LivingData;
import com.noirm.living.Lineage;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The last of a nearly extinct clan (docs/WAVE_UNIQUE.md): more training XP, hunters who want your blood, villagers who
 * remember your clan, and relics in ruins ({@link Ruins}). The Bloodline Purge's heat for kekkei genkai users is here
 * too (both are "your blood" in the heat list).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class LastOfClan {
    public static final String TAG = "noirm_last_of_clan";
    private static final long TALK_COOLDOWN = 1200L;

    private LastOfClan() {}

    /** The nearly extinct clan the player carries, or "". */
    public static String extinctClan(Player player) {
        if (player.getServer() == null) {
            return "";
        }
        WorldHistory h = WorldHistory.get(player.getServer());
        if (!h.rolled) {
            return "";
        }
        for (String clan : Lineage.clans(player)) {
            if (h.powerOf(clan) == ClanPower.NEARLY_EXTINCT) {
                return clan;
            }
        }
        return "";
    }

    public static boolean isLast(Player player) {
        return !extinctClan(player).isEmpty();
    }

    public static float xpMultiplier(Player player) {
        return isLast(player) ? 1f + LivingData.num("last_of_clan.xp_bonus", 0.2f) : 1f;
    }

    /** Heat from your blood: the last of a clan, and a kekkei genkai while the purge is on. */
    public static float heat(Player player) {
        if (player.getServer() == null) {
            return 0f;
        }
        float heat = isLast(player) ? LivingData.num("last_of_clan.heat", 12f) : 0f;
        if (WorldHistory.get(player.getServer()).purgeActive() && Lineage.hasKekkeiGenkai(player)) {
            heat += LivingData.num("purge.heat", 15f);
        }
        return heat;
    }

    /** Tells the player their story once per clan (creation, or the first time the roll makes them the last). */
    public static boolean tellStory(ServerPlayer player) {
        String clan = extinctClan(player);
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (clan.isEmpty() || persisted.getString(TAG).equals(clan)) {
            return false;
        }
        persisted.putString(TAG, clan);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        Component name = Component.literal(Lineage.clanName(player.server, clan));
        WorldNews.tell(player, NewsTier.REGIONAL, "living.news.last_of_clan", name);
        player.sendSystemMessage(Component.translatable("living.last_of_clan.story", name).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        return true;
    }

    /** Villagers who see one of a clan they thought gone say so. */
    @SubscribeEvent
    public static void villagerRemembers(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide() || !(event.getTarget() instanceof AbstractVillager) || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        String clan = extinctClan(player);
        if (clan.isEmpty()) {
            return;
        }
        long now = player.level().getGameTime();
        CompoundTag data = player.getPersistentData();
        if (now - data.getLong("noirm_last_talk") < TALK_COOLDOWN || player.getRandom().nextFloat() > LivingData.num("last_of_clan.talk_chance", 0.5f)) {
            return;
        }
        data.putLong("noirm_last_talk", now);
        com.noirm.talk.Neighbours.aside(player, event.getTarget(), Component.translatable("living.last_of_clan.talk." + player.getRandom().nextInt(4),
                Lineage.clanName(player.server, clan)));
    }
}
