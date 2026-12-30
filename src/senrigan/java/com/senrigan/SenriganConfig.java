package com.senrigan;

import net.minecraftforge.common.ForgeConfigSpec;

/** {@code config/senrigan-common.toml}. */
public final class SenriganConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue AHEAD;
    public static final ForgeConfigSpec.IntValue AHEAD_CHUNKS;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("land");
        AHEAD = b.comment("Makes land before you reach it: in the direction you walk, and round you while you stand still. Only while the game keeps up.").define("ahead", true);
        AHEAD_CHUNKS = b.comment("How far beyond your view, in chunks.").defineInRange("aheadChunks", 12, 1, 48);
        b.pop();
        SPEC = b.build();
    }

    private SenriganConfig() {}
}
