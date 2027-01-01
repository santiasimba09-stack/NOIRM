package com.noirm.client.creator;

import com.noirm.client.LookPictures.Shot;
import com.noirm.creator.HairStyles;
import com.noirm.creator.PlayerLook;
import com.noirm.creator.PlayerLook.Dial;
import com.noirm.creator.PlayerLook.Slot;
import com.noirm.creator.PlayerLook.Tone;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** What can be changed about a look: six sections, each a few parts, each part its pictures, sliders and colours. */
final class Parts {
    /** Where the big view stands for a part: how close, at what height (0 the soles, 1 the top of the head), turned how far. */
    record View(float zoom, float at, float yaw) {}

    /**
     * One part. {@code slots} each get a grid of pictures (or, for scars, paint and tattoos, up to three of the same list).
     */
    record Part(String key, View view, Slot[] slots, Dial[] dials, Tone[] tones, boolean three) {
        Part {
            slots = slots == null ? new Slot[0] : slots;
            dials = dials == null ? new Dial[0] : dials;
            tones = tones == null ? new Tone[0] : tones;
        }

        boolean height() {
            return key.equals("build");
        }
    }

    enum Section {
        FACE("face"), EYES("eyes"), HAIR("hair"), BODY("body"), MARKS("marks"), WORN("worn"), MOVES("moves");

        final String key;
        final List<Part> parts = new ArrayList<>();

        Section(String key) {
            this.key = key;
        }

        static {
            fill();
        }
    }

    private static final View HEAD = new View(1.95f, 0.86f, 16f);
    private static final View CLOSE = new View(2.75f, 0.885f, 0f);
    private static final View HAIR = new View(1.65f, 0.80f, 32f);
    private static final View WHOLE = new View(1f, 0.5f, 20f);
    private static final View STANDS = new View(1f, 0.5f, 34f);
    private static final View RUNS = new View(1f, 0.5f, 62f);
    private static final View CHEST = new View(1.4f, 0.66f, 14f);

    private static Slot[] s(Slot... slots) {
        return slots;
    }

    private static Dial[] d(Dial... dials) {
        return dials;
    }

    private static Tone[] t(Tone... tones) {
        return tones;
    }

    private static void part(Section in, String key, View view, Slot[] slots, Dial[] dials, Tone... tones) {
        in.parts.add(new Part(key, view, slots, dials, tones, false));
    }

