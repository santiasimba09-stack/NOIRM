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
 *   <li>{@code director}: glints, afterimages, slide marks and clash rings in fights ({@link DirectorLevel}).</li>
 *   <li>{@code fightDrum} 0–100 (%): the soft drum on a fight's beat.</li>
 *   <li>{@code finisherCamera}: finishers and ultimates cut to a side camera.</li>
 * </ul>
 * Changed in game with {@code /noirm feel ...} (the client saves the file) or by editing the file.
 */
public final class FeelSettings {
    public enum Moments { FULL, SHORT, OFF }

    /**
     * How much the anime director adds to a fight (K23): OFF nothing drawn; LIGHT only hit-stop, shake and impact frames;
     * FULL also glints, afterimages, slide marks and the clash's ring; CINEMATIC more of them.
     */
    public enum DirectorLevel { OFF, LIGHT, FULL, CINEMATIC }

    private static ForgeConfigSpec.IntValue SHAKE;
    private static ForgeConfigSpec.BooleanValue FLASHES;
    private static ForgeConfigSpec.BooleanValue FRAMES;
    private static ForgeConfigSpec.EnumValue<Moments> MOMENTS;
    private static ForgeConfigSpec.BooleanValue LINES;

    private static ForgeConfigSpec.EnumValue<DirectorLevel> DIRECTOR;
    private static ForgeConfigSpec.IntValue DRUM;
    private static ForgeConfigSpec.BooleanValue SCENES;

    /** Plain copies, so drawing code reads them for free. */
    private static volatile float shake = 1f;
    private static volatile boolean flashes = true;
    private static volatile boolean frames;
    private static volatile Moments moments = Moments.FULL;
    private static volatile boolean lines = true;

    private static volatile DirectorLevel director = DirectorLevel.FULL;
    private static volatile float drum = 0.35f;
    private static volatile boolean sceneCamera = true;

    private FeelSettings() {}

    /** Adds the options to the client config's builder (called from {@link com.noirm.gore.GoreSettings}). */
    public static void define(ForgeConfigSpec.Builder builder) {
        builder.push("feel");
        SHAKE = builder.comment("How strong camera shakes are, in % (0 = no shake at all).").defineInRange("shakeStrength", 100, 0, 100);
        FLASHES = builder.comment("Sky tints and white flashes. false = none.").define("flashes", true);
        FRAMES = builder.comment("Impact frames: the moment of a killing or breaking blow freezes, inked black and white. Off unless you turn it on.").define("impactFrames", false);
        MOMENTS = builder.comment("Power moments when a form switches on: FULL, SHORT (no title card or slow frames) or OFF.")
                .defineEnum("powerMoments", Moments.FULL);
        LINES = builder.comment("Anime speed lines while you move fast (dashes, dodges, the Body Flicker).").define("speedLines", true);
        DIRECTOR = builder.comment("The anime director in fights: OFF, LIGHT (shake and impact frames only), FULL or CINEMATIC (more afterimages).")
                .defineEnum("director", DirectorLevel.FULL);
        DRUM = builder.comment("Volume of the soft drum on the fight's beat, in % (0 = silent).").defineInRange("fightDrum", 35, 0, 100);
        SCENES = builder.comment("Finishers and ultimates cut to a side camera. false = stay in your own view.").define("finisherCamera", true);
        builder.pop();
    }

    /** Reads the file's values (on load and reload). */
    public static void read() {
        if (SHAKE == null) {
            return;
        }
        shake = SHAKE.get() / 100f;
        flashes = FLASHES.get();
        frames = FRAMES.get();
        moments = MOMENTS.get();
        lines = LINES.get();
        director = DIRECTOR.get();
        drum = DRUM.get() / 100f;
        sceneCamera = SCENES.get();
    }

    public static float shake() {
        return shake;
    }

    public static boolean flashes() {
        return flashes;
    }

    /** Whether a killing blow freezes in black and white (off by default since 0.66.0). */
    public static boolean frames() {
        return frames && flashes;
    }

    public static Moments moments() {
        return moments;
    }

    public static boolean speedLines() {
        return lines;
    }

    public static DirectorLevel director() {
        return director;
    }

    /** The fight drum's volume, 0-1. */
    public static float drum() {
        return drum;
    }

    /** Whether finishers and ultimates cut to a side camera. */
    public static boolean sceneCamera() {
        return sceneCamera;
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
                case "frames" -> {
                    frames = Boolean.parseBoolean(value);
                    quietly(() -> FRAMES.set(frames));
                }
                case "moments" -> {
                    moments = Moments.valueOf(value.toUpperCase(java.util.Locale.ROOT));
                    quietly(() -> MOMENTS.set(moments));
                }
                case "lines" -> {
                    lines = Boolean.parseBoolean(value);
                    quietly(() -> LINES.set(lines));
                }
                case "director" -> {
                    director = DirectorLevel.valueOf(value.toUpperCase(java.util.Locale.ROOT));
                    quietly(() -> DIRECTOR.set(director));
                }
                case "drum" -> {
                    int pct = Math.max(0, Math.min(100, Integer.parseInt(value)));
                    drum = pct / 100f;
                    quietly(() -> DRUM.set(pct));
                }
                case "camera" -> {
                    sceneCamera = Boolean.parseBoolean(value);
                    quietly(() -> SCENES.set(sceneCamera));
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
