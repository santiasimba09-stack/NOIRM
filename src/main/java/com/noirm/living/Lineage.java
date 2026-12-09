package com.noirm.living;

import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.clan.WorldClans;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The living world's ONE way to read a character's blood. Until Part A ("Bloodlines", 1–2 clans per character) is on
 * main this reads the single clan of {@code ShinobiData.identity()}; when it lands, only this class switches to Part A's
 * Lineage API (docs/CLANS.md). Everything in {@code com.noirm.living} asks here, never the identity directly.
 */
public final class Lineage {
    private Lineage() {}

    /** The player's clans, main clan first (one today; up to two with Part A). Empty if not assigned yet. */
    public static List<String> clans(Player player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !data.identity().isAssigned()) {
            return List.of();
        }
        return List.of(data.identity().clanId());
    }

    /** The player's main clan id, or "". */
    public static String mainClan(Player player) {
        List<String> clans = clans(player);
        return clans.isEmpty() ? "" : clans.get(0);
    }

    /** Whether any of the player's bloods carries a kekkei genkai (the Bloodline Purge hunts them). */
    public static boolean hasKekkeiGenkai(Player player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return false;
        }
        String kg = data.identity().kekkeiGenkai();
        return kg != null && !kg.isEmpty();
    }

    /** A clan by id (this world's generated clans included). */
    public static Optional<Clan> clan(MinecraftServer server, String id) {
        if (id == null || id.isEmpty()) {
            return Optional.empty();
        }
        Optional<Clan> canon = ClanData.canon(id);
        return canon.isPresent() ? canon : WorldClans.get(server).find(id);
    }

    /** A clan's display name (its id if unknown). */
    public static String clanName(MinecraftServer server, String id) {
        return clan(server, id).map(Clan::name).orElse(id);
    }

    /**
     * Parents' clans: one parent per clan of the child. With one clan, the first parent carries it and the second is
     * of another clan (the blood that didn't show). Always two entries.
     */
    public static List<String> parentClans(Player player, RandomSource random) {
        List<String> mine = new ArrayList<>(clans(player));
        if (mine.isEmpty() && player.getServer() != null) {
            mine.add(WorldClans.get(player.getServer()).rollForNewcomer(random).id());
        }
        if (mine.size() < 2 && player.getServer() != null) {
            String other = mine.get(0);
            for (int i = 0; i < 8 && other.equals(mine.get(0)); i++) {
                other = WorldClans.get(player.getServer()).rollForNewcomer(random).id();
            }
            mine.add(other);
        }
        return mine.subList(0, 2);
    }

    /**
     * A generated ninja's own clan mix (the rival): one clan today; with Part A, two different ones.
     */
    public static List<String> rollMix(MinecraftServer server, RandomSource random) {
        return List.of(WorldClans.get(server).rollForNewcomer(random).id());
    }
}
