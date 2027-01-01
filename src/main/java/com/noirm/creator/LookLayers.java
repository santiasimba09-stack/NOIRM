package com.noirm.creator;

import com.noirm.creator.PlayerLook.Dial;
import com.noirm.creator.PlayerLook.Slot;
import com.noirm.creator.PlayerLook.Tone;
import com.noirm.creator.Portrait.Ink;
import com.noirm.creator.Portrait.Place;
import com.noirm.entity.NinjaLook;

import java.util.Set;

/**
 * Which part images somebody's skin is built from, bottom to top, and what their face is like: a {@link Portrait} from a player's
 * {@link PlayerLook} or from a ninja's decoded look key. The parts are drawn by {@code tools/skingen/gen_look.py}; this class has no
 * client code so the game tests can check that every choice has its art.
 */
public final class LookLayers {
    /** Marks that are part of the skin and take its colour; the others are painted in their own. */
    private static final Set<String> SKIN_MARKS = Set.of("whiskers", "tear_lines", "freckles", "heavy_freckles", "mole", "two_moles", "cracks", "cheek_stitches", "scales");
    /** Which eye a worn thing covers, as drawn: their left. */
    private static final Set<String> COVERS_EYE = Set.of("eyepatch", "bandaged_eye");
    /** Scars of the head: they run across the lids and brows. */
    private static final Set<String> BODY_SCARS = Set.of("burn", "chest", "back", "belly", "chest_claws", "shoulder", "arm", "chest_cross", "throat");

    private LookLayers() {}

    // ------------------------------------------------------------ players

