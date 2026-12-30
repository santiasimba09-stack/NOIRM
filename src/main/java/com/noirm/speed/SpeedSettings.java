package com.noirm.speed;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.Locale;

/**
 * The player's own speed options, in {@code config/noirm-client.toml} (docs/WAVE_SENRIGAN_1.md). The level sets how much detail
 * goes to what is far away; what is within {@link #ALWAYS_WHOLE} blocks, and every jutsu of yours, never changes. Changed on
 * the speed page ({@code /noirm speed}) or in the file.
 */
public final class SpeedSettings {
    /** Nobody within this many blocks is ever drawn simpler. */
    public static final float ALWAYS_WHOLE = 24f;

    /**
     * @param simple  ninjas farther than this (blocks) are drawn simply: still cloth, painted eyes, no small things
     * @param sparks  small far sparks and smoke, as a share
     * @param columns the most chimneys that smoke at once
     */
    public enum Level {
        LOW(ALWAYS_WHOLE, 0.35f, 24), MEDIUM(32f, 0.7f, 48), HIGH(40f, 1f, 96), INSANE(72f, 1.6f, 200);

        public final float simple, sparks;
        public final int columns;

        Level(float simple, float sparks, int columns) {
            this.simple = simple;
            this.sparks = sparks;
            this.columns = columns;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static ForgeConfigSpec.EnumValue<Level> LEVEL;
    private static ForgeConfigSpec.BooleanValue HIDE, REST, GIVE_WAY, TESTED, QUICK_START, LIGHT;

    private static volatile Level level = Level.HIGH;
    private static volatile boolean hide = true, rest = true, giveWay = true, tested, quickStart = true, light = true;

    private SpeedSettings() {}

    /** Adds the options to the client config's builder (called from {@link com.noirm.gore.GoreSettings}). */
    public static void define(ForgeConfigSpec.Builder builder) {
        LEVEL = builder.comment("How much detail goes to what is far away: LOW, MEDIUM, HIGH or INSANE. Whoever is within 24 blocks, and your own jutsu, always look the same. The speed test (/noirm speed) picks it for you.")
                .defineEnum("speedLevel", Level.HIGH);
        HIDE = builder.comment("Don't draw people and animals that are wholly behind walls (off by itself beside the mod Entity Culling, which does the same).")
                .define("speedHideUnseen", true);
        REST = builder.comment("Few frames while you are in another window or the game is minimised (off by itself beside the mod Dynamic FPS).")
                .define("speedRestInBackground", true);
        GIVE_WAY = builder.comment("When a big fight pulls the game under 60 frames a second, things give way in this order: far ninjas' detail, far sparks and smoke, flying rubble. Never your jutsu, never the number of ninjas.")
                .define("speedGiveWay", true);
        QUICK_START = builder.comment("Enter a world as soon as the land round you is there, instead of waiting for all of the spawn's land (off by itself beside the mod Fastload).")
                .define("speedQuickStart", true);
        LIGHT = builder.comment("Paint the game's light table only when the light really changed (off by itself beside the mod BadOptimizations).")
                .define("speedLightOnChange", true);
        TESTED = builder.comment("Whether the 30 second speed test has been done (or turned down) once.").define("speedTested", false);
    }

    public static void read() {
        if (LEVEL == null) {
            return;
        }
        level = LEVEL.get();
        hide = HIDE.get();
        rest = REST.get();
        giveWay = GIVE_WAY.get();
        tested = TESTED.get();
        quickStart = QUICK_START.get();
        light = LIGHT.get();
    }

    public static Level level() {
        return level;
    }

    public static boolean hideUnseen() {
        return hide && !OtherMods.does(OtherMods.Job.HIDE);
    }

    public static boolean restInBackground() {
        return rest && !OtherMods.does(OtherMods.Job.REST);
    }

    public static boolean giveWay() {
        return giveWay;
    }

    public static boolean quickStart() {
        return quickStart && !OtherMods.does(OtherMods.Job.QUICK_START);
    }

    public static boolean lightOnChange() {
        return light && !OtherMods.does(OtherMods.Job.LIGHT);
    }

    public static boolean tested() {
        return tested;
    }

    public static void setLevel(Level value) {
        level = value;
        save(() -> LEVEL.set(value));
    }

    public static void setTested() {
        tested = true;
        save(() -> TESTED.set(true));
    }

    private static void save(Runnable write) {
        try {
            write.run();
            com.noirm.gore.GoreSettings.SPEC.save();
        } catch (RuntimeException ignored) {
            // not loaded yet (tests, early start): the session keeps the value
        }
    }
}
