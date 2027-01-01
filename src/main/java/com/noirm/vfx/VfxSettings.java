package com.noirm.vfx;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.Locale;

/**
 * The player's own effect options, in {@code config/noirm-client.toml} next to the feel options (docs/WAVE_UNIQUE_RUNS.md
 * wave 4; the owner asked for "Low, High, Insane", Insane aimed at a mid gaming PC, and others' effects as big as yours
 * within a distance limit):
 * <ul>
 *   <li>{@code vfxIntensity} LOW, HIGH or INSANE: mesh detail, flames, particles, tail links, ink and glow.</li>
 *   <li>{@code vfxFullDistance} blocks: effects on others this close are drawn at your intensity, farther ones at Low.</li>
 * </ul>
 * Flashes follow the wave 2 {@code flashes} switch. Changed in game with {@code /noirm vfx ...} or by editing the file.
 */
public final class VfxSettings {
    /**
     * How much detail big effects get.
     *
     * @param rings     segments around a shell's limb
     * @param stacks    segments along it
     * @param flames    flame tongues, as a share of the effect file's count
     * @param particles particles, as a share
     * @param links     tail links, as a share of the file's segments
     * @param glow      soft additive halos
     * @param ink       ink outlines
     */
    public enum Intensity {
        LOW(8, 6, 0.4f, 0.35f, 0.6f, false, false),
        HIGH(12, 9, 1f, 1f, 1f, true, true),
        INSANE(18, 13, 1.6f, 2f, 1.5f, true, true);

        public final int rings;
        public final int stacks;
        public final float flames;
        public final float particles;
        public final float links;
        public final boolean glow;
        public final boolean ink;

