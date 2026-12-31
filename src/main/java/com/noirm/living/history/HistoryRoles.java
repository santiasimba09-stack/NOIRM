package com.noirm.living.history;

import com.noirm.bounty.BingoEntry;
import com.noirm.entity.SparringNinja;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.weapon.MistBladeItem;
import com.noirm.weapon.MistBlades;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * What the living world's special bingo pages do (docs/WAVE_UNIQUE.md): swordsmen carry their blade and give it up
 * when beaten, the Purge Captain's fall ends the purge, a rogue parent comes home or is gone.
 */
public final class HistoryRoles {
    private HistoryRoles() {}

    /** A special page's body just came into the world. */
    public static void onSpawn(SparringNinja ninja, BingoEntry e) {
        if (HistoryRoll.SWORDSMAN.equals(e.role) && ninja.getServer() != null) {
            WorldHistory.Swordsman s = WorldHistory.get(ninja.getServer()).swordsman(e.roleData);
            MistBladeItem blade = s == null ? null : MistBlades.byId(s.blade);
            if (blade != null && s.holder.isEmpty()) {
                ninja.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(blade));
                ninja.setDropChance(EquipmentSlot.MAINHAND, 0f); // given by onDefeat instead
            }
        }
        if (com.noirm.living.origin.Parents.ROLE.equals(e.role)) {
            com.noirm.living.origin.Parents.onRogueSpawn(ninja, e);
        }
        if (NamedUchiha.ROLE.equals(e.role)) {
            NamedUchiha.ownClothes(ninja);
        }
        com.noirm.rinnegan.RinneLegends.onSpawn(ninja, e);
    }

    /**
     * Page {@code e}'s ninja was beaten by {@code victor}: killed ({@code yielded} false) or gave up. Swordsmen give
     * up their blade, the captain's fall ends the purge.
     */
    public static void onDefeat(BingoEntry e, Player victor, LivingEntity body, boolean yielded) {
        MinecraftServer server = victor == null ? null : victor.getServer();
        if (e == null || server == null) {
            return;
        }
        WorldHistory h = WorldHistory.get(server);
        switch (e.role) {
            case HistoryRoll.SWORDSMAN -> {
                WorldHistory.Swordsman s = h.swordsman(e.roleData);
                MistBladeItem blade = s == null ? null : MistBlades.byId(s.blade);
                if (s == null || blade == null || !s.holder.isEmpty()) {
                    return;
                }
                s.fallen = true;
                s.holder = com.noirm.creator.NinjaNames.of(victor);
                s.known = true;
                h.setDirty();
                body.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                ItemStack stack = new ItemStack(blade);
                if (!victor.addItem(stack)) {
                    victor.drop(stack, false);
                }
                WorldNews.post(server, NewsTier.REGIONAL, "living.news.swordsman_beaten", victor.getDisplayName(),
                        Component.literal(e.given), Component.translatable(blade.getDescriptionId()));
            }
            case HistoryRoll.CAPTAIN -> endPurge(server, h, victor.getDisplayName());
            case com.noirm.living.origin.Parents.ROLE -> com.noirm.living.origin.Parents.onRogueDefeat(e, victor, body, yielded);
            default -> {
            }
        }
    }

    /** The Bloodline Purge ends (its captain fell, or enough refugees were saved). */
    public static void endPurge(MinecraftServer server, WorldHistory h, Component by) {
        if (!h.purgeActive()) {
            return;
        }
        h.purgeEnded = true;
        h.setDirty();
        WorldNews.post(server, NewsTier.WORLD, "living.news.purge_ended", by);
    }
}
