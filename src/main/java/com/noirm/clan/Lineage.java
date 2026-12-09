package com.noirm.clan;

import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Optional;

/**
 * <b>The Lineage API</b> (docs/CLANS.md, "Lineage API"): one read-only view of any character's blood, for
 * the systems that need to ask "who is this, by blood?" (NPC parents, the rival, clan reactions, hunts).
 * Works for players and NPC ninjas alike; anything else has no lineage.
 *
 * <pre>
 *   Lineage l = Lineage.of(entity).orElse(Lineage.NONE);
 *   l.clans();            // ["uzumaki", "hozuki"]: dominant first, 1 or 2 ids
 *   l.dominant();         // "uzumaki": its kekkei genkai works from the start (== the old clanId)
 *   l.second();           // "hozuki", or "" when pure
 *   l.dormantKekkei();    // "hydrification": the second clan's, asleep until a crisis ("" none or awake)
 *   l.hasBlood("hozuki"); // either parent
 * </pre>
 * To make blood rather than read it: {@link Bloodlines#roll} (a newcomer), {@link Bloodlines#child} (two
 * given parents), {@link Bloodlines#mix} (a chosen dominant and second clan); then
 * {@link ClanSystem#assign(Player, ShinobiData, Clan, Bloodline, Clan)} for a player or
 * {@link SparringNinja#joinLineage} for an NPC.
 *
 * @param dominant       the dominant clan id ("" none)
 * @param second         the second clan id ("" pure)
 * @param fatherDominant whether the dominant clan is the father's
 * @param dormantKekkei  the second clan's kekkei genkai while it sleeps ("" none, or already awake)
 * @param awakenedKekkei the second clan's kekkei genkai once awake ("" otherwise)
 * @param special        the half-blood special's id ("" none)
 * @param rarePair       a rival or very powerful pair
 * @param chakraColor    0xRRGGBB (0 = plain blue)
 */
public record Lineage(String dominant, String second, boolean fatherDominant, String dormantKekkei, String awakenedKekkei,
                      String special, boolean rarePair, int chakraColor) {
    public static final Lineage NONE = new Lineage("", "", true, "", "", "", false, 0);

    /** Any character's lineage: players and NPC ninjas (empty for everything else, or no clan yet). */
    public static Optional<Lineage> of(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).filter(d -> d.identity().isAssigned()).map(Lineage::of);
        }
        if (entity instanceof SparringNinja ninja && !ninja.clanId().isEmpty()) {
            Bloodline b = ninja.blood();
            boolean mixed = !b.dominant().isEmpty() && !b.second().isEmpty();
            return Optional.of(new Lineage(ninja.clanId(), mixed ? b.second() : "", b.fatherDominant(), mixed ? b.dormantKekkei() : "",
                    "", b.special(), b.rarePair(), b.chakraColor()));
        }
        return Optional.empty();
    }

    /** A player's lineage from their data. */
    public static Lineage of(ShinobiData data) {
        ClanIdentity id = data.identity();
        Bloodline b = id.lineage();
        return new Lineage(id.clanId(), id.secondClanId(), b.fatherDominant(), id.hasDormant() ? b.dormantKekkei() : "",
                id.dormantAwakened() ? b.dormantKekkei() : "", b.special(), b.rarePair(), id.chakraColor());
    }

    /** A lineage straight from a bloodline (e.g. a rolled parent or rival before they exist). */
    public static Lineage of(Bloodline b) {
        return new Lineage(b.dominant(), b.second(), b.fatherDominant(), b.dormantKekkei(), "", b.special(), b.rarePair(), b.chakraColor());
    }

    /** One or two clan ids, dominant first. */
    public List<String> clans() {
        return dominant.isEmpty() ? List.of() : second.isEmpty() ? List.of(dominant) : List.of(dominant, second);
    }

    public boolean isPure() {
        return second.isEmpty();
    }

    /** The father's clan id. */
    public String fatherClan() {
        return fatherDominant || second.isEmpty() ? dominant : second;
    }

    /** The mother's clan id. */
    public String motherClan() {
        return second.isEmpty() ? dominant : fatherDominant ? second : dominant;
    }

    /** Whether either parent's blood is {@code clan}. */
    public boolean hasBlood(String clan) {
        return !clan.isEmpty() && (clan.equals(dominant) || clan.equals(second));
    }

    // ---------------------------------------------------------------- story consequences of a rare pair

    /** The heat a rare pair adds (hunters notice): {@code rare_pair_heat}, 0 otherwise. */
    public static float heat(ShinobiData data) {
        return data.identity().lineage().rarePair() && !data.identity().isPure() ? BloodlineRules.get().rarePairHeat() : 0f;
    }

    /**
     * How much respect a crew mate's good opinion carries for a leader of a rare pair: {@code rare_pair_respect}
     * when the ninja is of either of the pair's clans (both clans distrust you), 1 otherwise.
     */
    public static float distrust(Player leader, SparringNinja ally) {
        Lineage mine = of(leader).orElse(NONE);
        if (!mine.rarePair() || mine.isPure() || ally.clanId().isEmpty()) {
            return 1f;
        }
        return mine.hasBlood(ally.clanId()) ? BloodlineRules.get().rarePairRespect() : 1f;
    }
}
