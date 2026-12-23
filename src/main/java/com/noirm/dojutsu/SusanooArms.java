package com.noirm.dojutsu;

/**
 * What a Susanoo fights with: its Mangekyō pattern decides ({@link MangekyoPattern}). {@code bones} are the weapon's
 * parts in the giant's mesh ({@code tools/giantgen}); {@code art} is what the Susanoo key does once the giant has its armour.
 */
public enum SusanooArms {
    /** Itachi: the liquid sword that seals whoever it runs through, and the mirror no attack gets past. */
    TOTSUKA("totsuka", Art.SEAL, "w_totsuka", "w_yata"),
    /** Sasuke, Indra, Sarada: arrows of flame. */
    BOW("bow", Art.ARROW, "w_bow", "w_arrow"),
    /** Madara: two flame blades and the string of beads he throws (Yasaka Magatama). */
    TWIN_BLADES("twin_blades", Art.MAGATAMA, "w_blade_r", "w_blade_l", "w_magatama"),
    /** Kakashi: a shuriken with Kamui in it. */
    KAMUI_SHURIKEN("kamui_shuriken", Art.SHURIKEN, "w_shuriken"),
    /** Shisui: the twisting spear. */
    SPEAR("spear", Art.DRILL, "w_spear"),
    SWORD("sword", Art.CLEAVE, "w_sword"),
    /** Shin: blades that hang behind the giant and fly at a thought. */
    FLOATING("floating", Art.VOLLEY, "w_floating");

    public enum Art { SEAL, ARROW, MAGATAMA, SHURIKEN, DRILL, CLEAVE, VOLLEY }

    private final String key;
    private final Art art;
    private final String[] bones;

    SusanooArms(String key, Art art, String... bones) {
        this.key = key;
        this.art = art;
        this.bones = bones;
    }

    public String key() {
        return key;
    }

    public Art art() {
        return art;
    }

    public String[] bones() {
        return bones;
    }

    /** Carries the Yata Mirror: its guard turns jutsu aside completely. */
    public boolean mirror() {
        return this == TOTSUKA;
    }

    public static SusanooArms byIndex(int index) {
        SusanooArms[] all = values();
        return all[Math.floorMod(index, all.length)];
    }
}