    public static Portrait portrait(PlayerLook look) {
        Portrait out = new Portrait();
        out.skin = look.color(Tone.SKIN);
        out.hairColor = look.color(Tone.HAIR);
        out.hair = look.id(Slot.HAIR);
        out.fringe = look.id(Slot.HAIR_FRINGE);
        out.volume = PlayerLook.volumeScale(look.get(Slot.HAIR_VOLUME));
        out.length = PlayerLook.lengthScale(look.dial(Dial.HAIR_LENGTH));
        out.hairMirrored = look.mirrored(Slot.HAIR);

        boolean woman = look.id(Slot.FRAME).equals("feminine");
        out.skin("head_" + look.id(Slot.JAW)).skin("body_" + (woman ? "f" : "m") + look.strength());
        int paint = look.color(Tone.PAINT);
        for (Slot slot : new Slot[] {Slot.TATTOO, Slot.TATTOO2, Slot.TATTOO3}) { // ink in the skin, under grime and scars
            if (look.get(slot) > 0) {
                out.add("tattoo_" + look.id(slot), Ink.CLOTH, paint, look.mirrored(slot), Place.UNDER);
            }
        }
        if (look.get(Slot.WEATHERING) > 0) {
            out.raw("weather_" + look.id(Slot.WEATHERING));
        }
        if (look.get(Slot.MARKING) > 0) {
            mark(out, look.id(Slot.MARKING), look.mirrored(Slot.MARKING));
        }
        for (Slot slot : new Slot[] {Slot.SCAR, Slot.SCAR2, Slot.SCAR3}) {
            if (look.get(slot) > 0) {
                scar(out, look.id(slot), look.mirrored(slot));
            }
        }
        for (Slot slot : new Slot[] {Slot.FACE_PAINT, Slot.FACE_PAINT2, Slot.FACE_PAINT3}) {
            if (look.get(slot) > 0) {
                out.add("paint_" + look.id(slot), Ink.CLOTH, paint, look.mirrored(slot), Place.UNDER);
            }
        }
        String nails = look.id(Slot.NAILS);
        if (nails.equals("hands") || nails.equals("both")) {
            out.cloth("nails_hands", look.color(Tone.NAILS));
        }
        if (nails.equals("feet") || nails.equals("both")) {
            out.cloth("nails_feet", look.color(Tone.NAILS));
        }
        // No clothes: characters start in their underwear, and clothes are gear worn on top.
        out.cloth("under_" + look.id(Slot.UNDERWEAR), look.color(Tone.UNDERWEAR));
        if (woman) { // always a top
            out.cloth(look.id(Slot.UNDERWEAR).equals("bindings") ? "under_bindings_top" : "under_top", look.color(Tone.UNDERWEAR));
        }
        String beard = look.id(Slot.BEARD);
        if (!beard.equals("none")) {
            out.add("beard_" + beard, Ink.HAIR, out.hairColor, false, Place.OVER);
            if (beard.equals("long")) {
                out.add("beard_long_chest", Ink.HAIR, out.hairColor, false, Place.OVER);
            }
        }
        String wraps = look.id(Slot.WRAPS);
        String how = "_" + look.id(Slot.WRAP_STYLE);
        int bandage = look.color(Tone.WRAP);
        boolean all = wraps.equals("all");
        if (all || wraps.equals("body") || wraps.equals("both") || wraps.equals("legs")) {
            out.cloth("wrap_legs" + how, bandage);
        }
        if (all || wraps.equals("body") || wraps.equals("chest")) {
            out.cloth("wrap_chest" + how, bandage);
        }
        if (all || wraps.equals("body") || wraps.equals("both") || wraps.equals("arms")) {
            out.cloth("wrap_arms" + how, bandage);
        }
        if (all || wraps.equals("face")) {
            out.add("wrap_face" + how, Ink.CLOTH, bandage, false, Place.OVER);
        }
        if (look.get(Slot.EARRINGS) > 0) {
            out.raw("ear_" + look.id(Slot.EARRINGS));
        }

        FacePaint.Face face = out.face;
        face.skin = Tones.skin(out.skin);
        int[] own = Tones.iris(look.color(Tone.EYE));
        int[] other = Tones.iris(look.color(Tone.EYE2));
        String odd = look.id(Slot.ODD_EYE);
        face.irisRight = odd.equals("right") ? other : own;
        face.irisLeft = odd.equals("left") ? other : own;
        String white = look.id(Slot.EYE_WHITE);
        boolean one = white.startsWith("one_"), right = look.mirrored(Slot.EYE_WHITE);
        int tint = FacePaint.white(one ? white.substring(4) : white);
        face.whiteRight = one && !right ? FacePaint.WHITE : tint;
        face.whiteLeft = one && right ? FacePaint.WHITE : tint;
        face.brow = Tones.hair(look.id(Slot.BROW_COLOUR).equals("own") ? look.color(Tone.BROW) : out.hairColor);
        face.eyes = look.id(Slot.EYES);
        face.brows = look.id(Slot.BROWS);
        face.nose = look.id(Slot.NOSE);
        face.mouth = look.id(Slot.MOUTH);
        face.expression = look.id(Slot.EXPRESSION);
        face.pupil = look.id(Slot.PUPIL);
        face.pattern = look.id(Slot.IRIS);
        face.lashes = look.id(Slot.LASHES);
        face.detail = look.id(Slot.EYE_DETAIL);
        face.age = look.id(Slot.AGE);
        face.lips = look.id(Slot.LIPS).equals("coloured") ? look.color(Tone.LIPS) : -1;
        face.eyeSize = 1f + 0.032f * look.dial(Dial.EYE_SIZE);
        face.eyeHeight = 0.07f * look.dial(Dial.EYE_HEIGHT);
        face.eyeSpace = 0.05f * look.dial(Dial.EYE_SPACE);
        face.noseHeight = 0.07f * look.dial(Dial.NOSE_HEIGHT);
        face.mouthHeight = 0.06f * look.dial(Dial.MOUTH_HEIGHT);

        String eyewear = look.id(Slot.EYEWEAR);
        if (!eyewear.equals("none")) {
            wear(out, eyewear, look.mirrored(Slot.EYEWEAR), bandage);
        }
        return out;
    }

    private static void mark(Portrait out, String mark, boolean mirrored) {
        boolean skin = SKIN_MARKS.contains(mark);
        out.add("mark_" + mark, skin ? Ink.SKIN : Ink.RAW, skin ? out.skin : -1, mirrored, Place.UNDER);
    }

