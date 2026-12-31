package com.noirm.weapon;

import com.noirm.Noirm;
import net.minecraft.resources.ResourceLocation;

/**
 * The weapon movesets. Holding one of these weapons in the main hand swaps the fighter's style
 * for the weapon's ({@code data/noirm/combat/styles/weapon_<name>.json}, not playable as a style)
 * and its stance ({@code noirm:stance_<name>}).
 */
public enum Moveset {
    /** Kunai and chakra blades: fast, short cuts and stabs. */
    KUNAI("kunai", true, Heft.LIGHT),
    /** Bō staff: wide sweeps, reach, knockback. */
    STAFF("staff", false, Heft.POLE),
    /** Ninjatō and every vanilla sword: solid slashes. */
    SWORD("sword", true, Heft.BLADE),
    // The v0.13 blades (see NinjaBlades and docs/WEAPONS.md).
    /** Tantō: very fast, short cuts; the heavy is a stab that loves an unguarded back. */
    TANTO("tanto", true, Heft.LIGHT),
    /** Katana: two-handed, slower, long clean cuts and a drawing cut that slips through guards. */
    KATANA("katana", true, Heft.BLADE),
    /** Nodachi: a huge two-hander, slow and wide sweeps, an overhead cleave that floors. */
    GREATSWORD("greatsword", true, Heft.GREAT),
    /** Tonfa: both arms, quick alternating blunt strikes that crush a guard. */
    TONFA("tonfa", false, Heft.BLUNT),
    /** Yari: long thrusts and shaft sweeps; fights from further away than anything else. */
    SPEAR("spear", true, Heft.POLE),
    /** Tekko-kagi: fast rakes that make the target bleed. */
    CLAWS("claws", true, Heft.LIGHT),
    /** Tessen (iron war fan): quick snapping strikes, a gust that shoves, swats thrown things away. */
    FAN("fan", false, Heft.FAN),
    // The wardrobe wave (0.65.0).
    /** Scythe: wide reaping cuts that pull the target in. */
    SCYTHE("scythe", true, Heft.GREAT),
    /** Kusarigama: the weight flies on its chain, the sickle waits for whoever it drags in. */
    CHAIN("chain", true, Heft.CHAIN),
    /** Sai: a short iron in each hand; the twist wrenches a guard open. */
    SAI("sai", true, Heft.LIGHT),
    /** The giant folding fan: hits like a door and throws the air in front of it. */
    GREATFAN("greatfan", false, Heft.FAN),
    /** Two one-handed blades, one in each hand. */
    TWIN("twin", true, Heft.BLADE),
    /** Axe and hammer (Kabutowari): slow, and nothing stands in the way of it. */
    HAMMER("hammer", false, Heft.GREAT),
    /** Samehada: it shaves, and eats the chakra of whatever it touches. */
    SHARK("shark", true, Heft.GREAT);

    /** What a weapon weighs in the hand: which sounds it makes, how hard it lands, how much strength it asks ({@link WeaponFeel}). */
    public enum Heft {
        LIGHT, BLADE, GREAT, POLE, BLUNT, CHAIN, FAN
    }

    private final String name;
    private final boolean cuts;
    private final Heft heft;
    private final ResourceLocation style;
    private final ResourceLocation stance;

    Moveset(String name, boolean cuts, Heft heft) {
        this.name = name;
        this.cuts = cuts;
        this.heft = heft;
        this.style = Noirm.id("weapon_" + name);
        this.stance = Noirm.id("stance_" + name);
    }

    /** Short name, e.g. {@code kunai}. */
    public String key() {
        return name;
    }

    /** True for edged weapons (they cut and bleed, see {@code Gore}); false for blunt ones (staff, tonfa, fan). */
    public boolean cuts() {
        return cuts;
    }

    public Heft heft() {
        return heft;
    }

    /** True if it fills both hands (nothing else can be held with it). */
    public boolean bothHands() {
        return heft == Heft.GREAT || heft == Heft.POLE || heft == Heft.CHAIN || this == KATANA || this == GREATFAN;
    }

    /** True if one weapon item is a pair, one for each hand. */
    public boolean pair() {
        return this == TONFA || this == CLAWS || this == SAI;
    }

    /** The moveset called {@code key} ({@code "katana"}…), or null. */
    public static Moveset byKey(String key) {
        for (Moveset moveset : values()) {
            if (moveset.name.equals(key)) {
                return moveset;
            }
        }
        return null;
    }

    /** The combat style it fights with, e.g. {@code noirm:weapon_kunai}. */
    public ResourceLocation style() {
        return style;
    }

    /** The looping stance animation, e.g. {@code noirm:stance_kunai}. */
    public ResourceLocation stance() {
        return stance;
    }
}