    private static void fill() {
        part(Section.FACE, "skin", HEAD, null, null, Tone.SKIN);
        part(Section.FACE, "jaw", HEAD, s(Slot.JAW), null);
        part(Section.FACE, "nose", CLOSE, s(Slot.NOSE), d(Dial.NOSE_HEIGHT));
        part(Section.FACE, "mouth", CLOSE, s(Slot.MOUTH, Slot.LIPS), d(Dial.MOUTH_HEIGHT), Tone.LIPS);
        part(Section.FACE, "expression", HEAD, s(Slot.EXPRESSION), null);
        part(Section.FACE, "age", HEAD, s(Slot.AGE), null);
        part(Section.FACE, "beard", HEAD, s(Slot.BEARD), null);

        part(Section.EYES, "eyes", CLOSE, s(Slot.EYES), d(Dial.EYE_SIZE, Dial.EYE_HEIGHT, Dial.EYE_SPACE));
        part(Section.EYES, "colour", CLOSE, null, null, Tone.EYE);
        part(Section.EYES, "iris", CLOSE, s(Slot.IRIS, Slot.PUPIL), null);
        part(Section.EYES, "odd_eye", CLOSE, s(Slot.ODD_EYE, Slot.EYE_WHITE), null, Tone.EYE2);
        part(Section.EYES, "brows", CLOSE, s(Slot.BROWS, Slot.BROW_COLOUR), null, Tone.BROW);
        part(Section.EYES, "lashes", CLOSE, s(Slot.LASHES), null);
        part(Section.EYES, "around", CLOSE, s(Slot.EYE_DETAIL), null);

        part(Section.HAIR, "style", HAIR, s(Slot.HAIR), d(Dial.HAIR_LENGTH));
        part(Section.HAIR, "colour", HAIR, null, null, Tone.HAIR);
        part(Section.HAIR, "fringe", HEAD, s(Slot.HAIR_FRINGE), null);
        part(Section.HAIR, "volume", HAIR, s(Slot.HAIR_VOLUME), null);
        part(Section.HAIR, "dye", HAIR, s(Slot.HAIR_DYE), null, Tone.HAIR2);
        part(Section.HAIR, "ornament", HAIR, s(Slot.ORNAMENT), null, Tone.ORNAMENT);

        Section.BODY.parts.add(new Part("build", WHOLE, s(Slot.FRAME, Slot.BODY), d(Dial.WIDTH, Dial.MUSCLE), null, false));
        Section.BODY.parts.add(new Part("underwear", WHOLE, s(Slot.UNDERWEAR), null, t(Tone.UNDERWEAR), false));
        part(Section.BODY, "nails", WHOLE, s(Slot.NAILS), null, Tone.NAILS);

        Section.MARKS.parts.add(new Part("scars", CHEST, s(Slot.SCAR, Slot.SCAR2, Slot.SCAR3), null, null, true));
        Section.MARKS.parts.add(new Part("paint", HEAD, s(Slot.FACE_PAINT, Slot.FACE_PAINT2, Slot.FACE_PAINT3), null, t(Tone.PAINT), true));
        Section.MARKS.parts.add(new Part("tattoos", CHEST, s(Slot.TATTOO, Slot.TATTOO2, Slot.TATTOO3), null, t(Tone.PAINT), true));
        part(Section.MARKS, "marking", HEAD, s(Slot.MARKING), null);
        part(Section.MARKS, "weathering", CHEST, s(Slot.WEATHERING), null);

        part(Section.WORN, "clothes", WHOLE, s(Slot.OUTFIT), null);
        part(Section.WORN, "necklace", CHEST, s(Slot.NECKLACE), null);
        part(Section.WORN, "earrings", HEAD, s(Slot.EARRINGS), null);
        part(Section.WORN, "eyewear", HEAD, s(Slot.EYEWEAR), null);
        part(Section.WORN, "bandages", CHEST, s(Slot.WRAPS, Slot.WRAP_STYLE), null, Tone.WRAP);

        part(Section.MOVES, "stance", STANDS, s(Slot.STANCE), null);
        part(Section.MOVES, "run", RUNS, s(Slot.RUN), null);
    }

    /** The options of these are shown by a small you that moves. */
    static boolean moves(Slot slot) {
        return slot == Slot.STANCE || slot == Slot.RUN || dresses(slot);
    }

    /** These choose the clothes a new character starts in: only when there is one to be made. */
    static boolean dresses(Slot slot) {
        return slot == Slot.OUTFIT || slot == Slot.NECKLACE;
    }

    static boolean dresses(Part part) {
        return part.slots() != null && part.slots().length > 0 && dresses(part.slots()[0]);
    }

    private Parts() {}

    // ------------------------------------------------------------ the pictures

    private static Shot head(float y, float tall, float yaw, float pitch, boolean hair) {
        return new Shot(0, y, tall, yaw, pitch, true, false, hair);
    }

    private static Shot body(float x, float y, float tall, float yaw, float pitch) {
        return new Shot(x, y, tall, yaw, pitch, true, true, false);
    }

    private static final Shot FACE = head(-4.1f, 10.4f, 18, 5, true);
    private static final Shot BARE = head(-4.0f, 9.6f, 16, 4, false);
    private static final Shot EYES = head(-4.25f, 3.5f, 0, 0, false);
    private static final Shot NOSE = head(-2.9f, 4.6f, 24, 0, false);
    private static final Shot MOUTH = head(-1.7f, 3.2f, 0, 0, false);
    private static final Shot HAIRDO = head(-2.9f, 17.5f, 30, 6, true);
    private static final Shot PERSON = new Shot(0, 7.6f, 35.5f, 20, 4, true, true, true);
    private static final Shot BUILD = new Shot(0, 12.2f, 27f, 14, 4, false, true, false);
    private static final Shot TRUNK = body(0, 5.4f, 15.5f, 16, 4);
    private static final Shot BACK = body(0, 5.4f, 15.5f, 180, 4);
    private static final Shot ARM = body(-5f, 6f, 14f, 48, 4);
    private static final Shot LEGS = body(0, 18f, 15f, 24, 6);