    private static void scar(Portrait out, String scar, boolean mirrored) {
        out.add("scar_" + scar, Ink.SKIN, out.skin, mirrored, BODY_SCARS.contains(scar) ? Place.UNDER : Place.ACROSS);
    }

    private static void wear(Portrait out, String what, boolean mirrored, int bandage) {
        boolean cloth = what.equals("bandaged_eye") || what.equals("blindfold");
        if (what.equals("blindfold")) {
            out.face.noRight = out.face.noLeft = true;
        }
        out.add("wear_" + what, cloth ? Ink.CLOTH : Ink.RAW, cloth ? bandage : -1, mirrored, Place.OVER);
        if (COVERS_EYE.contains(what)) {
            out.face.noRight |= mirrored;
            out.face.noLeft |= !mirrored;
        }
    }

    // ------------------------------------------------------------ ninja and villagers

    public static Portrait portrait(NinjaLook.Features f) {
        Portrait out = new Portrait();
        out.skin = f.color("skin");
        out.hairColor = f.color("hair_color");
        out.hair = f.get("hair_style");
        out.fringe = f.or("fringe", "own");
        out.skin("head_" + f.or("jaw", "soft")).skin("body_" + (f.get("frame").equals("feminine") ? "f" : "m") + f.or("strength", "1"));
        if (!f.or("scruff", "none").equals("none")) {
            out.raw("weather_" + f.get("scruff"));
        }
        String mark = f.get("mark");
        if (mark.startsWith("scar_")) {
            scar(out, mark.substring(5), false);
        } else if (!mark.isEmpty() && !mark.equals("none")) {
            mark(out, mark, false);
        }
        out.cloth("shirt_" + f.get("shirt"), f.color("shirt_color"));
        out.cloth("pants_" + f.get("pants"), f.color("pants_color"));
        String how = "_" + f.or("wrap_style", "clean");
        if ((f.wraps() & 1) != 0) {
            out.cloth("wrap_legs" + how, Tone.WRAP.palette()[0]);
        }
        if ((f.wraps() & 2) != 0) {
            out.cloth("wrap_arms" + how, Tone.WRAP.palette()[0]);
        }
        out.raw("sandals");
        String beard = f.or("beard", "none");
        if (!beard.equals("none")) {
            out.add("beard_" + beard, Ink.HAIR, out.hairColor, false, Place.OVER);
        }
        if (!f.or("earrings", "none").equals("none")) {
            out.raw("ear_" + f.get("earrings"));
        }

        FacePaint.Face face = out.face;
        face.skin = Tones.skin(out.skin);
        face.irisRight = Tones.iris(f.color("eye_color"));
        face.irisLeft = face.irisRight;
        face.brow = Tones.hair(out.hairColor);
        face.eyes = f.get("eyes");
        face.brows = f.get("brows");
        face.nose = f.or("nose", "straight");
        face.mouth = f.or("mouth", "neutral");
        face.expression = f.or("expression", "calm");
        face.pupil = f.or("pupil", "round");
        face.pattern = f.or("iris", "plain");
        face.lashes = f.or("lashes", "plain");
        face.age = f.or("age", "adult");
        face.detail = f.or("detail", "none");

        String accessory = f.get("accessory");
        switch (accessory) {
            case "", "none" -> { }
            case "glasses" -> wear(out, "round_glasses", false, 0);
            case "shades" -> wear(out, "shades", false, 0);
            case "eyepatch" -> wear(out, "eyepatch", false, 0);
            case "mask" -> out.add("acc_mask", Ink.CLOTH, f.color("accessory_color"), false, Place.OVER);
            case "copy_face" -> { // the borrowed eye, never shut off, under its scar
                scar(out, "eye", false);
                out.add("acc_copy_mask", Ink.RAW, -1, false, Place.OVER);
                face.restLeft = FacePaint.Kind.TOMOE_3;
            }
            case "spiral_mask" -> {
                out.add("acc_spiral_mask", Ink.RAW, -1, false, Place.OVER);
                face.noLeft = true;
                face.seenThrough = true;
            }
            default -> out.add("acc_" + accessory, Ink.CLOTH, Tone.WRAP.palette()[0], false, Place.OVER);
        }
        return out;
    }
}
