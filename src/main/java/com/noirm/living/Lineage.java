package com.noirm.living;

import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.clan.WorldClans;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Optional;

/**
 * The living world's ONE way to read a character's blood: a thin adapter over Part A's Lineage API
 * ({@link com.noirm.clan.Lineage}, {@link com.noirm.clan.Bloodlines}; docs/CLANS.md "Lineage API"). Everything in
 * {@code com.noirm.living} asks here, never the identity directly.
 */
public final class Lineage {
    private Lineage() {}

    /** The player's clans, dominant first (one or two). Empty if not assigned yet. */
    public static List<String> clans(Player player) {
        return com.noirm.clan.Lineage.of(player).map(com.noirm.clan.Lineage::clans).orElse(List.of());
    }

    /** The player's main clan id, or "". */
    public static String mainClan(Player player) {
        List<String> clans = clans(player);
        return clans.isEmpty() ? "" : clans.get(0);
    }

    /** Whether the player's blood carries a kekkei genkai, awake or dormant (the Bloodline Purge hunts them). */
    public static boolean hasKekkeiGenkai(Player player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return false;
        }
        String kg = data.identity().kekkeiGenkai();
        return kg != null && !kg.isEmpty() || com.noirm.clan.Lineage.of(player).map(l -> !l.dormantKekkei().isEmpty()
                || !l.awakenedKekkei().isEmpty()).orElse(false);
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
     * Parents' clans, one parent per clan of the child: [father, mother] from the Lineage API (both the same clan for a
     * pure child). A player with no clan yet gets a rolled pair. Always two entries.
     */
    public static List<String> parentClans(Player player, RandomSource random) {
        com.noirm.clan.Lineage l = com.noirm.clan.Lineage.of(player).orElse(null);
        if (l == null && player.getServer() != null) {
            l = com.noirm.clan.Lineage.of(com.noirm.clan.Bloodlines.roll(player.getServer(), random));
        }
        if (l == null || l.dominant().isEmpty()) {
            return List.of("", "");
        }
        return List.of(l.fatherClan(), l.motherClan());
    }

    /**
     * A generated ninja's own clan mix (the rival): a fresh bloodline by the world's clan odds, one or two clans.
     */
    public static List<String> rollMix(MinecraftServer server, RandomSource random) {
        return com.noirm.clan.Lineage.of(com.noirm.clan.Bloodlines.roll(server, random)).clans();
    }

    /**
     * Makes {@code ninja} carry {@code clans} (one or two, dominant first): their bloodline, through Part A.
     */
    public static void joinClans(com.noirm.entity.SparringNinja ninja, List<String> clans, RandomSource random) {
        if (ninja.getServer() == null || clans.isEmpty()) {
            return;
        }
        Optional<Clan> a = clan(ninja.getServer(), clans.get(0));
        Optional<Clan> b = clans.size() > 1 ? clan(ninja.getServer(), clans.get(1)) : Optional.empty();
        if (a.isEmpty()) {
            return;
        }
        ninja.joinLineage(b.isPresent() ? com.noirm.clan.Bloodlines.mix(a.get(), b.get(), true, random)
                : com.noirm.clan.Bloodlines.rolledPure(a.get(), random));
    }

    /** Teaches {@code player} {@code clan}'s hiden arts if it is a hiden clan (a parent or origin as teacher). */
    public static int teachHiden(Player player, String clan) {
        return com.noirm.clan.Bloodlines.teachHiden(player, clan);
    }
}
