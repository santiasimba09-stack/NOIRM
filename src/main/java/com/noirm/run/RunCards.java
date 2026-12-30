package com.noirm.run;

import com.noirm.clan.Clan;
import com.noirm.clan.WorldClans;
import com.noirm.creator.CreatorData;
import com.noirm.creator.GeneticRoll;
import com.noirm.player.ShinobiData;
import com.noirm.run.RunCard.Pick;
import com.noirm.run.RunSettings.Category;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Writes a character's run card when the creator finishes (docs/WAVE_UNIQUE_RUNS.md): the clan (and the second clan of
 * mixed blood), the birth (hidden while secret), the origin, the gifts and a born jinchūriki, each with the chance it
 * had under this world's settings and its tier; the rerolls spent; the title Child of Fate for taking every first roll.
 */
public final class RunCards {
    private RunCards() {}

    public static RunCard record(ServerPlayer player, ShinobiData data, CreatorData creator, int tails) {
        RunSettings s = RunSettings.current();
        List<Pick> picks = new ArrayList<>();
        GeneticRoll roll = creator.chosenRoll();
        WorldClans clans = WorldClans.get(player.server);
        if (roll != null) {
            clan(picks, clans, roll.clanId(), "clan");
            if (roll.blood() != null && !roll.blood().isPure() && !roll.blood().second().isEmpty()) {
                clan(picks, clans, roll.blood().second(), "second");
            }
            for (String gift : roll.talents()) {
                if (com.noirm.traits.Talents.isHidden(gift)) { // a hidden or sleeping gift stays a secret on the card (wave 3)
                    picks.add(new Pick("gifts", "?", com.noirm.traits.Talents.isSleeping(gift) ? "run.noirm.card.sleeping_gift"
                            : "run.noirm.card.hidden_gift", false, -1f, RunSettings.Tier.CIVILIAN.ordinal()));
                    continue;
                }
                picks.add(pick("gifts", Category.GIFTS, gift, "talent.noirm." + gift));
            }
        }
        String birth = creator.birth();
        if (!birth.isEmpty()) {
            if (creator.birthSecret()) {
                picks.add(new Pick("births", "?", "run.noirm.card.secret", false, -1f, RunSettings.Tier.CIVILIAN.ordinal()));
            } else {
                picks.add(pick("births", Category.BIRTHS, birth, "birth.noirm." + birth));
            }
        }
        String origin = creator.origin();
        if (!origin.isEmpty()) {
            picks.add(pick("origins", Category.ORIGINS, origin, "living.origin." + origin));
        }
        if (tails > 0) {
            float chance = RunRules.bornJinchurikiChance() / com.noirm.biju.BijuData.MAX_TAILS;
            picks.add(new Pick("jinchuriki", String.valueOf(tails), "biju.noirm." + tails, false, chance,
                    RunOdds.tier(chance).ordinal()));
        }
        int used = creator.totalUsed();
        RunCard card = new RunCard(com.noirm.creator.NinjaNames.of(player), List.copyOf(picks), used, s.totalRolls(), used == 0,
                player.level().getDayTime() / 24000L);
        RunData.get(player.server).putCard(player.getUUID(), card);
        return card;
    }

    private static void clan(List<Pick> picks, WorldClans clans, String id, String category) {
        Clan clan = clans.find(id).orElse(null);
        String name = clan == null ? id : clan.name();
        if (clan != null && clan.canon()) {
            float chance = RunCatalog.chanceNow(Category.CLANS, id);
            picks.add(new Pick(category, id, name, true, chance, RunCatalog.tierNow(Category.CLANS, id).ordinal()));
        } else {
            // a generated clan: the chance of any new clan, which is common
            float generated = 1f - RunOdds.canonShare(RunSettings.current(), com.noirm.clan.ClanOdds.get().canonShare());
            picks.add(new Pick(category, id, name, true, generated, RunSettings.Tier.CIVILIAN.ordinal()));
        }
    }

    private static Pick pick(String category, Category c, String id, String label) {
        return new Pick(category, id, label, false, RunCatalog.chanceNow(c, id), RunCatalog.tierNow(c, id).ordinal());
    }
}
