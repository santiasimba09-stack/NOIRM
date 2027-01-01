package com.noirm.creator;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Paints eyes, brows, nose and mouth onto the front of a head, in flat shapes like a manga cel: a long pointed eye under a heavy
 * lid, an iris cut by it, a brow, a hard little shadow for the nose. The shapes come from {@code assets/noirm/face/shapes.json}.
 *
 * <p>The face is painted by the game and not stored as pictures because it is alive ({@link Mood}): the same shapes close for a
 * blink, look aside, shout or grit their teeth. No client code, so the game tests can paint every face.
 */
public final class FacePaint {
    /** Pixels per model pixel of a whole skin, and how many the front of the head is across. */
    public static final int P = 8;
    public static final int SIZE = 8 * P;

    private static final int INK = 0x0E0A0E;
    static final int WHITE = 0xF7F3EE;
    private static final int TEETH = 0xF1E9DB;
    private static final int THROAT = 0x5A1C20;
    private static final float[] UPPER_X = {-1.0f, -0.60f, 0.06f, 0.66f, 1.0f};
    private static final float[] LOWER_X = {-1.0f, -0.72f, -0.20f, 0.50f, 1.0f};

    /** What an eye shows: its own colour, or a power. */
    public enum Kind {
        OWN, TOMOE_1, TOMOE_2, TOMOE_3, MANGEKYO, WHITE_EYE, RINGS, RINGS_TOMOE, SAGE;

        boolean red() {
            return this == TOMOE_1 || this == TOMOE_2 || this == TOMOE_3 || this == MANGEKYO;
        }

        boolean ringed() {
            return this == RINGS || this == RINGS_TOMOE;
        }
    }

    /** What a mouth is doing. */
    public enum Mouth { REST, TALK, SHOUT, GRIT, HURT }

    /**
     * How a face feels right now.
     *
     * @param lids  how open the eyes are: 1 as drawn, 0 shut
     * @param lookX where the eyes look, in skin pixels: to the picture's right
     * @param lookY and down
     * @param brow  -1 worried to 1 angry
     * @param lift  brows up (1) or down
     */
    public record Mood(float lids, int lookX, int lookY, float brow, float lift, Mouth mouth, Kind right, Kind left) {
        public static final Mood CALM = new Mood(1f, 0, 0, 0f, 0f, Mouth.REST, Kind.OWN, Kind.OWN);
    }

    /** What somebody's face is made of. Colours are tones ({@link Tones}). */
    public static final class Face {
        public int[] skin = Tones.skin(0xE8BC98);
        /** Their right eye (the picture's left) and their left one: {@link Tones#iris}. */
        public int[] irisRight = Tones.iris(0x3A2A22);
        public int[] irisLeft = irisRight;
        public int[] brow = Tones.hair(0x2B1D16);
        public String eyes = "round";
        public String brows = "thick";
        public String nose = "straight";
        public String mouth = "neutral";
        public String expression = "calm";
        public String pupil = "round";
        public String pattern = "plain";
        public String lashes = "plain";
        public String detail = "none";
        public String age = "adult";
        /** Lip colour, or -1 for none. */
        public int lips = -1;
        /** The sliders, 0 in the middle: eye size (a factor), then moves in model pixels. */
        public float eyeSize = 1f;
        public float eyeHeight;
        public float eyeSpace;
        public float noseHeight;
        public float mouthHeight;
        /** The white of each eye ({@link #white}). */
        public int whiteRight = WHITE;
        public int whiteLeft = WHITE;
        /** An eye that shows something else even when nothing is awake. */
        public Kind restRight = Kind.OWN;
        public Kind restLeft = Kind.OWN;
        /** An eye that something covers: not painted. */
        public boolean noRight;
        public boolean noLeft;
        /** A mask with a hole to look out of: their eye shows through what lies over the face. */
        public boolean seenThrough;
    }

    /** One eye as it is right now, in model pixels on the front of the head (x 0..8 from the picture's left, y down). */
    public record Opening(float[] upper, float[] lower, float x, float y, float r, float half, float tall, float centreX, float centreY, float tilt) {
        /** The hole between the lids, as (x, y) pairs. */
        public float[] outline() {
            float[] out = new float[20];
            System.arraycopy(upper, 0, out, 0, 10);
            for (int i = 0; i < 5; i++) {
                out[10 + i * 2] = lower[8 - i * 2];
                out[11 + i * 2] = lower[9 - i * 2];
            }
            return out;
        }
    }

    private static final ThreadLocal<Cel> CANVAS = ThreadLocal.withInitial(() -> new Cel(SIZE, SIZE, P));

    private FacePaint() {}

    // ------------------------------------------------------------ the shapes

    private static final String FILE = "/assets/noirm/face/shapes.json";
    private static JsonObject shapes;
    private static final Map<String, Map<String, float[]>> TABLES = new HashMap<>();

    /** Every shape of a kind ("eyes", "brows", "noses", "mouths"): its numbers by name. */
    static synchronized Map<String, float[]> shape(String kind, String id) {
        String key = kind + "/" + id;
        Map<String, float[]> found = TABLES.get(key);
        if (found == null) {
            JsonObject all = shapes().getAsJsonObject(kind);
            found = new HashMap<>();
            read(shapes().getAsJsonObject(switch (kind) {
                case "eyes" -> "eye_defaults";
                case "brows" -> "brow_defaults";
                default -> "";
            }), found);
            read(all.getAsJsonObject(all.has(id) ? id : all.keySet().iterator().next()), found);
            TABLES.put(key, found);
        }
        return found;
    }

    public static boolean has(String kind, String id) {
        return shapes().getAsJsonObject(kind).has(id);
    }

    private static void read(JsonObject from, Map<String, float[]> to) {
        if (from == null) {
            return;
        }
        for (Map.Entry<String, JsonElement> e : from.entrySet()) {
            if (e.getValue() instanceof JsonArray list) {
                float[] values = new float[list.size()];
                for (int i = 0; i < values.length; i++) {
                    values[i] = list.get(i).getAsFloat();
                }
                to.put(e.getKey(), values);
            } else {
                to.put(e.getKey(), new float[] {e.getValue().getAsFloat()});
            }
        }
    }

    private static float number(Map<String, float[]> shape, String key, float otherwise) {
        float[] found = shape.get(key);
        return found == null ? otherwise : found[0];
    }

    private static synchronized JsonObject shapes() {
        if (shapes == null) {
            try (InputStream in = FacePaint.class.getResourceAsStream(FILE)) {
                shapes = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception e) {
                throw new IllegalStateException("Could not read " + FILE, e);
            }
        }
        return shapes;
    }

    /** Takes a new version of the shapes (resource reload). */
    public static synchronized void reload(JsonObject changed) {
        shapes = changed;
        TABLES.clear();
    }

    /** The white of an eye, which needn't be white. */
    static int white(String id) {
        return switch (id) {
            case "ivory" -> 0xEFE2BE;
            case "grey" -> 0x9AA0AA;
            case "red" -> 0xB02A30;
            case "black" -> 0x17131C;
            default -> WHITE;
        };
    }

