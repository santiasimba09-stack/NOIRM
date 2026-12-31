package com.noirm.creator;

import com.noirm.creator.HairStyles.Line;
import com.noirm.creator.HairStyles.Style;
import com.noirm.creator.Portrait.Ink;
import com.noirm.creator.Portrait.Layer;
import com.noirm.creator.Portrait.Place;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Paints a whole skin from a {@link Portrait}: the part images stacked in somebody's own tones, the hair on the scalp, the shadow their
 * hairstyle really casts on the face, then the face itself ({@link FacePaint}) with beards, glasses and masks over it.
 *
 * <p>The result keeps what the front of the head looks like without its features ({@link Skin#face}), so a face can change (blink, look,
 * shout) by painting 64 × 64 pixels again instead of the whole skin. No client code; any thread.
 */
public final class SkinPaint {
    /** A whole skin: the standard 64 × 64 layout, 8 pixels to each of its pixels. */
    public static final int SIZE = 64 * FacePaint.P;
    /** Where the front of the head is in it, and how big. */
    public static final int FACE_AT = 8 * FacePaint.P;
    public static final int FACE = FacePaint.SIZE;

    /** The sides of the skin's boxes: {u, v, width, height, the side it swaps with when mirrored}. */
    private static final int[][] SIDES = sides();
    private static int[] mirror;
    private static final Map<String, float[]> SCALPS = new HashMap<>();

    private SkinPaint() {}

    /** A part image cropped to where it has pixels: ARGB, row by row. */
    public record Part(int x, int y, int w, int h, int[] argb) {
        /** Crops a whole picture ({@link #SIZE} wide). */
        public static Part crop(int[] argb) {
            int minX = SIZE;
            int minY = SIZE;
            int maxX = -1;
            int maxY = -1;
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    if (argb[y * SIZE + x] >>> 24 != 0) {
                        minX = Math.min(minX, x);
                        minY = Math.min(minY, y);
                        maxX = Math.max(maxX, x);
                        maxY = Math.max(maxY, y);
                    }
                }
            }
            if (maxX < 0) {
                return new Part(0, 0, 0, 0, new int[0]);
            }
            int w = maxX - minX + 1;
            int h = maxY - minY + 1;
            int[] out = new int[w * h];
            for (int y = 0; y < h; y++) {
                System.arraycopy(argb, (minY + y) * SIZE + minX, out, y * w, w);
            }
            return new Part(minX, minY, w, h, out);
        }
    }

    /** A painted skin. */
    public static final class Skin {
        /** The whole picture, ARGB; set to null by whoever has shown it (a megabyte each). */
        public int[] pixels = new int[SIZE * SIZE];
        /** The front of the head without its features, then what runs across the eyes, and what covers them. */
        private final int[] bare = new int[FACE * FACE];
        private final int[] across = new int[FACE * FACE];
        private final int[] over = new int[FACE * FACE];
        public final FacePaint.Face face;

        private Skin(FacePaint.Face face) {
            this.face = face;
        }

        /** Paints the front of the head as it looks in this mood ({@code out}: FACE × FACE, ARGB). */
        public void face(FacePaint.Mood mood, int[] out) {
            System.arraycopy(bare, 0, out, 0, bare.length);
            FacePaint.paint(out, face, mood);
            float[] right = face.noRight ? null : FacePaint.opening(face, mood, -1).outline();
            float[] left = face.noLeft ? null : FacePaint.opening(face, mood, 1).outline();
            for (int i = 0; i < out.length; i++) {
                if ((across[i] | over[i]) >>> 24 == 0) {
                    continue;
                }
                float x = (i % FACE + 0.5f) / FacePaint.P;
                float y = (i / FACE + 0.5f) / FacePaint.P;
                boolean eye = right != null && inside(right, x, y) || left != null && inside(left, x, y);
                if (across[i] >>> 24 != 0 && !eye) { // not over the eyeball
                    out[i] = blend(out[i], across[i]);
                }
                if (over[i] >>> 24 != 0 && !(eye && face.seenThrough)) {
                    out[i] = blend(out[i], over[i]);
                }
            }
        }
    }

    /** Paints somebody. {@code parts} gives the part images by name (null for one that is missing: it's left out). */
    public static Skin paint(Portrait who, Function<String, Part> parts) {
        Skin skin = new Skin(who.face);
        int[] out = skin.pixels;
        Part grain = parts.apply("grain");
        for (Layer layer : who.layers) {
            if (layer.place() == Place.UNDER) {
                draw(out, null, picture(layer, parts), layer, layer.ink() == Portrait.Ink.SKIN && grain != null && grain.w() == SIZE ? grain.argb() : null);
            }
        }
        hair(out, who);
        for (int y = 0; y < FACE; y++) {
            System.arraycopy(out, (FACE_AT + y) * SIZE + FACE_AT, skin.bare, y * FACE, FACE);
        }
        for (Layer layer : who.layers) {
            if (layer.place() != Place.UNDER) {
                boolean across = layer.place() == Place.ACROSS;
                draw(out, across ? skin.across : skin.over, picture(layer, parts), layer);
            }
        }
        int[] face = new int[FACE * FACE];
        skin.face(FacePaint.Mood.CALM, face);
        for (int y = 0; y < FACE; y++) {
            System.arraycopy(face, y * FACE, out, (FACE_AT + y) * SIZE + FACE_AT, FACE);
        }
        return skin;
    }

    private static Part picture(Layer layer, Function<String, Part> parts) {
        return layer.given() != null ? layer.given() : parts.apply(layer.part());
    }

    /** Paints only what is worn, on nothing: for a body whose skin is not ours to paint. */
    public static int[] clothes(Portrait who, Function<String, Part> parts) {
        int[] out = new int[SIZE * SIZE];
        for (Layer layer : who.layers) {
            draw(out, null, picture(layer, parts), layer);
        }
        return out;
    }

    /** Draws a part in its tones. What falls on the face goes to {@code face} instead, if there is one. */
    private static void draw(int[] out, int[] face, Part part, Layer layer) {
        draw(out, face, part, layer, null);
    }

    /** @param grain what each pixel's tone is moved by (128: not at all), or null */
    private static void draw(int[] out, int[] face, Part part, Layer layer, int[] grain) {
        if (part == null || part.w() == 0) {
            return;
        }
        int[] tones = switch (layer.ink()) {
            case SKIN -> Tones.skin(layer.color());
            case HAIR -> Tones.hair(layer.color());
            case CLOTH -> Tones.cloth(layer.color());
            case RAW -> null;
        };
        int[] table = tones == null ? null : Tones.table(tones);
        int[] printed = layer.pattern() == 0 || table == null ? null : Tones.table(Tones.cloth(layer.patternColor()));
        int[] other = layer.mirrored() ? mirror() : null;
        int[] from = part.argb();
        boolean rolled = layer.arm() < 20f || layer.leg() < 20f;
        for (int y = 0; y < part.h(); y++) {
            int to = (part.y() + y) * SIZE + part.x();
            int at = y * part.w();
            for (int x = 0; x < part.w(); x++) {
                int src = from[at + x];
                int a = src >>> 24;
                if (a == 0) {
                    continue;
                }
                int argb = table == null ? src : a << 24 | (printed != null && com.noirm.wear.Patterns.at(layer.pattern(), (part.x() + x + 0.5f) / FacePaint.P, (part.y() + y + 0.5f) / FacePaint.P)
                        ? printed : table)[grain == null ? src >> 16 & 255 : Math.max(0, Math.min(255, (src >> 16 & 255) + (grain[to + x] & 255) - 128))];
                if (rolled) {
                    float past = pastHem(part.x() + x, part.y() + y, layer.arm(), layer.leg());
                    if (past > 0f) {
                        continue;
                    }
                    if (tones != null && past > -0.5f) { // the cuff: a lit fold, then its shadow line
                        argb = a << 24 | Tones.tone(tones, past > -0.13f ? 3.4f : past > -0.38f ? 0.6f : 2.2f);
                    }
                }
                int i = other == null ? to + x : other[to + x];
                if (face != null) {
                    int fx = i % SIZE - FACE_AT;
                    int fy = i / SIZE - FACE_AT;
                    if (fx >= 0 && fy >= 0 && fx < FACE && fy < FACE) {
                        face[fy * FACE + fx] = blend(face[fy * FACE + fx], argb);
                        continue;
                    }
                }
                out[i] = blend(out[i], argb);
            }
        }
    }

    /** How far a pixel of the layout lies below where a sleeve or trouser leg ends (below 0: it is still on it), in model pixels. */
    private static float pastHem(int px, int py, float arm, float leg) {
        float u = (px + 0.5f) / FacePaint.P;
        float v = (py + 0.5f) / FacePaint.P;
        if (v >= 20f && v < 32f && u >= 40f && u < 56f) {
            return v - 20f - arm;
        }
        if (v >= 52f && v < 64f && u >= 32f && u < 48f) {
            return v - 52f - arm;
        }
        if (v >= 20f && v < 32f && u < 16f) {
            return v - 20f - leg;
        }
        if (v >= 52f && v < 64f && u >= 16f && u < 32f) {
            return v - 52f - leg;
        }
        return -99f;
    }

    /** One ARGB colour over another. */
    private static int blend(int under, int over) {
        int a = over >>> 24;
        int b = under >>> 24;
        if (a == 255 || b == 0) {
            return over;
        }
        int rest = b * (255 - a) / 255;
        int sum = a + rest;
        int r = ((over >> 16 & 255) * a + (under >> 16 & 255) * rest) / sum;
        int g = ((over >> 8 & 255) * a + (under >> 8 & 255) * rest) / sum;
        int bl = ((over & 255) * a + (under & 255) * rest) / sum;
        return sum << 24 | r << 16 | g << 8 | bl;
    }

    // ------------------------------------------------------------ hair on the scalp, and its shadow

    private static void hair(int[] out, Portrait who) {
        Style style = HairStyles.get(who.hair);
        if (style == null) {
            return;
        }
        int[] tones = Tones.hair(who.hairColor);
        int[] skin = Tones.skin(who.skin);
        if (style.scalp() != null) {
            boolean shaved = style.cap() == null;
            int colour = shaved ? Tones.mix(Tones.tone(tones, 1.8f), skin[Tones.SHADE], 0.2f) : Tones.tone(tones, style.scalp().tone());
            float[] cover = scalp(who.hair, style.scalp());
            int k = 0;
            for (int s = 0; s < 6; s++) {
                int[] side = SIDES[s];
                for (int y = side[1]; y < side[1] + side[3]; y++) {
                    for (int x = side[0]; x < side[0] + side[2]; x++, k++) {
                        if (cover[k] > 0f) {
                            int i = y * SIZE + x;
                            out[i] = blend(out[i], Math.round(cover[k] * 255) << 24 | colour);
                        }
                    }
                }
            }
        }
        shadow(out, who, style, skin);
    }

    /** Forgets the hairlines (resource reload). */
    public static void clear() {
        synchronized (SCALPS) {
            SCALPS.clear();
        }
    }

    /** How much each pixel of the head's six sides is grown over with hair (the same for everyone with that style). */
    private static float[] scalp(String id, Line line) {
        synchronized (SCALPS) {
            float[] cover = SCALPS.get(id);
            if (cover != null) {
                return cover;
            }
        }
        int n = 0;
        for (int s = 0; s < 6; s++) {
            n += SIDES[s][2] * SIDES[s][3];
        }
        float[] cover = new float[n];
        int k = 0;
        for (int s = 0; s < 6; s++) {
            int w = SIDES[s][2];
            int h = SIDES[s][3];
            for (int j = 0; j < h; j++) {
                for (int i = 0; i < w; i++, k++) {
                    float a = (i + 0.5f) / FacePaint.P - 4f;
                    float b = (j + 0.5f) / FacePaint.P - 4f;
                    // the sides in SIDES' order: right, front, left, back, top, bottom (x to their left, y down, z back)
                    float x = switch (s) { case 0 -> -4f; case 2 -> 4f; case 3 -> -a; default -> a; };
                    float y = switch (s) { case 4 -> -4f; case 5 -> 4f; default -> b; };
                    float z = switch (s) { case 0 -> -a; case 1 -> -4f; case 2 -> a; case 3 -> 4f; case 4 -> -b; default -> -b; };
                    float azimuth = (float) Math.toDegrees(Math.atan2(x, -z));
                    float up = (float) Math.toDegrees(Math.asin(-y / Math.sqrt(x * x + y * y + z * z)));
                    cover[k] = Math.max(0f, Math.min(1f, (up - line.at((azimuth + 360f) % 360f)) / 1.5f + 0.5f));
                }
            }
        }
        synchronized (SCALPS) {
            if (SCALPS.size() > 128) {
                SCALPS.clear();
            }
            SCALPS.put(id, cover);
        }
        return cover;
    }

    /** What the hair hanging before the face keeps the light from: its own shape, a little lower and to one side, with hard edges. */
    private static void shadow(int[] out, Portrait who, Style style, int[] skin) {
        List<HairStyles.Lock> locks = HairStyles.dressed(style, who.fringe);
        HairShape.Mesh mesh = HairShape.build(locks, style.cap(), who.volume, who.length, HairStyles.Cover.NONE, HairShape.Detail.MID, null);
        float[] p = mesh.points();
        int[] faces = mesh.faces();
        Cel cel = new Cel(FACE, FACE, FacePaint.P);
        int[] mask = new int[FACE * FACE];
        cel.base(mask);
        float[] shape = new float[8];
        for (int f = 0; f < mesh.count(); f++) {
            float most = 0f;
            for (int v = 0; v < 4; v++) {
                int i = faces[f * 4 + v] * HairShape.POINT;
                float z = -p[i + 2] * 16f - 4f;
                most = Math.max(most, z);
                float d = Math.max(0f, Math.min(1.6f, z));
                shape[v * 2] = (who.hairMirrored ? -p[i] : p[i]) * 16f + 4f - 0.30f * d - 0.12f;
                shape[v * 2 + 1] = p[i + 1] * 16f + 8f + 0.55f * d + 0.22f;
            }
            if (most > 0.02f) {
                cel.shape(0xFFFFFF, null, shape.clone());
            }
        }
        cel.finish(mask);
        float[] dim = new float[3];
        int dark = Tones.tone(skin, 2.55f);
        for (int c = 0; c < 3; c++) {
            dim[c] = (dark >> (16 - 8 * c) & 255) / (float) Math.max(1, skin[Tones.BASE] >> (16 - 8 * c) & 255);
        }
        for (int i = 0; i < mask.length; i++) {
            float k = (mask[i] & 255) / 255f;
            if (k > 0f) {
                int at = (FACE_AT + i / FACE) * SIZE + FACE_AT + i % FACE;
                int c = out[at];
                int r = Math.min(255, Math.round((c >> 16 & 255) * (1 + (dim[0] - 1) * k)));
                int g = Math.min(255, Math.round((c >> 8 & 255) * (1 + (dim[1] - 1) * k)));
                int b = Math.min(255, Math.round((c & 255) * (1 + (dim[2] - 1) * k)));
                out[at] = c & 0xFF000000 | r << 16 | g << 8 | b;
            }
        }
    }

    // ------------------------------------------------------------ the layout

    private static int[][] sides() {
        // {u, v, width, height, depth, the box it mirrors to}: head, body, right arm, left arm, right leg, left leg
        int[][] boxes = {{0, 0, 8, 8, 8, 0}, {16, 16, 8, 12, 4, 1}, {40, 16, 4, 12, 4, 3}, {32, 48, 4, 12, 4, 2}, {0, 16, 4, 12, 4, 5}, {16, 48, 4, 12, 4, 4}};
        int[][] out = new int[36][];
        for (int b = 0; b < 6; b++) {
            int u = boxes[b][0];
            int v = boxes[b][1];
            int w = boxes[b][2];
            int h = boxes[b][3];
            int d = boxes[b][4];
            int to = boxes[b][5] * 6;
            int[][] at = {{u, v + d, d, h, to + 2}, {u + d, v + d, w, h, to + 1}, {u + d + w, v + d, d, h, to}, {u + 2 * d + w, v + d, w, h, to + 3},
                    {u + d, v, w, d, to + 4}, {u + d + w, v, w, d, to + 5}};
            for (int s = 0; s < 6; s++) {
                for (int k = 0; k < 4; k++) {
                    at[s][k] *= FacePaint.P;
                }
                out[b * 6 + s] = at[s];
            }
        }
        return out;
    }

    /** For every pixel of the layout, the one on the other side of the body. */
    private static synchronized int[] mirror() {
        if (mirror == null) {
            int[] out = new int[SIZE * SIZE];
            for (int i = 0; i < out.length; i++) {
                out[i] = i;
            }
            for (int[] side : SIDES) {
                int[] to = SIDES[side[4]];
                for (int y = 0; y < side[3]; y++) {
                    for (int x = 0; x < side[2]; x++) {
                        out[(side[1] + y) * SIZE + side[0] + x] = (to[1] + y) * SIZE + to[0] + to[2] - 1 - x;
                    }
                }
            }
            mirror = out;
        }
        return mirror;
    }

    private static boolean inside(float[] shape, float x, float y) {
        boolean in = false;
        int n = shape.length / 2;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            float ay = shape[i * 2 + 1];
            float by = shape[j * 2 + 1];
            if (ay > y != by > y && x < (shape[j * 2] - shape[i * 2]) * (y - ay) / (by - ay) + shape[i * 2]) {
                in = !in;
            }
        }
        return in;
    }
}
