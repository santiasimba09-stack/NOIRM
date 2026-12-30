package com.senrigan;

import net.minecraftforge.common.ForgeConfigSpec;

/** {@code config/senrigan-common.toml}. */
public final class SenriganConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue AHEAD, SEASONS, HORIZON;
    public static final ForgeConfigSpec.IntValue AHEAD_CHUNKS, SEASON_DAYS, BATTLE_MINUTES;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("land");
        AHEAD = b.comment("Makes land before you reach it: in the direction you walk, and round you while you stand still. Only while the game keeps up.").define("ahead", true);
        AHEAD_CHUNKS = b.comment("How far beyond your view, in chunks.").defineInRange("aheadChunks", 12, 1, 48);
        b.pop();
        b.push("seasons");
        SEASONS = b.comment("Four seasons: the colours of the land turn, and snow lies in winter. Nothing else changes.").define("on", false);
        SEASON_DAYS = b.comment("How many days one season lasts.").defineInRange("days", 10, 1, 200);
        b.pop();
        b.push("horizon");
        HORIZON = b.comment("The living horizon: far battles, pillars of chakra over the greatest arts, signal fires.").define("on", true);
        BATTLE_MINUTES = b.comment("About how many minutes lie between two far battles.").defineInRange("battleMinutes", 16, 1, 600);
        b.pop();
        SPEC = b.build();
    }

    private SenriganConfig() {}
}