        Intensity(int rings, int stacks, float flames, float particles, float links, boolean glow, boolean ink) {
            this.rings = rings;
            this.stacks = stacks;
            this.flames = flames;
            this.particles = particles;
            this.links = links;
            this.glow = glow;
            this.ink = ink;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final int DEFAULT_DISTANCE = 48;

    private static ForgeConfigSpec.EnumValue<Intensity> INTENSITY;
    private static ForgeConfigSpec.IntValue DISTANCE;
    private static ForgeConfigSpec.BooleanValue EYE_ICONS, GREAT_FROM_OUTSIDE, CREATOR_MUSIC, CLOTHES_PANEL, WEAPON_CAMERA;
    private static ForgeConfigSpec.IntValue EYE_VOLUME, DARK_VIEW, POWER_MUSIC, JUTSU_GLOW;

    private static volatile Intensity intensity = Intensity.HIGH;
    private static volatile int distance = DEFAULT_DISTANCE;
    private static volatile boolean eyeIcons = true, greatFromOutside, creatorMusic = true, clothesPanel = true, weaponCamera = true;
    private static volatile int eyeVolume = 100, darkView = 100, powerMusic = 100, jutsuGlow = 100;

    private VfxSettings() {}

    /** Adds the options to the client config's builder (called from {@link com.noirm.gore.GoreSettings}). */
    public static void define(ForgeConfigSpec.Builder builder) {
        INTENSITY = builder.comment("How much detail big effects get (chakra cloaks, auras, bursts): LOW, HIGH or INSANE (a mid gaming PC).")
                .defineEnum("vfxIntensity", Intensity.HIGH);
        JUTSU_GLOW = builder.comment("How much light fire, lightning and chakra throw round them and how much the air trembles over fire, in percent (0: off, a little faster).")
                .defineInRange("jutsuGlow", 100, 0, 200);
        DISTANCE = builder.comment("Effects on other players and NPCs this close (blocks) are drawn at your intensity; farther ones at LOW.")
                .defineInRange("vfxFullDistance", DEFAULT_DISTANCE, 8, 256);
        EYE_ICONS = builder.comment("Show the two eye icons in the bottom left corner (Sharingan, Mangekyō).").define("eyeIcons", true);
        GREAT_FROM_OUTSIDE = builder.comment("The Rinnegan's great arts are seen from outside (the camera steps back while you hold one).").define("greatFromOutside", false);
        EYE_VOLUME = builder.comment("How loud the eyes are (opening, closing, their arts, the heartbeat), in percent of the other sounds.")
                .defineInRange("eyeVolume", 100, 0, 100);
        DARK_VIEW = builder.comment("How dark the world goes while the Byakugan's focus is held, in percent (tired eyes: lower it).")
                .defineInRange("byakuganDark", 100, 0, 100);
        POWER_MUSIC = builder.comment("How loud the drums and the low voice are under a great push, a moon and Utsuro, in percent (0: none).")
                .defineInRange("powerMusic", 100, 0, 100);
        CREATOR_MUSIC = builder.comment("The quiet music of the character creator (the note in its tray switches it; its volume is the game's Music volume).")
                .define("creatorMusic", true);
        CLOTHES_PANEL = builder.comment("The clothes part of the inventory is open (the shirt button beside the recipe book opens and closes it).")
                .define("clothesPanel", true);
        WEAPON_CAMERA = builder.comment("In third person the camera steps back and aside while a very big weapon is in your hand, so it doesn't fill the screen.")
                .define("bigWeaponCamera", true);
    }

    public static void read() {
        if (INTENSITY == null) {
            return;
        }
        intensity = INTENSITY.get();
        distance = DISTANCE.get();
        eyeIcons = EYE_ICONS.get();
        greatFromOutside = GREAT_FROM_OUTSIDE.get();
        eyeVolume = EYE_VOLUME.get();
        darkView = DARK_VIEW.get();
        powerMusic = POWER_MUSIC.get();
        jutsuGlow = JUTSU_GLOW.get();
        creatorMusic = CREATOR_MUSIC.get();
        clothesPanel = CLOTHES_PANEL.get();
        weaponCamera = WEAPON_CAMERA.get();
    }

    public static Intensity intensity() {
        return intensity;
    }

    /** The intensity for an effect {@code distanceSqr} away (squared blocks): yours up close, LOW far away. */
    public static Intensity at(double distanceSqr) {
        return distanceSqr <= (double) distance * distance ? intensity : Intensity.LOW;
    }

    public static int distance() {
        return distance;
    }

    public static boolean weaponCamera() {
        return weaponCamera;
    }

    /** Is the clothes part of the inventory open? */
    public static boolean clothesPanel() {
        return clothesPanel;
    }

    public static void setClothesPanel(boolean open) {
        clothesPanel = open;
        if (CLOTHES_PANEL != null) {
            CLOTHES_PANEL.set(open);
        }
    }

    /** Whether the eye icons are drawn. */
    public static boolean eyeIcons() {
        return eyeIcons;
    }

    /** Whether the camera steps back while a great art of the Rinnegan is held. */
    public static boolean greatFromOutside() {
        return greatFromOutside;
    }

    /** How loud the eyes are, 0–100. */
    public static int eyeVolume() {
        return eyeVolume;
    }

    /** How loud the music of the great powers is, 0–100. */
    /** How strong the light round jutsu is: 1 usual, 0 off. */
    public static float jutsuGlow() {
        return jutsuGlow / 100f;
    }

    public static int powerMusic() {
        return powerMusic;
    }

    /** Whether the character creator plays its music. */
    public static boolean creatorMusic() {
        return creatorMusic;
    }

    /** How dark the Byakugan's focused view is, 0–100. */
    public static int darkView() {
        return darkView;
    }

    private static void quietly(Runnable write) {
        try {
            write.run();
        } catch (RuntimeException ignored) {
            // not loaded yet (tests, early start): the session keeps the value
        }
    }

    /** Changes one option and saves the file (client side, from {@code /noirm vfx}). Returns whether it was known. */
    public static boolean set(String option, String value) {
        try {
            switch (option) {
                case "intensity" -> {
                    intensity = Intensity.valueOf(value.toUpperCase(Locale.ROOT));
                    quietly(() -> INTENSITY.set(intensity));
                }
                case "distance" -> {
                    distance = Math.max(8, Math.min(256, Integer.parseInt(value)));
                    quietly(() -> DISTANCE.set(distance));
                }
                case "eyes" -> {
                    eyeIcons = Boolean.parseBoolean(value);
                    quietly(() -> EYE_ICONS.set(eyeIcons));
                }
                case "great_outside" -> {
                    greatFromOutside = Boolean.parseBoolean(value);
                    quietly(() -> GREAT_FROM_OUTSIDE.set(greatFromOutside));
                }
                case "eye_volume" -> {
                    eyeVolume = Math.max(0, Math.min(100, Integer.parseInt(value)));
                    quietly(() -> EYE_VOLUME.set(eyeVolume));
                }
                case "power_music" -> {
                    powerMusic = Math.max(0, Math.min(100, Integer.parseInt(value)));
                    quietly(() -> POWER_MUSIC.set(powerMusic));
                }
                case "jutsu_glow" -> {
                    jutsuGlow = Math.max(0, Math.min(200, Integer.parseInt(value)));
                    quietly(() -> JUTSU_GLOW.set(jutsuGlow));
                }
                case "creator_music" -> {
                    creatorMusic = Boolean.parseBoolean(value);
                    quietly(() -> CREATOR_MUSIC.set(creatorMusic));
                }
                case "dark_view" -> {
                    darkView = Math.max(0, Math.min(100, Integer.parseInt(value)));
                    quietly(() -> DARK_VIEW.set(darkView));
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