    /** Eyes that are always shut open when it gets serious: when a power wakes in them or they get angry. */
    private static String eyes(Face face, Mood mood, Kind kind) {
        return face.eyes.equals("closed") && (kind != Kind.OWN || mood.brow > 0.55f) ? "fox" : face.eyes;
    }

    // ------------------------------------------------------------ the face

    /** Paints the features over a face that so far is only skin ({@code picture}: SIZE × SIZE, ARGB). */
    public static void paint(int[] picture, Face face, Mood mood) {
        Cel cel = CANVAS.get();
        cel.base(picture);
        if (face.age.equals("older")) {
            wrinkles(cel, face);
        }
        if (!face.noRight) {
            eye(cel, face, mood, -1);
        }
        if (!face.noLeft) {
            eye(cel, face, mood, 1);
        }
        nose(cel, face);
        mouth(cel, face, mood);
        cel.finish(picture);
    }

    /** What the expression chosen in the creator adds to a mood: brow, lift, lids, the mouth's curve and one raised corner. */
    private static float[] resting(String expression) {
        return switch (expression) {
            case "smirk" -> new float[] {0.05f, 0.05f, 0.96f, -0.03f, 0.22f};
            case "angry" -> new float[] {0.75f, -0.35f, 0.92f, 0.08f, 0f};
            case "sad" -> new float[] {-0.80f, 0.10f, 0.92f, 0.12f, 0f};
            case "bored" -> new float[] {-0.05f, -0.10f, 0.70f, 0.04f, 0f};
            case "cheerful" -> new float[] {-0.15f, 0.55f, 0.98f, -0.13f, 0f};
            case "sleepy" -> new float[] {-0.15f, 0.20f, 0.56f, 0.02f, 0f};
            case "cocky" -> new float[] {0.30f, 0.25f, 0.84f, -0.08f, 0.26f};
            case "shy" -> new float[] {-0.45f, 0.30f, 0.88f, 0.03f, 0f};
            case "cold" -> new float[] {0.32f, -0.20f, 0.78f, 0.03f, 0f};
            case "fierce" -> new float[] {1.05f, -0.40f, 1.06f, 0.05f, 0f};
            default -> new float[] {0f, 0f, 1f, 0f, 0f};
        };
    }

    /** Where an eye is and what shows of it. side -1 is the picture's left (their right eye), 1 its mirror. */
    public static Opening opening(Face face, Mood mood, int side) {
        return opening(face, mood, side, kind(face, mood, side));
    }

    private static Opening opening(Face face, Mood mood, int side, Kind kind) {
        return opening(face, mood, side, kind, eyes(face, mood, kind));
    }

    private static Opening opening(Face face, Mood mood, int side, Kind kind, String eyes) {
        Map<String, float[]> s = shape("eyes", eyes);
        float size = face.eyeSize * (face.age.equals("young") ? 1.07f : 1f);
        float half = number(s, "w", 2.7f) / 2f * size;
        float tall = number(s, "h", 1.16f) * size;
        float tilt = number(s, "tilt", 0f);
        float arch = number(s, "arch", 1f);
        float cx = number(s, "x", 2.08f) - face.eyeSpace;
        float cy = number(s, "y", 4.55f) - face.eyeHeight;
        float r = number(s, "r", 0.53f) * size;
        float[] up = s.get("up");
        float[] low = s.get("low");
        float rest = resting(face.expression)[2];
        if (kind != Kind.OWN) { // an eye with a power in it is awake: enough of its pattern has to show
            rest = Math.max(rest, Math.min(1.12f, 1.7f * r / Math.max(0.1f, (low[2] - up[2] * arch) * tall)));
        }
        float open = Math.max(0f, Math.min(1.12f, mood.lids * rest));
        float[] upper = new float[10];
        float[] lower = new float[10];
        for (int i = 0; i < 5; i++) {
            lower[i * 2] = cx + LOWER_X[i] * half;
            lower[i * 2 + 1] = cy + low[i] * tall + LOWER_X[i] * tilt;
        }
        for (int i = 0; i < 5; i++) {
            boolean end = i == 0 || i == 4;
            float x = UPPER_X[i];
            float y = up[i] * (end ? 1f : arch) * tall;
            float under = between(LOWER_X, low, x) * tall;
            upper[i * 2] = cx + x * half;
            upper[i * 2 + 1] = cy + (under + (y - under) * open) + x * tilt;
        }
        float ix = cx + number(s, "look", 0.08f) * half - side * mood.lookX / (float) P;
        float iy = Math.min(cy - 0.02f * tall, cy + 0.1f) + mood.lookY / (float) P;
        if (side > 0) {
            for (int i = 0; i < 5; i++) {
                upper[i * 2] = 8f - upper[i * 2];
                lower[i * 2] = 8f - lower[i * 2];
            }
            return new Opening(upper, lower, 8f - ix, iy, r, half, tall, 8f - cx, cy, tilt);
        }
        return new Opening(upper, lower, ix, iy, r, half, tall, cx, cy, tilt);
    }

    private static float between(float[] xs, float[] ys, float x) {
        for (int i = 1; i < xs.length; i++) {
            if (x <= xs[i]) {
                return ys[i - 1] + (ys[i] - ys[i - 1]) * (x - xs[i - 1]) / (xs[i] - xs[i - 1]);
            }
        }
        return ys[ys.length - 1];
    }

    /** What an eye shows. side -1 is the picture's left (their right eye). */
    public static Kind kind(Face face, Mood mood, int side) {
        Kind kind = side < 0 ? mood.right : mood.left;
        return kind != Kind.OWN ? kind : side < 0 ? face.restRight : face.restLeft;
    }

    /** Draws one eye as if it were the picture's left one; everything goes through {@link Side} to its real place. */
    private record Side(int side) {
        /** (x, y) pairs, mirrored for the other eye. */
        float[] at(float... p) {
            if (side > 0) {
                for (int i = 0; i < p.length; i += 2) {
                    p[i] = 8f - p[i];
                }
            }
            return p;
        }
    }

