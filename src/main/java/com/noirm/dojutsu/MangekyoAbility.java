package com.noirm.dojutsu;

import com.noirm.Noirm;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/**
 * The eye abilities a Mangekyō can carry, one per eye (rolled at the awakening). Each one is a
 * jutsu in {@code data/noirm/jutsu/mangekyo/} that the owner learns and can put in a loadout
 * slot. {@code weight}: how often it's rolled; {@code strain}: what one use costs the eyes
 * (Izanagi costs far more when it actually rewrites a death, see {@link MangekyoAbilities}).
 */
public enum MangekyoAbility {
    AMATERASU("amaterasu", 3, 6f),
    TSUKUYOMI("tsukuyomi", 3, 8f),
    KAMUI("kamui", 2, 4f),
    KOTOAMATSUKAMI("kotoamatsukami", 1, 12f),
    /** A forbidden art, not a gift: no eyes open with it any more (it is learned at the Naka shrine); old eyes keep it. */
    IZANAGI("izanagi", 0, 3f),
    // the Mangekyō wave (docs/WAVE_MANGEKYO.md); new ones only at the end: the order is sent to clients
    /** Shaping black flames: a part of {@link #AMATERASU} since 0.56.0 ({@link FlameShape}); no eyes carry it alone any more. */
    KAGUTSUCHI("kagutsuchi", 0, 4f),
    /** Shin: moves what it has marked. */
    TELEKINESIS("telekinesis", 1, 2f),
    /** Sarada (Boruto: Two Blue Vortex): spheres whose weight pulls everything in. */
    OHIRUME("ohirume", 1, 7f),
    /** Ours: come apart into crows and together again behind the one who struck. */
    YATAGARASU("yatagarasu", 2, 5f),
    /** Ours: hold one moment still. */
    TOKOYO("tokoyo", 1, 7f),
    /** Ours: a cord between two lives; what one suffers, the other does. */
    YASAKANI("yasakani", 2, 6f);

    private final String key;
    private final int weight;
    private final float strain;

    MangekyoAbility(String key, int weight, float strain) {
        this.key = key;
        this.weight = weight;
        this.strain = strain;
    }

    public String key() {
        return key;
    }

    public float strain() {
        return strain;
    }

    /** The jutsu that uses this ability. */
    public ResourceLocation jutsu() {
        return Noirm.id("mangekyo/" + key);
    }

    /** Kamui's jutsu for the right eye (warp yourself, turn intangible). */
    public static final ResourceLocation KAMUI_PHASE = Noirm.id("mangekyo/kamui_phase");
    public static final ResourceLocation KAMUI_WARP = Noirm.id("mangekyo/kamui_warp");
    /** Both Kamui eyes: let out what the dimension holds. */
    public static final ResourceLocation KAMUI_RELEASE = Noirm.id("mangekyo/kamui_release");

    /**
     * The jutsu this ability gives in one eye. Most abilities are the same in either eye; Kamui's left eye
     * reaches far ({@code kamui}: look, hold, and the barrier pulls the target in), its right eye works on
     * yourself and what you touch ({@code kamui_warp}, {@code kamui_phase}). Both can let things out again.
     */
    public java.util.List<ResourceLocation> jutsu(EyeSide side) {
        if (this != KAMUI) {
            return java.util.List.of(jutsu());
        }
        return side == EyeSide.LEFT ? java.util.List.of(jutsu(), KAMUI_RELEASE) : java.util.List.of(KAMUI_WARP, KAMUI_PHASE, KAMUI_RELEASE);
    }

    public static MangekyoAbility byKey(String key) {
        for (MangekyoAbility ability : values()) {
            if (ability.key.equals(key)) {
                return ability;
            }
        }
        return null;
    }

    /** {@code ability} as it is today: the old Kagutsuchi is Amaterasu. */
    public static MangekyoAbility now(MangekyoAbility ability) {
        return ability == KAGUTSUCHI ? AMATERASU : ability;
    }

    /** The loss that opened the eyes leans on what they become (the owner's question 113). */
    private int weight(Mangekyo.Route route) {
        boolean leans = switch (route) {
            case BOND -> this == AMATERASU || this == TSUKUYOMI;
            case PLAYER -> this == KOTOAMATSUKAMI || this == YASAKANI || this == TOKOYO;
            case RESOLVE -> this == KAMUI || this == YATAGARASU || this == OHIRUME;
            case COMMAND -> false;
        };
        return leans ? weight * 3 : weight;
    }

    /** A weighted roll, never {@code except}. */
    public static MangekyoAbility roll(RandomSource random, MangekyoAbility except) {
        return roll(random, Mangekyo.Route.COMMAND, except);
    }

    /** A weighted roll steered by how the eyes opened, never {@code except}. */
    public static MangekyoAbility roll(RandomSource random, Mangekyo.Route route, MangekyoAbility except) {
        int total = 0;
        for (MangekyoAbility ability : values()) {
            total += ability == except ? 0 : ability.weight(route);
        }
        int pick = random.nextInt(total);
        for (MangekyoAbility ability : values()) {
            if (ability == except) {
                continue;
            }
            pick -= ability.weight(route);
            if (pick < 0) {
                return ability;
            }
        }
        return AMATERASU;
    }
}
