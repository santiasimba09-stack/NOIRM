package com.senrigan;

import net.minecraftforge.common.ForgeConfigSpec;

/** What each player can turn down for their own eyes ({@code config/senrigan-client.toml}). */
public final class SenriganClientConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.DoubleValue WEATHER, DRIFT;
    public static final ForgeConfigSpec.BooleanValue HORIZON, FARM_LIFE, NAMES;
    public static final ForgeConfigSpec.IntValue FAR, FAR_MEMORY, FAR_DISK;
    public static final ForgeConfigSpec.DoubleValue FAR_FINE, FAR_INK, FAR_TALL;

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
        b.push("far");
        FAR = b.comment("How far you see, in kilometres. 0 turns the far view off.").defineInRange("kilometres", 16, 0, 24);
        FAR_FINE = b.comment("How fine far land is: the widest a step of it may be on your screen, in pixels. Smaller is finer and heavier.").defineInRange("step", 2.0, 0.75, 24);
        FAR_INK = b.comment("How much land beyond 2 km turns into ink and watercolour: 0 not at all, 1 fully.").defineInRange("ink", 1.0, 0, 1);
        FAR_TALL = b.comment("How much far mountains tower over the land, as in old paintings: 0 is their true height.").defineInRange("tall", 1.5, 0, 4);
        FAR_MEMORY = b.comment("Memory of the graphics card the far view may use, in MB (from the next world you open).").defineInRange("memory", 192, 48, 1024);
        FAR_DISK = b.comment("How much of your disk the land you have seen may take, in MB for each world.").defineInRange("disk", 500, 20, 20000);
        b.pop();
        SPEC = b.build();
    }

    private SenriganClientConfig() {}
}