    private static void eye(Cel cel, Face face, Mood mood, int side) {
        String eyes = eyes(face, mood, kind(face, mood, side));
        Map<String, float[]> s = shape("eyes", eyes);
        Opening real = opening(face, mood, side);
        Opening o = side < 0 ? real : opening(face, new Mood(mood.lids, -mood.lookX, mood.lookY, mood.brow, mood.lift, mood.mouth, mood.right, mood.left), -1, kind(face, mood, side));
        Side to = new Side(side);
        int[] skin = face.skin;
        int ink = Tones.mix(Tones.tone(skin, 5f), INK, 0.6f);
        float[] u = o.upper;
        float[] l = o.lower;
        float cx = o.centreX;
        float w = o.half;
        Opening wide = opening(face, new Mood(1f / resting(face.expression)[2], 0, 0, 0f, 0f, Mouth.REST, Kind.OWN, Kind.OWN), -1, Kind.OWN, eyes);
        float[] f = wide.upper; // the lid when fully open: brows and the shade by the nose stay with it
        Kind kind = kind(face, mood, side);
        boolean shut = o.lower[5] - o.upper[5] < 0.10f;

        // a little shade by the nose, no scowl
        cel.shape(Tones.tone(skin, 2f), null, to.at(f[4], f[5] - 0.30f, cx + 1.10f * w - 0.05f, f[7] - 0.42f, cx + 1.10f * w + 0.16f, f[9] + 0.10f,
                f[8], f[9], f[6], f[7], f[4], f[5]));
        if (kind == Kind.SAGE) { // the pigment around a sage's eyes
            cel.shape(Tones.mix(0xC8501E, Tones.tone(skin, 2f), 0.22f), null, to.at(cx - 1.52f * w, f[1] + 0.02f, f[2] - 0.12f, f[3] - 0.56f, f[4] + 0.05f, f[5] - 0.46f, f[8] + 0.18f, f[9] - 0.12f,
                    wide.lower[6], wide.lower[7] + 0.22f, wide.lower[4], wide.lower[5] + 0.40f, wide.lower[2], wide.lower[3] + 0.40f));
        }
        detailUnder(cel, face, wide, to);
        if (o.upper[5] > f[5] + 0.06f) { // the lid has come down: its own skin, a touch darker
            cel.shape(Tones.tone(skin, 1.45f), null, to.at(concat(f, reversed(u))));
        }
        if (!shut) {
            float[] hole = real.outline();
            boolean[] clip = cel.mask(hole);
            iris(cel, face, kind, real, clip, side);
            // the lid's own shadow on the eye
            cel.shape(Tones.mix(Tones.tone(skin, 3f), ink, 0.35f), clip, to.at(u[0], u[1], u[2], u[3], u[4], u[5], u[6], u[7], u[8], u[9],
                    u[8], u[9], u[6], u[7] + 0.12f, u[4], u[5] + 0.16f, u[2], u[3] + 0.13f, u[0], u[1]));
            float shine = real.r / 0.53f;
            cel.ellipse(0xFFFFFF, clip, real.x - 0.15f * shine, real.y - real.r * 0.30f, 0.105f * shine, 0.115f * shine); // the light is one for both eyes
        }
        // the upper line: heavy, tapering into the outer point (the owner's rule: nothing black runs on past the eye)
        float lash = number(s, "lash", 0.30f) * (face.lashes.equals("thick") ? 1.4f : 1f) * (shut ? 0.62f : 1f);
        cel.shape(ink, null, to.at(cx - 1.08f * w, u[1] - 0.07f * o.tall, u[2] - 0.10f, u[3] - lash, u[4], u[5] - lash * 0.80f, u[6], u[7] - lash * 0.62f,
                u[8] + 0.13f, u[9] + 0.05f, u[8], u[9], u[6], u[7], u[4], u[5], u[2], u[3], u[0], u[1]));
        if (face.lashes.equals("long") || face.lashes.equals("thick")) {
            cel.shape(ink, null, to.at(u[0] + 0.05f, u[1] + 0.02f, u[0] - 0.42f, u[1] - 0.34f, u[0] + 0.25f, u[1] - 0.20f));
            cel.shape(ink, null, to.at(u[2] - 0.25f, u[3] - 0.06f, u[2] - 0.42f, u[3] - lash - 0.26f, u[2] + 0.10f, u[3] - lash * 0.7f));
        }
        if (s.containsKey("crease") && !shut) {
            float c = number(s, "crease", 0.3f) + lash * 0.7f;
            cel.stroke(Tones.tone(skin, 3f), null, 0.04f, 0.09f, 0.03f, to.at(f[0] + 0.1f, f[1] - c * 0.6f, f[4], f[5] - c, f[6], f[7] - c * 0.9f));
        }
        // the lower one: thin, only under the outer half
        cel.stroke(Tones.mix(ink, Tones.tone(skin, 3f), 0.22f), null, 0.02f, 0.10f, 0.15f, to.at(l[6], l[7], l[4], l[5], l[2], l[3], l[0] - 0.04f, l[1]));
        if (face.lashes.equals("lower") || face.lashes.equals("long")) {
            for (int i = 1; i < 3; i++) {
                float x = l[i * 2];
                float y = l[i * 2 + 1];
                cel.shape(ink, null, to.at(x - 0.10f, y - 0.02f, x + 0.08f, y, x - 0.16f, y + 0.26f));
            }
        }
        brow(cel, face, mood, wide, to, side);
    }

    private static final int[] RED = {0xFF7A5A, 0xE01C22, 0x8E0914, 0x2E0308};
    private static final int[] PALE = {0xFFFFFF, 0xE9E4F4, 0xBDB3D6, 0x6B6088};
    private static final int[] RINGS = {0xE9E0FF, 0xB9A8E4, 0x7C66BF, 0x2C2054};
    private static final int[] TOAD = {0xFFF0A8, 0xF0BC2E, 0xB0701C, 0x3A1C08};

