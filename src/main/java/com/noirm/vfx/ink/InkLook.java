package com.noirm.vfx.ink;

import com.noirm.clan.Nature;

/** What a drawn jutsu is made of (docs/WAVE_CHAKRA_LOOKS.md); its colours are {@code client/ink/InkLooks}. The order is sent: add at the end. */
public enum InkLook {
    FIRE, BLACK_FIRE, WATER, LIGHTNING, BLACK_LIGHTNING, PURPLE_LIGHTNING, WIND, EARTH, MUD, ICE, LAVA, STORM, BOIL, EXPLOSION, SCORCH, DUST, IRON_SAND, GOLD, SAND,
    WOOD, SHADOW, YIN, YANG, YIN_YANG, CHAKRA, SMOKE, STEAM, POISON, HEAL, CLAY, BLOOD, LEAVES, HAZE, WHITE, RED_LIGHTNING, BLUE_FIRE, BEAST,
    /** Chakra, or smoke, in the colour of {@link Ink#edge}. */ COLOR,
    /** Acid mist. */ ACID,
    /** The red light of a great barrier. */ BARRIER,
    /** The violet one. */ VIOLET,
    /** Chains of the Uzumaki. */ CHAINS,
    /** A cloud of insects; bees. */ BUGS, BEES,
    /** The inside of a toad. */ FLESH,
    /** Toad oil. */ OIL,
    /** Hair, in the colour of {@link Ink#edge}. */ HAIR,
    /** Bare bone. */ BONE,
    /** Black ink on the ground. */ WRITING;

    /** The look closest to a palette of the older effects ({@code Vfx.Palette}): its nature's, or plain chakra of its colour. */
    public static InkLook of(com.noirm.vfx.Vfx.Palette palette) {
        for (Nature nature : Nature.values()) {
            if (com.noirm.vfx.Vfx.palette(nature).mid() == palette.mid()) {
                return of(nature);
            }
        }
        return palette.mid() == com.noirm.vfx.Vfx.NEUTRAL.mid() || palette.mid() == 0x7FC8FF ? CHAKRA : COLOR;
    }

    /** The look of a nature's jutsu; none: plain chakra. */
    public static InkLook of(Nature nature) {
        if (nature == null) {
            return CHAKRA;
        }
        return switch (nature) {
            case FIRE -> FIRE;
            case WATER -> WATER;
            case WIND -> WIND;
            case EARTH -> EARTH;
            case LIGHTNING -> LIGHTNING;
            case WOOD -> WOOD;
            case ICE -> ICE;
            case LAVA -> LAVA;
            case STORM -> STORM;
            case BOIL -> BOIL;
            case EXPLOSION -> EXPLOSION;
            case MAGNET -> IRON_SAND;
            case SCORCH -> SCORCH;
            case DUST -> DUST;
            case YIN -> YIN;
            case YANG -> YANG;
            case YIN_YANG -> YIN_YANG;
        };
    }
}
