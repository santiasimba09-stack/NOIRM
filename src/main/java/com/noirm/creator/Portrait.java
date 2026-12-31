package com.noirm.creator;

import java.util.ArrayList;
import java.util.List;

/**
 * What somebody's skin is painted from: the part images under their face, the face itself, and what lies over it. Made from a player's
 * {@link PlayerLook} or a ninja's look key by {@link LookLayers}, painted by {@link SkinPaint}. No client code, so the game tests can
 * check and paint anybody.
 */
public final class Portrait {
    /** Which tones a part's grays become ({@link Tones}); RAW parts have their own colours. */
    public enum Ink { SKIN, HAIR, CLOTH, RAW }

    /** Where a part goes in the face: under the eyes, across them (a scar: over the lids and brows, not over the eyeball) or on top. */
    public enum Place { UNDER, ACROSS, OVER }

    /**
     * One part image ({@code textures/entity/look/<part>.png}, clothes: {@code textures/entity/<part>.png}); mirrored puts it on the other side
     * of the body. Sleeves and trouser legs end at {@code arm} and {@code leg} model pixels from their top, with a hem. {@code given}: its picture, if it is not one of the files.
     */
    public record Layer(String part, Ink ink, int color, boolean mirrored, Place place, float arm, float leg, int pattern, int patternColor, SkinPaint.Part given) {
        public Layer(String part, Ink ink, int color, boolean mirrored, Place place) {
            this(part, ink, color, mirrored, place, 99f, 99f, 0, 0, null);
        }
    }

    public final List<Layer> layers = new ArrayList<>();
    public final FacePaint.Face face = new FacePaint.Face();
    public int skin = 0xE8BC98;
    public int hairColor = 0x2B1D16;
    /** Hairstyle ("none": bald) and fringe ("own": its own), for the hair's shadow on the face and the scalp below it. */
    public String hair = "none";
    public String fringe = "own";
    public float volume = 1f;
    public float length = 1f;
    public boolean hairMirrored;

    Portrait skin(String part) {
        return add(part, Ink.SKIN, skin, false, Place.UNDER);
    }

    Portrait cloth(String part, int color) {
        return add(part, Ink.CLOTH, color, false, Place.UNDER);
    }

    Portrait raw(String part) {
        return add(part, Ink.RAW, -1, false, Place.UNDER);
    }

    Portrait add(String part, Ink ink, int color, boolean mirrored, Place place) {
        layers.add(new Layer(part, ink, color, mirrored, place));
        return this;
    }

    /** Puts clothes on, in the order given (bottom first): what of them lies on the skin. */
    public Portrait dress(List<com.noirm.wear.Worn> clothes, java.util.function.Function<com.noirm.wear.Worn, SkinPaint.Part> crests) {
        for (com.noirm.wear.Worn worn : clothes) {
            com.noirm.wear.Garment g = worn.garment();
            Place place = g.slot() == com.noirm.wear.WearSlot.FACE || g.slot() == com.noirm.wear.WearSlot.FOREHEAD ? Place.OVER : Place.UNDER;
            for (int i = 0; i < g.skin().length(); i++) {
                char channel = g.skin().charAt(i);
                layers.add(new Layer("wear/" + g.id() + "_s" + channel, channel == 'r' ? Ink.RAW : Ink.CLOTH, channel == 'r' ? -1 : worn.colour(channel), false, place,
                        worn.limb(g.sleeve()), worn.limb(g.leg()), channel == '0' ? worn.pattern() : 0, worn.patternColour(), null));
            }
            SkinPaint.Part crest = worn.crest().isEmpty() ? null : crests.apply(worn);
            if (crest != null) {
                layers.add(new Layer("crest", Ink.RAW, -1, false, place, 99f, 99f, 0, 0, crest));
            }
        }
        return this;
    }
}
