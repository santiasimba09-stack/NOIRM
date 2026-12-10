package com.noirm.impact;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * The player's own feel options, in {@code config/noirm-client.toml} next to the gore level (docs/WAVE_UNIQUE_RUNS.md,
 * wave 2; the owner asked for a "reduce shake and flash" option and skippable power moments):
 * <ul>
 *   <li>{@code shakeStrength} 0–100 (%): every camera shake, from hits, quakes and power moments.</li>
 *   <li>{@code flashes}: impact frames, sky tints and white flashes.</li>
 *   <li>{@code powerMoments}: FULL, SHORT (no title card, no slow frames, quicker) or OFF.</li>
 *   <li>{@code speedLines}: anime lines while you move fast.</li>
 * </ul>
 * Changed in game with {@code /noirm feel ...} (the client saves the file) or by editing the file.
 */
public final class FeelSettings {
    public enum Moments { FULL, SHORT, OFF }

    private static ForgeConfigSpec.IntValue SHAKE;
    private static ForgeConfigSpec.BooleanValue FLASHES;
    private static ForgeConfigSpec.EnumValue<Moments> MOMENTS;
    private static ForgeConfigSpec.BooleanValue LINES;

    /** Plain copies, so drawing code reads them for free. */
    private static volatile float shake = 1f;
    private static volatile boolean flashes = true;
    private static volatile Moments moments = Moments.FULL;
    private static volatile boolean lines = true;

    private FeelSettings() {}

    /** Adds the options to the client config's builder (called from {@link com.noirm.gore.GoreSettings}). */
    public static void define(ForgeConfigSpec.Builder builder) {
        builder.push("feel");
        SHAKE = builder.comment("How strong camera shakes are, in % (0 = no shake at all).").defineInRange("shakeStrength", 100, 0, 100);
        FLASHES = builder.comment("Impact frames, sky tints and white flashes. false = none.").define("flashes", true);
        MOMENTS = builder.comment("Power moments when a form switches on: FULL, SHORT (no title card or slow frames) or OFF.")
                .defineEnum("powerMoments", Moments.FULL);
        LINES = builder.comment("Anime speed lines while you move fast (dashes, dodges, the Body Flicker).").define("speedLines", true);
        builder.pop();
    }

    /** Reads the file's values (on load and reload). */
    public static void read() {
        if (SHAKE == null) {
            return;
        }
        shake = SHAKE.get() / 100f;
        flashes = FLASHES.get();
        moments = MOMENTS.get();
        lines = LINES.get();
    }

    public static float shake() {
        return shake;
    }

    public static boolean flashes() {
        return flashes;
    }

    public static Moments moments() {
        return moments;
    }

    public static boolean speedLines() {
        return lines;
    }

    /** A config write that may fail when the file isn't loaded (tests, early start): the session keeps the value. */
    private static void quietly(Runnable write) {
        try {
            write.run();
        } catch (RuntimeException ignored) {
            // not loaded yet
        }
    }

    /** Changes one option and saves the file (client side, from {@code /noirm feel}). Returns whether it was known. */
    public static boolean set(String option, String value) {
        try {
            switch (option) {
                case "shake" -> {
                    int pct = Math.max(0, Math.min(100, Integer.parseInt(value)));
                    shake = pct / 100f;
                    quietly(() -> SHAKE.set(pct));
                }
                case "flash" -> {
                    flashes = Boolean.parseBoolean(value);
                    quietly(() -> FLASHES.set(flashes));
                }
                case "moments" -> {
                    moments = Moments.valueOf(value.toUpperCase(java.util.Locale.ROOT));
                    quietly(() -> MOMENTS.set(moments));
                }
                case "lines" -> {
                    lines = Boolean.parseBoolean(value);
                    quietly(() -> LINES.set(lines));
                }
                default -> {
                    return false;
                }
            }
        } catch (IllegalArgumentException e) {
            return false;
        }
        quietly(com.noirm.gore.GoreSettings.SPEC::save);
        return true;
    }
}
