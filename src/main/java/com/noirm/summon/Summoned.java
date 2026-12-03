package com.noirm.summon;

import net.minecraft.world.entity.player.Player;

/** An entity a contract can call ({@link SummonContract.Tier#entity}): it learns who called it, as what, and for how long. */
public interface Summoned {
    /**
     * @param owner   the summoner
     * @param variant the tier's variant
     * @param ticks   how long it stays (0 = until dismissed)
     */
    void setupSummon(Player owner, String variant, int ticks);
}