    private static void iris(Cel cel, Face face, Kind kind, Opening o, boolean[] clip, int side) {
        int[] c = kind.red() ? RED : kind == Kind.WHITE_EYE ? PALE : kind.ringed() ? RINGS : kind == Kind.SAGE ? TOAD : side < 0 ? face.irisRight : face.irisLeft;
        int ink = 0x140A10;
        float x = o.x;
        float y = o.y;
        float r = o.r;
        cel.shape(kind.ringed() ? c[1] : side < 0 ? face.whiteRight : face.whiteLeft, clip, o.outline());
        if (kind.ringed()) {
            for (int i = 4; i >= 1; i--) {
                cel.ellipse(c[3], clip, x, y, r * (0.42f * i + 0.12f), r * (0.42f * i + 0.12f));
                cel.ellipse(i % 2 == 0 ? c[1] : Tones.mix(c[1], c[0], 0.3f), clip, x, y, r * 0.42f * i - 0.02f, r * 0.42f * i - 0.02f);
            }
            cel.ellipse(ink, clip, x, y, r * 0.2f, r * 0.2f);
            return;
        }
        if (kind == Kind.WHITE_EYE) { // hardly a pupil at all
            cel.ellipse(c[3], clip, x, y, r * 1.08f, r * 1.14f);
            cel.ellipse(c[2], clip, x, y, r * 0.98f, r * 1.02f);
            cel.ellipse(c[1], clip, x, y + 0.03f, r * 0.80f, r * 0.84f);
            cel.ellipse(c[0], clip, x, y + r * 0.45f, r * 0.45f, r * 0.30f);
            return;
        }
        cel.ellipse(c[3], clip, x, y, r, r * 1.06f);
        cel.ellipse(c[2], clip, x, y + 0.03f, r * 0.84f, r * 0.90f);
        if (kind == Kind.OWN) {
            pattern(cel, face.pattern, c, clip, x, y, r);
        } else {
            cel.ellipse(c[1], clip, x, y + r * 0.12f, r * 0.74f, r * 0.74f);
            cel.ellipse(c[0], clip, x, y + r * 0.62f, r * 0.34f, r * 0.20f);
        }
        String pupil = kind == Kind.SAGE ? "bar" : kind.red() ? "pinprick" : face.pupil;
        switch (pupil) {
            case "slit" -> cel.shape(ink, clip, x, y - r, x + r * 0.22f, y, x, y + r, x - r * 0.22f, y);
            case "pinprick" -> cel.ellipse(ink, clip, x, y, r * 0.23f, r * 0.24f);
            case "wide" -> cel.ellipse(ink, clip, x, y, r * 0.56f, r * 0.60f);
            case "hollow" -> {
                cel.ellipse(ink, clip, x, y, r * 0.42f, r * 0.46f);
                cel.ellipse(c[1], clip, x, y, r * 0.22f, r * 0.24f);
            }
            case "ringed" -> {
                cel.ellipse(ink, clip, x, y, r * 0.64f, r * 0.68f);
                cel.ellipse(c[1], clip, x, y, r * 0.46f, r * 0.50f);
                cel.ellipse(ink, clip, x, y, r * 0.26f, r * 0.28f);
            }
            case "bar" -> cel.shape(ink, clip, x - r * 0.72f, y - r * 0.18f, x + r * 0.72f, y - r * 0.18f, x + r * 0.72f, y + r * 0.22f, x - r * 0.72f, y + r * 0.22f);
            case "cross" -> {
                cel.shape(ink, clip, x - r * 0.15f, y - r * 0.72f, x + r * 0.15f, y - r * 0.72f, x + r * 0.15f, y + r * 0.72f, x - r * 0.15f, y + r * 0.72f);
                cel.shape(ink, clip, x - r * 0.64f, y - r * 0.15f, x + r * 0.64f, y - r * 0.15f, x + r * 0.64f, y + r * 0.15f, x - r * 0.64f, y + r * 0.15f);
            }
            case "star" -> {
                cel.ellipse(ink, clip, x, y, r * 0.66f, r * 0.70f);
                cel.shape(Tones.mix(c[0], 0xFFFFFF, 0.55f), clip, rays(x, y, 5, r * 0.62f, r * 0.26f));
            }
            case "heart" -> cel.shape(ink, clip, x, y - r * 0.24f, x + r * 0.22f, y - r * 0.50f, x + r * 0.50f, y - r * 0.42f, x + r * 0.58f, y - r * 0.10f, x + r * 0.36f, y + r * 0.26f, x, y + r * 0.62f,
                    x - r * 0.36f, y + r * 0.26f, x - r * 0.58f, y - r * 0.10f, x - r * 0.50f, y - r * 0.42f, x - r * 0.22f, y - r * 0.50f);
            case "diamond" -> cel.shape(ink, clip, x, y - r * 0.66f, x + r * 0.44f, y, x, y + r * 0.66f, x - r * 0.44f, y);
            case "blank" -> { }
            default -> cel.ellipse(ink, clip, x, y, r * 0.36f, r * 0.40f);
        }
        int tomoe = kind == Kind.TOMOE_1 ? 1 : kind == Kind.TOMOE_2 ? 2 : kind == Kind.TOMOE_3 || kind == Kind.MANGEKYO ? 3 : 0;
        for (int i = 0; i < tomoe; i++) {
            double a = Math.toRadians(90 + i * 360.0 / tomoe);
            cel.ellipse(ink, clip, x + (float) Math.cos(a) * r * 0.60f, y - (float) Math.sin(a) * r * 0.62f, r * 0.23f, r * 0.23f);
        }
    }

