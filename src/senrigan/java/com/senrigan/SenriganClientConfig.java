package com.senrigan;

import net.minecraftforge.common.ForgeConfigSpec;

/** What each player can turn down for their own eyes ({@code config/senrigan-client.toml}). */
public final class SenriganClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.DoubleValue WEATHER, DRIFT;
    public static final ForgeConfigSpec.BooleanValue HORIZON, FARM_LIFE, NAMES;

    static {
        var b = new ForgeConfigSpec.Builder();
        b.push("weather");
        WEATHER = b.comment("How strong the new land's weather gets: 0 none, 1 full.").defineInRange("strength", 1.0, 0, 1);
        DRIFT = b.comment("How much flies past you in it (sand, snow, leaves): 0 none, 1 full, 2 double.").defineInRange("drift", 1.0, 0, 2);
        HORIZON = b.comment("Whether you see weather coming on the horizon.").define("horizon", true);
        b.pop();
        b.push("animals");
        FARM_LIFE = b.comment("Cows, pigs, sheep, chickens, wolves and horses graze, rest and lie down (a look only).").define("smallMovements", true);
        b.pop();
        b.push("names");
        NAMES = b.comment("The name of a region when you walk into it.").define("regions", true);
        b.pop();
        SPEC = b.build();
    }

    private SenriganClientConfig() {}
}
