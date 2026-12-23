package com.noirm.dojutsu;

import net.minecraft.util.RandomSource;

/**
 * Every Mangekyō pattern: which Susanoo weapon it brings and, for the canon ones, whose eyes it is and what those eyes
 * do when canon says (null = never shown, so rolled). The order is the pattern's number in saves, in the atlas
 * ({@code tools/eyegen/gen_eyes.py}) and in {@code pattern.noirm.mangekyo.<n>}: only add at the end.
 */
public enum MangekyoPattern {
    // our own designs
    FIVE_PETALS(SusanooArms.SPEAR),
    TWIN_MOONS(SusanooArms.TWIN_BLADES),
    WHIRLPOOL(SusanooArms.KAMUI_SHURIKEN),
    THORN_CROWN(SusanooArms.SWORD),
    LATTICE(SusanooArms.FLOATING),
    ECLIPSE(SusanooArms.BOW),
    TIDE(SusanooArms.SPEAR),
    BROKEN_HALO(SusanooArms.SWORD),
    // from the manga (and Boruto)
    ITACHI("itachi", 0xF0401A, SusanooArms.TOTSUKA, MangekyoAbility.TSUKUYOMI, MangekyoAbility.AMATERASU),
    SASUKE("sasuke", 0x8A3CFF, SusanooArms.BOW, MangekyoAbility.AMATERASU, MangekyoAbility.KAGUTSUCHI),
    OBITO("obito", 0x2FC4E0, SusanooArms.KAMUI_SHURIKEN, MangekyoAbility.KAMUI, MangekyoAbility.KAMUI),
    SHISUI("shisui", 0x22C878, SusanooArms.SPEAR, MangekyoAbility.KOTOAMATSUKAMI, MangekyoAbility.KOTOAMATSUKAMI),
    MADARA("madara", 0x2A5CFF, SusanooArms.TWIN_BLADES, null, null),
    IZUNA("izuna", 0, SusanooArms.SWORD, null, null),
    FUGAKU("fugaku", 0, SusanooArms.SWORD, null, null),
    SHIN("shin", 0, SusanooArms.FLOATING, null, MangekyoAbility.TELEKINESIS),
    SARADA("sarada", 0, SusanooArms.BOW, null, MangekyoAbility.OHIRUME),
    INDRA("indra", 0x5A48FF, SusanooArms.BOW, null, null),
    // more of our own
    CROWS_WHEEL(SusanooArms.FLOATING),
    SUN_GATE(SusanooArms.BOW),
    BLACK_LOTUS(SusanooArms.SPEAR),
    SERPENT_COIL(SusanooArms.TWIN_BLADES),
    SHATTERED_STAR(SusanooArms.KAMUI_SHURIKEN),
    NINE_BLADES(SusanooArms.SWORD);

    /** How often an awakening turns out to be a pattern canon knows. */
    public static final float CANON_CHANCE = 0.3f;

    private final String canon;
    private final int color;
    private final SusanooArms arms;
    private final MangekyoAbility left;
    private final MangekyoAbility right;

    MangekyoPattern(SusanooArms arms) {
        this(null, 0, arms, null, null);
    }

    MangekyoPattern(String canon, int color, SusanooArms arms, MangekyoAbility left, MangekyoAbility right) {
        this.canon = canon;
        this.color = color;
        this.arms = arms;
        this.left = left;
        this.right = right;
    }

    public static MangekyoPattern of(int index) {
        MangekyoPattern[] all = values();
        return all[Math.floorMod(index, all.length)];
    }

    /** Whose eyes these are in canon, or null for one of ours. */
    public String canon() {
        return canon;
    }

    /** The colour of its Susanoo: canon's where the manga or the anime shows one, else one rolled from {@link Mangekyo#SUSANOO_COLORS}. */
    public int rollColor(RandomSource random) {
        return color != 0 ? color : Mangekyo.SUSANOO_COLORS[random.nextInt(Mangekyo.SUSANOO_COLORS.length)];
    }

    public SusanooArms arms() {
        return arms;
    }

    /** What canon shows in the left eye, or null. */
    public MangekyoAbility left() {
        return left;
    }

    public MangekyoAbility right() {
        return right;
    }

    public static MangekyoPattern byCanon(String name) {
        for (MangekyoPattern pattern : values()) {
            if (name.equals(pattern.canon)) {
                return pattern;
            }
        }
        return null;
    }

    /** A pattern for new eyes: now and then one canon knows, else one of ours. */
    public static MangekyoPattern roll(RandomSource random) {
        boolean canon = random.nextFloat() < CANON_CHANCE;
        MangekyoPattern[] of = java.util.Arrays.stream(values()).filter(p -> (p.canon != null) == canon).toArray(MangekyoPattern[]::new);
        return of[random.nextInt(of.length)];
    }

    /** A pair of eyes: what each one does. */
    public record Pair(MangekyoAbility left, MangekyoAbility right) {}

    /**
     * What this pattern's eyes do: canon's answer where there is one, a roll shaped by {@code route} where there isn't.
     * Kamui and Kagutsuchi come as pairs (Kagutsuchi shapes the flames the other eye lights).
     */
    public Pair rollAbilities(RandomSource random, Mangekyo.Route route) {
        MangekyoAbility l = left, r = right;
        if (l != null && l == r) {
            return new Pair(l, r);
        }
        if (l == null) {
            l = MangekyoAbility.roll(random, route, r);
        }
        if (r == null) {
            r = MangekyoAbility.roll(random, route, l);
        }
        if (left == null && right == null && (l == MangekyoAbility.KAMUI || r == MangekyoAbility.KAMUI)) {
            return new Pair(MangekyoAbility.KAMUI, MangekyoAbility.KAMUI);
        }
        if (l == MangekyoAbility.KAMUI) { // Kamui is a pair of eyes: beside a known other eye it can't be
            l = MangekyoAbility.AMATERASU;
        }
        if (r == MangekyoAbility.KAMUI) {
            r = MangekyoAbility.AMATERASU;
        }
        if (l == MangekyoAbility.KAGUTSUCHI) {
            l = MangekyoAbility.AMATERASU;
            r = right == null ? MangekyoAbility.KAGUTSUCHI : r;
        } else if (r == MangekyoAbility.KAGUTSUCHI) {
            l = MangekyoAbility.AMATERASU;
        }
        return new Pair(l, r);
    }
}