    /** The coloured part of an own eye: plain it is a dark ring with a bright foot. */
    private static void pattern(Cel cel, String pattern, int[] c, boolean[] clip, float x, float y, float r) {
        cel.ellipse(c[1], clip, x, y + r * 0.26f, r * 0.74f, r * 0.62f);
        cel.ellipse(c[0], clip, x, y + r * 0.62f, r * 0.42f, r * 0.22f);
        switch (pattern) {
            case "ring" -> {
                cel.ellipse(c[0], clip, x, y, r * 0.78f, r * 0.82f);
                cel.ellipse(c[2], clip, x, y, r * 0.60f, r * 0.64f);
                cel.ellipse(c[1], clip, x, y + r * 0.34f, r * 0.42f, r * 0.26f);
            }
            case "starburst" -> {
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * (i + 0.5) / 4;
                    float dx = (float) Math.cos(a);
                    float dy = (float) Math.sin(a);
                    cel.shape(c[0], clip, x + dx * r * 0.86f, y + dy * r * 0.90f, x - dy * r * 0.14f, y + dx * r * 0.14f, x + dy * r * 0.14f, y - dx * r * 0.14f);
                }
            }
            case "two_tone" -> {
                cel.shape(c[1], clip, x - r, y, x + r, y, x + r * 0.8f, y + r, x - r * 0.8f, y + r);
                cel.shape(c[0], clip, x - r * 0.7f, y + r * 0.45f, x + r * 0.7f, y + r * 0.45f, x + r * 0.4f, y + r * 0.86f, x - r * 0.4f, y + r * 0.86f);
            }
            case "flecks" -> {
                float[] at = {-0.55f, -0.2f, 0.5f, -0.35f, 0.62f, 0.2f, -0.4f, 0.55f, 0.1f, 0.72f, -0.1f, -0.68f};
                for (int i = 0; i < at.length; i += 2) {
                    cel.ellipse(c[0], clip, x + at[i] * r, y + at[i + 1] * r, r * 0.13f, r * 0.13f);
                }
            }
            case "halo" -> {
                cel.ellipse(c[1], clip, x, y, r * 0.80f, r * 0.84f);
                cel.ellipse(c[0], clip, x, y, r * 0.56f, r * 0.60f);
            }
            case "spiral" -> {
                for (int i = 0; i < 3; i++) {
                    double a = i * Math.PI * 2 / 3;
                    float[] p = new float[8];
                    for (int k = 0; k < 4; k++) {
                        double t = a + k * 0.62;
                        p[k * 2] = x + (float) Math.cos(t) * r * (0.88f - 0.17f * k);
                        p[k * 2 + 1] = y + (float) Math.sin(t) * r * (0.92f - 0.17f * k);
                    }
                    cel.stroke(c[0], clip, 0.12f, 0.12f, 0.05f, p);
                }
            }
            case "gradient" -> {
                cel.shape(c[2], clip, x - r * 0.8f, y - r * 0.9f, x + r * 0.8f, y - r * 0.9f, x + r * 0.8f, y - r * 0.25f, x - r * 0.8f, y - r * 0.25f);
                cel.ellipse(c[0], clip, x, y + r * 0.52f, r * 0.68f, r * 0.36f);
                cel.ellipse(Tones.mix(c[0], 0xFFFFFF, 0.5f), clip, x, y + r * 0.72f, r * 0.46f, r * 0.16f);
            }
            case "crescent" -> {
                cel.ellipse(Tones.mix(c[0], 0xFFFFFF, 0.35f), clip, x, y, r * 0.82f, r * 0.86f);
                cel.ellipse(c[2], clip, x + r * 0.16f, y - r * 0.18f, r * 0.68f, r * 0.70f);
            }
            case "petals" -> {
                for (int i = 0; i < 6; i++) {
                    double a = Math.PI * i / 3 + 0.3;
                    cel.ellipse(i % 2 == 0 ? c[0] : Tones.mix(c[0], c[1], 0.5f), clip, x + (float) Math.cos(a) * r * 0.54f, y + (float) Math.sin(a) * r * 0.56f, r * 0.25f, r * 0.26f);
                }
            }
            case "shards" -> {
                for (int i = 0; i < 5; i++) {
                    double a = i * Math.PI * 2 / 5 - 0.4;
                    double b = a + 0.95;
                    cel.shape(i % 2 == 0 ? c[0] : Tones.mix(c[1], 0xFFFFFF, 0.25f), clip, x + (float) Math.cos(a) * r * 0.90f, y + (float) Math.sin(a) * r * 0.92f,
                            x + (float) Math.cos(b) * r * 0.90f, y + (float) Math.sin(b) * r * 0.92f, x + (float) Math.cos(a + 0.3) * r * 0.34f, y + (float) Math.sin(a + 0.3) * r * 0.36f);
                }
            }
            case "clock" -> {
                cel.ellipse(c[0], clip, x, y, r * 0.84f, r * 0.88f);
                cel.ellipse(Tones.mix(c[1], c[2], 0.4f), clip, x, y, r * 0.70f, r * 0.74f);
                for (int i = 0; i < 12; i++) {
                    double a = i * Math.PI / 6;
                    cel.ellipse(c[0], clip, x + (float) Math.cos(a) * r * 0.60f, y + (float) Math.sin(a) * r * 0.64f, r * 0.07f, r * 0.07f);
                }
                cel.stroke(Tones.mix(c[0], 0xFFFFFF, 0.5f), clip, 0.07f, 0.07f, 0.03f, x, y, x + r * 0.30f, y - r * 0.56f);
                cel.stroke(Tones.mix(c[0], 0xFFFFFF, 0.5f), clip, 0.07f, 0.07f, 0.03f, x, y, x - r * 0.46f, y - r * 0.10f);
            }
            case "stars" -> {
                cel.ellipse(c[3], clip, x, y, r * 0.84f, r * 0.90f);
                cel.ellipse(c[2], clip, x - r * 0.1f, y + r * 0.45f, r * 0.60f, r * 0.34f);
                float[] at = {-0.52f, -0.36f, 0.14f, 0.46f, -0.54f, 0.10f, 0.60f, 0.16f, 0.08f, -0.18f, 0.60f, 0.13f, 0.50f, 0.50f, 0.09f, 0.04f, -0.70f, 0.08f};
                for (int i = 0; i < at.length; i += 3) {
                    cel.ellipse(Tones.mix(c[0], 0xFFFFFF, 0.55f), clip, x + at[i] * r, y + at[i + 1] * r, r * at[i + 2], r * at[i + 2]);
                }
            }
            default -> { }
        }
    }

    /** Tired eyes, painted lids and the like, under the eye itself. */
    private static void detailUnder(Cel cel, Face face, Opening o, Side to) {
        float cx = o.centreX;
        float cy = o.centreY;
        float w = o.half;
        float h = o.tall;
        int[] skin = face.skin;
        switch (face.detail) {
            case "bags" -> cel.stroke(Tones.tone(skin, 2.6f), null, 0.02f, 0.11f, 0.02f, to.at(cx + 0.35f * w, cy + 0.86f * h, cx - 0.35f * w, cy + 0.80f * h, cx - 0.92f * w, cy + 0.42f * h));
            case "dark_circles" -> {
                cel.shape(Tones.tone(skin, 2.3f), null, to.at(cx - 1.12f * w, cy - 0.05f * h, cx + 0.95f * w, cy + 0.30f * h, cx + 0.5f * w, cy + 0.80f * h,
                        cx - 0.2f * w, cy + 0.98f * h, cx - 0.85f * w, cy + 0.66f * h));
                cel.shape(Tones.tone(skin, 2.9f), null, to.at(cx - 1.0f * w, cy, cx + 0.8f * w, cy + 0.36f * h, cx + 0.3f * w, cy + 0.66f * h, cx - 0.6f * w, cy + 0.62f * h));
            }
            case "crows_feet" -> {
                float x = cx - 1.08f * w;
                for (int i = -1; i <= 1; i++) {
                    cel.stroke(Tones.tone(skin, 2.7f), null, 0.08f, 0.07f, 0.02f, to.at(x, cy + 0.12f * i, x - 0.24f, cy + 0.20f * i, x - 0.44f, cy + 0.34f * i));
                }
            }
            case "red_liner" -> cel.shape(0x9A2026, null, to.at(cx - 1.32f * w, cy - 0.32f * h, cx - 0.9f * w, cy + 0.02f * h, cx - 0.2f * w, cy + 0.52f * h, cx + 0.5f * w, cy + 0.50f * h,
                    cx - 0.2f * w, cy + 0.80f * h, cx - 0.95f * w, cy + 0.44f * h));
            case "tear_mark" -> cel.shape(0x5B1A22, null, to.at(cx - 0.18f * w, cy + 0.62f * h, cx + 0.16f * w, cy + 0.62f * h, cx + 0.06f * w, cy + 1.7f * h, cx - 0.02f * w, cy + 2.0f * h));
            case "veins" -> {
                float x = cx - 1.05f * w;
                int c = Tones.tone(skin, 2.6f);
                cel.stroke(c, null, 0.09f, 0.08f, 0.02f, to.at(x, cy - 0.15f, x - 0.27f, cy - 0.45f, x - 0.60f, cy - 0.35f));
                cel.stroke(c, null, 0.09f, 0.08f, 0.02f, to.at(x - 0.02f, cy + 0.15f, x - 0.32f, cy + 0.42f, x - 0.62f, cy + 0.32f));
                cel.stroke(c, null, 0.07f, 0.06f, 0.02f, to.at(x - 0.27f, cy - 0.45f, x - 0.42f, cy - 0.95f));
                cel.stroke(c, null, 0.07f, 0.06f, 0.02f, to.at(x - 0.32f, cy + 0.42f, x - 0.40f, cy + 0.88f));
            }
            case "winged" -> cel.shape(0x17121A, null, to.at(o.upper[0] + 0.24f, o.upper[1] - 0.20f, o.upper[0] - 0.46f, o.upper[1] - 0.52f, o.upper[0] - 0.02f, o.upper[1] + 0.05f, o.lower[2], o.lower[3] + 0.06f,
                    o.upper[2], o.upper[3] + 0.1f));
            case "shadow" -> {
                float[] f = o.upper;
                cel.shape(0x5A3466, null, to.at(cx - 1.20f * w, f[1] - 0.10f, f[2] - 0.10f, f[3] - 0.62f, f[4] + 0.05f, f[5] - 0.56f, f[6] + 0.05f, f[7] - 0.34f, f[8], f[9], f[6], f[7], f[4], f[5], f[2], f[3], f[0], f[1]));
                cel.stroke(0x8A5A9A, null, 0.02f, 0.10f, 0.02f, to.at(f[2], f[3] - 0.46f, f[4], f[5] - 0.44f, f[6], f[7] - 0.28f));
            }
            case "under_dots" -> {
                for (int i = 0; i < 2; i++) {
                    float[] p = to.at(cx - 0.34f * w + i * 0.62f * w, cy + 0.92f * h);
                    cel.ellipse(0x1C1620, null, p[0], p[1], 0.13f, 0.13f);
                }
            }
            case "cracks" -> {
                int c = Tones.tone(skin, 3.6f);
                cel.stroke(c, null, 0.11f, 0.09f, 0.02f, to.at(cx - 0.2f * w, cy + 0.50f * h, cx - 0.38f * w, cy + 0.95f * h, cx - 0.10f * w, cy + 1.30f * h, cx - 0.32f * w, cy + 1.85f * h));
                cel.stroke(c, null, 0.08f, 0.07f, 0.02f, to.at(cx - 0.10f * w, cy + 1.30f * h, cx + 0.34f * w, cy + 1.50f * h));
                cel.stroke(c, null, 0.10f, 0.08f, 0.02f, to.at(cx - 0.85f * w, cy + 0.2f * h, cx - 1.15f * w, cy + 0.72f * h, cx - 1.02f * w, cy + 1.10f * h));
                cel.stroke(c, null, 0.10f, 0.08f, 0.02f, to.at(cx - 0.45f * w, cy - 0.62f * h, cx - 0.62f * w, cy - 1.15f * h, cx - 0.35f * w, cy - 1.55f * h));
            }
            case "streak" -> {
                cel.shape(0x8E1C28, null, to.at(cx - 0.20f, cy - 0.40f * h, cx + 0.02f, cy - 1.75f * h, cx + 0.20f, cy - 0.40f * h));
                cel.shape(0x8E1C28, null, to.at(cx - 0.20f, cy + 0.40f * h, cx + 0.20f, cy + 0.40f * h, cx + 0.02f, cy + 2.0f * h));
            }
            case "glitter" -> {
                float[] at = {-0.95f, 0.55f, 0.11f, -0.55f, 0.90f, 0.08f, -0.10f, 0.80f, 0.12f, 0.35f, 1.02f, 0.08f, -1.20f, 0.15f, 0.08f, 0.72f, 0.72f, 0.09f};
                for (int i = 0; i < at.length; i += 3) {
                    float[] p = to.at(cx + at[i] * w, cy + at[i + 1] * h);
                    float z = at[i + 2];
                    cel.shape(0xFFF2C0, null, p[0], p[1] - z * 1.8f, p[0] + z * 0.6f, p[1], p[0], p[1] + z * 1.8f, p[0] - z * 0.6f, p[1]);
                    cel.shape(0xFFF2C0, null, p[0] - z * 1.8f, p[1], p[0], p[1] - z * 0.6f, p[0] + z * 1.8f, p[1], p[0], p[1] + z * 0.6f);
                }
            }
            default -> { }
        }
    }

    private static void brow(Cel cel, Face face, Mood mood, Opening wide, Side to, int side) {
        Map<String, float[]> b = shape("brows", face.brows);
        float t = number(b, "t", 0.32f);
        float[] f = wide.upper;
        float[] rest = resting(face.expression);
        float feel = Math.max(-1f, Math.min(1.2f, mood.brow + rest[0]));
        float lift = (mood.lift + rest[1]) * 0.22f + ((face.expression.equals("smirk") || face.expression.equals("cocky")) && side > 0 ? 0.16f : 0f);
        float cx = wide.centreX;
        float w = wide.half;
        float lid = f[5] + (f[7] - f[5]) * Math.max(0f, (cx - f[4]) / (f[6] - f[4]));
        float ym = lid - number(b, "mid", 0.48f) - lift + feel * 0.04f;
        float yi = ym + number(b, "slope", 0.14f) + feel * 0.20f;
        float reach = number(b, "reach", 1f);
        float x0 = cx - 1.12f * w * reach;
        float x1 = cx + 1.10f * w;
        float yo = f[1] - number(b, "out", 0.52f) - lift - feel * 0.10f;
        int colour = Tones.tone(face.brow, 3.5f);
        if (b.containsKey("dots")) {
            float[] p = to.at(cx + 0.35f * w, ym - 0.32f);
            cel.ellipse(colour, null, p[0], p[1], 0.40f, 0.24f);
            return;
        }
        if (t <= 0f) {
            return;
        }
        if (b.containsKey("twin")) { // two cuts, one over the other
            for (int i = 0; i < 2; i++) {
                float up = i * 0.40f;
                cel.stroke(colour, null, t, t * 0.9f, 0.04f, to.at(x1 - 0.1f, yi - up, cx, ym - 0.1f - up, x0 + 0.25f + i * 0.35f, yo + 0.10f - up));
            }
            return;
        }
        if (b.containsKey("curl")) { // it ends in a curl over the temple
            float[] p = new float[18];
            for (int k = 0; k < 9; k++) {
                double a = Math.PI * 0.5 + k * 0.72;
                float r = 0.44f - 0.042f * k;
                p[k * 2] = x0 + 0.30f - (float) Math.cos(a) * r;
                p[k * 2 + 1] = yo - 0.10f - (float) Math.sin(a) * r * 0.92f;
            }
            cel.stroke(colour, null, t * 0.75f, t * 0.55f, 0.06f, to.at(p));
        }
        if (b.containsKey("fork")) { // the outer end splits in two
            cel.shape(colour, null, to.at(cx - w * 0.30f, ym - t * 0.9f, x0 - 0.02f, yo - 0.52f, cx - w * 0.42f, ym - t * 0.15f));
        }
        if (b.containsKey("tail")) { // and hangs down beside the eye
            cel.shape(colour, null, to.at(x0 + 0.34f, yo - 0.16f, x0 - 0.30f, yo + 0.10f, x0 - 0.34f, yo + 1.05f, x0 - 0.06f, yo + 0.42f, x0 + 0.40f, yo + 0.14f));
        }
        cel.shape(colour, null, to.at(x1 - 0.02f, yi + 0.02f, x1 - 0.06f, yi - t * 0.86f, cx + w * 0.10f, ym - t, cx - w * 0.50f * reach, ym - t * 0.80f + (yo - ym) * 0.30f, x0 - 0.06f, yo,
                cx - w * 0.46f * reach, ym - t * 0.06f + (yo - ym) * 0.30f, cx + w * 0.15f, ym));
        if (b.containsKey("ragged")) {
            for (int i = 0; i < 5; i++) {
                float k = i / 4f;
                float x = x1 - 0.1f + (cx - w * 0.6f - x1) * k;
                float y = yi - t * 0.8f + (ym - t * 0.75f - yi + t * 0.8f) * Math.min(1f, k * 2f);
                cel.shape(colour, null, to.at(x, y + 0.20f, x - 0.26f, y - 0.13f, x - 0.36f, y + 0.22f));
            }
        }
        if (b.containsKey("split")) {
            float x = cx - w * 0.42f;
            cel.shape(Tones.tone(face.skin, 1f), null, to.at(x, ym - t - 0.25f, x + 0.20f, ym - t - 0.25f, x + 0.02f, ym + 0.2f, x - 0.18f, ym + 0.2f));
        }
    }

    // ------------------------------------------------------------ nose and mouth

    private static void nose(Cel cel, Face face) {
        Map<String, float[]> n = shape("noses", face.nose);
        float dy = -face.noseHeight;
        float tip = number(n, "tip", 5.78f) + dy;
        float top = number(n, "top", 4.75f) + dy;
        float side = number(n, "side", 0.54f);
        float wing = number(n, "wing", 0.36f);
        float bump = number(n, "bump", 0f);
        float line = number(n, "line", 0.11f);
        float mid = top + (tip - top) * 0.55f;
        int shade = Tones.tone(face.skin, 2.5f);
        // one hard side, and the line under the tip
        cel.shape(shade, null, 4.16f, top, 4f + side * 0.72f + bump, mid - 0.05f, 4f + side * 0.85f, tip - 0.40f, 4f + side, tip, 4.02f, tip + 0.12f, 4.18f, tip - 0.38f);
        cel.stroke(Tones.tone(face.skin, 4f), null, 0.04f, line, 0.05f, 4f - wing * 0.55f, tip + 0.06f, 4f + wing * 0.33f, tip + 0.12f, 4f + wing * 1.4f, tip - 0.02f);
        if (n.containsKey("holes")) {
            cel.ellipse(Tones.tone(face.skin, 4f), null, 3.80f, tip + 0.04f, 0.09f, 0.06f);
            cel.ellipse(Tones.tone(face.skin, 4f), null, 4.32f, tip + 0.02f, 0.09f, 0.06f);
        }
    }

    private static void mouth(Cel cel, Face face, Mood mood) {
        Map<String, float[]> m = shape("mouths", face.mouth);
        float y = 6.80f - face.mouthHeight;
        float half = number(m, "w", 2f) / 2f;
        int[] skin = face.skin;
        int line = Tones.tone(skin, 4.4f);
        switch (mood.mouth) {
            case TALK -> {
                hole(cel, line, y + 0.02f, Math.min(half, 0.95f) * 0.78f, 0.17f, 0.30f, 0.11f);
                return;
            }
            case SHOUT -> {
                hole(cel, line, y - 0.02f, Math.max(0.95f, half * 0.95f), 0.40f, 0.62f, 0.17f);
                crease(cel, skin, y, Math.max(0.95f, half) + 0.35f);
                return;
            }
            case GRIT -> {
                teeth(cel, line, y, Math.max(1.0f, half), 0.23f, 0.33f, 0f);
                crease(cel, skin, y, Math.max(1.0f, half) + 0.30f);
                return;
            }
            case HURT -> {
                teeth(cel, line, y + 0.04f, Math.max(0.85f, half * 0.9f), 0.17f, 0.28f, 0.14f);
                crease(cel, skin, y, Math.max(0.9f, half) + 0.30f);
                return;
            }
            default -> { }
        }
        float[] rest = resting(face.expression);
        float curve = number(m, "curve", 0f) + rest[3];
        float lift = number(m, "lift", 0f) + rest[4];
        float thick = number(m, "line", 0.13f);
        float lip = number(m, "lip", 0.14f);
        float l = 4f - half;
        float r = 4f + half;
        float yl = y + curve;
        float yr = y + curve - lift;
        if (face.lips >= 0) {
            int[] c = Tones.cloth(face.lips);
            cel.shape(c[Tones.SHADE], null, l + 0.05f, yl, 4f - half * 0.35f, y - 0.24f, 4f, y - 0.15f, 4f + half * 0.35f, y - 0.24f, r - 0.05f, yr, 4f, y + 0.1f);
            cel.shape(c[Tones.BASE], null, l + 0.1f, yl, 4f, y + 0.05f, r - 0.1f, yr, 4f + half * 0.45f, y + 0.30f, 4f, y + 0.38f, 4f - half * 0.45f, y + 0.30f);
            cel.stroke(c[Tones.LIGHT], null, 0.02f, 0.07f, 0.02f, 4f - half * 0.3f, y + 0.20f, 4f, y + 0.24f, 4f + half * 0.1f, y + 0.22f);
        } else if (number(m, "upper", 0f) > 0f) {
            float up = number(m, "upper", 0f);
            cel.shape(Tones.mix(Tones.tone(skin, 2f), 0xA8504C, 0.30f), null, l + 0.15f, yl, 4f - half * 0.32f, y - up - 0.08f, 4f, y - up + 0.02f, 4f + half * 0.32f, y - up - 0.08f, r - 0.15f, yr, 4f, y + 0.05f);
        }
        float teeth = number(m, "teeth", 0f);
        if (teeth > 0f) { // a grin that shows them
            cel.shape(line, null, l, yl, 4f - half * 0.4f, y - 0.12f, 4f + half * 0.4f, y - 0.12f, r, yr, r - half * 0.35f, y + teeth * 0.52f, 4f + 0.2f, y + teeth * 0.96f, 4f - half * 0.4f, y + teeth * 0.83f, l + half * 0.22f, y + teeth * 0.3f);
            cel.shape(TEETH, null, l + 0.24f, yl + 0.14f, 4f - half * 0.4f, y - 0.02f, 4f + half * 0.4f, y - 0.02f, r - 0.24f, yr + 0.14f, r - half * 0.42f, y + teeth * 0.24f, 4f + 0.2f, y + teeth * 0.50f, 4f - half * 0.4f, y + teeth * 0.40f);
            return;
        }
        if (m.containsKey("points")) { // a grin full of points
            cel.shape(line, null, l, yl, 4f - half * 0.4f, y - 0.16f, 4f + half * 0.4f, y - 0.16f, r, yr, r - half * 0.30f, y + 0.30f, 4f + 0.2f, y + 0.56f, 4f - half * 0.4f, y + 0.50f, l + half * 0.22f, y + 0.16f);
            int n = 6;
            for (int i = 0; i < n; i++) {
                float x = l + 0.22f + (r - l - 0.44f) * i / n, wide = (r - l - 0.44f) / n, edge = Math.abs(i + 0.5f - n / 2f) / (n / 2f);
                float top = y - 0.08f + (yl - y + 0.10f) * edge * edge, deep = 0.50f - 0.26f * edge * edge;
                cel.shape(TEETH, null, x, top, x + wide, top, x + wide * 0.5f, top + deep * 0.72f);
                cel.shape(TEETH, null, x + wide * 0.5f, top + deep * 0.34f + 0.02f, x + wide, top + deep, x + wide * 0.02f, top + deep);
            }
            return;
        }
        if (m.containsKey("cat")) { // two little curves that meet under the nose
            cel.stroke(line, null, 0.05f, thick, 0.06f, l, y - 0.20f, l + half * 0.35f, y + 0.08f, 4f - half * 0.18f, y + 0.02f, 4f, y - 0.20f);
            cel.stroke(line, null, 0.05f, thick, 0.06f, r, y - 0.20f - lift, r - half * 0.35f, y + 0.08f, 4f + half * 0.18f, y + 0.02f, 4f, y - 0.20f);
            return;
        }
        if (m.containsKey("stitches")) {
            for (int i = 0; i <= 6; i++) {
                float x = l + (r - l) * i / 6f;
                float at = y + (yl - y) * Math.abs(i - 3) / 3f;
                cel.stroke(line, null, 0.03f, 0.10f, 0.03f, x - 0.05f, at - 0.24f, x + 0.05f, at + 0.26f);
            }
        }
        cel.shape(line, null, l, yl, 4f - half * 0.5f, y - thick * 0.25f, 4f + half * 0.5f, y - thick * 0.25f, r, yr, 4f + half * 0.5f, y + thick * 0.75f, 4f - half * 0.5f, y + thick * 0.75f);
        if (lip > 0f && face.lips < 0) {
            int c = face.mouth.equals("full") ? Tones.mix(Tones.tone(skin, 2f), 0xA8504C, 0.30f) : Tones.tone(skin, 2f);
            float gap = face.mouth.equals("full") ? 0.14f : 0.43f;
            cel.shape(c, null, 4f - half * 0.5f, y + gap, 4f + half * 0.5f, y + gap, 4f + half * 0.26f, y + gap + lip, 4f - half * 0.26f, y + gap + lip);
        }
        if (m.containsKey("fangs")) {
            for (int k = -1; k <= 1; k += 2) {
                float x = 4f + k * half * 0.52f;
                float top = y + curve * 0.25f + 0.05f;
                cel.shape(0xFFFAF0, null, x - 0.13f, top, x + 0.13f, top, x + 0.02f * k, top + 0.32f);
            }
        }
    }

    /** An open mouth: up and down from y, with the upper teeth showing. */
    private static void hole(Cel cel, int line, float y, float half, float up, float down, float teeth) {
        cel.shape(line, null, 4f - half - 0.07f, y - up * 0.2f, 4f - half * 0.55f, y - up - 0.07f, 4f + half * 0.55f, y - up - 0.07f, 4f + half + 0.07f, y - up * 0.2f,
                4f + half * 0.66f, y + down + 0.02f, 4f, y + down + 0.10f, 4f - half * 0.66f, y + down + 0.02f);
        boolean[] in = cel.mask(4f - half, y - up * 0.15f, 4f - half * 0.5f, y - up + 0.03f, 4f + half * 0.5f, y - up + 0.03f, 4f + half, y - up * 0.15f, 4f + half * 0.6f, y + down - 0.06f, 4f,
                y + down, 4f - half * 0.6f, y + down - 0.06f);
        cel.shape(THROAT, in, 2f, y - 2f, 6f, y - 2f, 6f, 8f, 2f, 8f);
        cel.shape(TEETH, in, 2f, y - up - 0.2f, 6f, y - up - 0.2f, 6f, y - up + teeth, 2f, y - up + teeth);
        cel.ellipse(0xB2555A, in, 4f, y + down + 0.03f, half * 0.5f, down * 0.42f);
    }

    /** Teeth held together; {@code skew} pulls one side up. */
    private static void teeth(Cel cel, int line, float y, float half, float up, float down, float skew) {
        float l = 4f - half - 0.3f;
        float r = 4f + half + 0.3f;
        cel.shape(line, null, l, y - up * 0.85f + skew * 0.6f, 4f - half * 0.45f, y - up, 4f + half * 0.45f, y - up - skew * 0.4f, r, y - up * 0.85f - skew, r - 0.2f, y + down * 0.75f - skew * 0.5f,
                4f + half * 0.45f, y + down + 0.05f, 4f - half * 0.45f, y + down + 0.05f, l + 0.2f, y + down * 0.75f);
        boolean[] in = cel.mask(l + 0.20f, y - up * 0.55f + skew * 0.6f, 4f - half * 0.45f, y - up + 0.10f, 4f + half * 0.45f, y - up + 0.10f - skew * 0.4f, r - 0.20f, y - up * 0.55f - skew,
                r - 0.34f, y + down * 0.5f - skew * 0.5f, 4f + half * 0.45f, y + down - 0.06f, 4f - half * 0.45f, y + down - 0.06f, l + 0.34f, y + down * 0.5f);
        cel.shape(TEETH, in, 1f, y - 2f, 7f, y - 2f, 7f, 8f, 1f, 8f);
        int between = Tones.mix(line, TEETH, 0.40f);
        for (float x = 4f - half; x < 4f + half + 0.1f; x += 0.42f) {
            cel.shape(between, in, x, y - 0.6f, x + 0.07f, y - 0.6f, x + 0.07f, y + 0.6f, x, y + 0.6f);
        }
        cel.shape(line, in, 1f, y + 0.03f, 7f, y + 0.03f - skew * 0.4f, 7f, y + 0.12f - skew * 0.4f, 1f, y + 0.12f);
    }

    /** The folds beside a mouth that strains. */
    private static void crease(Cel cel, int[] skin, float y, float half) {
        for (int k = -1; k <= 1; k += 2) {
            cel.stroke(Tones.tone(skin, 2.8f), null, 0.03f, 0.10f, 0.03f, 4f + k * (half - 0.45f), y - 0.95f, 4f + k * half, y - 0.45f, 4f + k * (half + 0.05f), y + 0.15f);
        }
    }

    private static void wrinkles(Cel cel, Face face) {
        int c = Tones.tone(face.skin, 2.35f);
        float up = -face.eyeHeight;
        cel.stroke(c, null, 0.02f, 0.10f, 0.02f, 1.9f, 2.42f + up, 4f, 2.30f + up, 6.1f, 2.42f + up);
        cel.stroke(c, null, 0.02f, 0.09f, 0.02f, 2.4f, 2.84f + up, 4f, 2.74f + up, 5.6f, 2.84f + up);
        for (int k = -1; k <= 1; k += 2) {
            cel.stroke(c, null, 0.03f, 0.11f, 0.03f, 4f + k * 0.62f, 5.75f, 4f + k * 1.15f, 6.10f, 4f + k * 1.42f, 6.75f);
            cel.stroke(c, null, 0.02f, 0.09f, 0.02f, 4f + k * 1.0f, 5.35f + up, 4f + k * 1.7f, 5.52f + up, 4f + k * 2.5f, 5.36f + up);
            cel.stroke(c, null, 0.07f, 0.07f, 0.02f, 4f + k * 3.42f, 4.45f + up, 4f + k * 3.75f, 4.35f + up);
            cel.stroke(c, null, 0.07f, 0.07f, 0.02f, 4f + k * 3.42f, 4.75f + up, 4f + k * 3.75f, 4.88f + up);
        }
    }

    // ------------------------------------------------------------ small sums

    /** A star's outline: {@code n} points reaching {@code far}, {@code near} between them. */
    private static float[] rays(float x, float y, int n, float far, float near) {
        float[] out = new float[n * 4];
        for (int i = 0; i < n * 2; i++) {
            double a = -Math.PI / 2 + i * Math.PI / n;
            float r = i % 2 == 0 ? far : near;
            out[i * 2] = x + (float) Math.cos(a) * r;
            out[i * 2 + 1] = y + (float) Math.sin(a) * r;
        }
        return out;
    }

    private static float[] concat(float[] a, float[] b) {
        float[] out = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static float[] reversed(float[] pairs) {
        float[] out = new float[pairs.length];
        for (int i = 0; i < pairs.length; i += 2) {
            out[i] = pairs[pairs.length - 2 - i];
            out[i + 1] = pairs[pairs.length - 1 - i];
        }
        return out;
    }
}