    /** How the pictures of a slot are laid out: this many side by side, this tall for their width. */
    record Grid(int columns, float tall) {}

    static Grid grid(Slot slot) {
        return switch (slot) {
            case EYES, IRIS, PUPIL, ODD_EYE, EYE_WHITE, BROWS, BROW_COLOUR, LASHES, EYE_DETAIL -> new Grid(3, 0.52f);
            case MOUTH, LIPS -> new Grid(4, 0.6f);
            case FRAME, UNDERWEAR, BODY -> new Grid(5, 1.62f);
            case STANCE, RUN -> new Grid(3, 1.3f);
            case OUTFIT -> new Grid(4, 1.75f);
            case NECKLACE -> new Grid(4, 1f);
            default -> new Grid(5, 1f);
        };
    }

    private static final Set<String> TRUNK_SCARS = Set.of("chest", "burn", "belly", "chest_claws", "shoulder", "chest_cross", "throat");

    /** The camera that shows what an option changes. */
    static Shot shot(Slot slot, String option) {
        return switch (slot) {
            case EYES, IRIS, PUPIL, ODD_EYE, EYE_WHITE, BROWS, BROW_COLOUR, LASHES, EYE_DETAIL -> EYES;
            case NOSE -> NOSE;
            case MOUTH, LIPS -> MOUTH;
            case HAIR, HAIR_VOLUME, HAIR_DYE, ORNAMENT -> HAIRDO;
            case BODY -> BUILD;
            case FRAME, UNDERWEAR -> PERSON;
            case SCAR, SCAR2, SCAR3 -> option.equals("back") ? BACK : option.equals("arm") ? ARM : TRUNK_SCARS.contains(option) ? TRUNK : BARE;
            case FACE_PAINT, FACE_PAINT2, FACE_PAINT3, MARKING -> BARE;
            case TATTOO, TATTOO2, TATTOO3 -> switch (option) {
                case "back_crest", "spine_marks", "dragon_back", "wings" -> BACK;
                case "leg_bands" -> LEGS;
                case "arm_bands", "flame_sleeve", "shoulder_seal", "number" -> ARM;
                default -> TRUNK;
            };
            case WEATHERING -> TRUNK;
            case WRAPS, WRAP_STYLE -> option.equals("face") ? BARE : option.equals("legs") ? LEGS : option.equals("arms") ? ARM : PERSON;
            case NAILS -> option.equals("feet") ? body(0, 21.6f, 7f, 18, 32) : body(-6, 9.6f, 7f, 24, 4);
            case EARRINGS -> head(-2.8f, 8f, 58, 2, false);
            default -> FACE;
        };
    }

    /** The options worth showing: not the retired hairstyles, and the calm ones first. */
    static List<Integer> options(Slot slot) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < slot.size(); i++) {
            if (slot != Slot.HAIR || HairStyles.listed(slot.option(i))) {
                out.add(i);
            }
        }
        if (slot == Slot.HAIR) {
            out.sort(java.util.Comparator.comparing(i -> !HairStyles.CALM.contains(slot.option(i)))); // keeps the order within each half
        }
        return out;
    }

    /** {@code look} with one thing changed, as a click on the picture would. */
    static PlayerLook with(PlayerLook look, Slot slot, int option) {
        PlayerLook to = look.copy();
        if (slot == Slot.BODY) {
            to.setBuild(option);
        } else {
            to.set(slot, option);
        }
        return to;
    }

    /** {@link #with}, and whatever it takes for the picture to show a difference (a wrap for how it is wrapped). */
    static PlayerLook picture(PlayerLook look, Slot slot, int option) {
        PlayerLook to = with(look, slot, option);
        switch (slot) {
            case WRAP_STYLE -> {
                if (to.get(Slot.WRAPS) == 0) {
                    to.set(Slot.WRAPS, Slot.WRAPS.indexOf("body"));
                }
            }
            case BODY -> to.set(Slot.WRAPS, 0);
            case HAIR_VOLUME, HAIR_DYE, ORNAMENT, HAIR_FRINGE -> {
                if (to.id(Slot.HAIR).equals("none")) {
                    to.set(Slot.HAIR, Slot.HAIR.indexOf("messy"));
                }
            }
            default -> { }
        }
        return to;
    }
}
