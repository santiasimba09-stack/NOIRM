package com.noirm.creator;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.noirm.creator.HairShape.Mesh;
import com.noirm.creator.HairStyles.Lock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What is worn in the hair ({@link PlayerLook.Slot#ORNAMENT}): pins, a ribbon, a bandage, bells, sticks, flowers, feathers, beads, built
 * from the same inked pieces as the hair ({@link HairShape}) and painted from {@code textures/entity/hair/ornaments.png}
 * ({@code tools/skingen/gen_ornaments.py}).
 *
 * <p>Each one finds its own place on the hairstyle that is really worn: where the hair is tied if it is ({@code hair/knots.json}), else on
 * the hair's own surface, felt with rays from the middle of the head. What hangs swings with the hair.
 *
 * <p>Numbers are in model pixels on the head: x to their left, y down (the chin is 0, the crown -8), z to the back.
 */
public final class HairOrnaments {
    private static final String CELLS = "/assets/noirm/hair/ornaments.json";
    private static final String KNOTS = "/assets/noirm/hair/knots.json";
    private static final float INK = 0.10f;
    private static final float[] CENTRE = {0f, -4f, 0f};
    private static final float[] DOWN = {0f, 1f, 0f};

    /** Where a hairstyle is tied: the middle, the way the hair leaves, how thick it is there. */
    record Knot(float[] at, float[] to, float r, boolean bun) {
        private Knot flipped() {
            return new Knot(new float[]{-at[0], at[1], at[2]}, new float[]{-to[0], to[1], to[2]}, r, bun);
        }
    }

    private static Map<String, float[]> cells;
    private static int width;
    private static int height;
    private static Map<String, List<Knot>> knots;

    private final Mesh hair;
    private final List<Knot> tied;
    private final List<Lock> locks;
    private final boolean near;

    private float[] points = new float[4096];
    private int pointCount;
    private int[] faces = new int[2048];
    private float[] uv = new float[4096];
    private float[] normals = new float[1536];
    private int faceCount;
    private boolean moves;

    private HairOrnaments(Mesh hair, List<Knot> tied, List<Lock> locks, boolean near) {
        this.hair = hair;
        this.tied = tied;
        this.locks = locks;
        this.near = near;
    }

    /** Does this one press the hair flat all around the head (a band), on a hairstyle that isn't tied? */
    public static boolean band(String id, String style) {
        return id.equals("bandage") && knots(style).isEmpty() || id.equals("goggles") || id.equals("fox_mask");
    }

    /** What needs no hair: a band around the head, or what grows out of it or sits on it. */
    private static final java.util.Set<String> BARE = java.util.Set.of("bandage", "horns", "one_horn", "cat_ears", "fox_mask", "goggles", "headphones",
            "flower_crown", "hairband");

    /** Can this one be worn on a shaved head? */
    public static boolean bare(String id) {
        return BARE.contains(id);
    }

    /**
     * Builds an ornament on a hairstyle.
     *
     * @param hair    the hairstyle as it is drawn (already combed to its side)
     * @param flipped the hairstyle is combed to the other side
     * @param other   worn on the other side of the head
     * @param near    seen up close: with its outline
     */
    public static Mesh build(String id, String style, Mesh hair, List<Lock> locks, boolean flipped, boolean other, boolean near) {
        // worn on the other side: built on the hair seen in a mirror, then turned back
        boolean turned = flipped != other;
        List<Knot> tied = knots(style);
        if (turned) {
            tied = tied.stream().map(Knot::flipped).toList();
            locks = locks.stream().map(HairOrnaments::flipped).toList();
        }
        HairOrnaments make = new HairOrnaments(other ? hair.mirrored() : hair, tied, locks, near);
        switch (id) {
            case "pins" -> make.pins();
            case "ribbon" -> make.ribbon();
            case "bandage" -> make.bandage();
            case "bells" -> make.bells();
            case "sticks" -> make.sticks();
            case "flower" -> make.flower();
            case "feather" -> make.feather();
            case "beads" -> make.beads();
            case "horns" -> make.horns();
            case "one_horn" -> make.horn(0f, 30f, new float[]{0f, -0.75f, -0.62f}, 5.4f, 1.0f);
            case "cat_ears" -> make.catEars();
            case "fox_mask" -> make.foxMask();
            case "goggles" -> make.goggles();
            case "headphones" -> make.headphones();
            case "flower_crown" -> make.flowerCrown();
            case "hairband" -> make.hairband();
            default -> { }
        }
        Mesh mesh = make.done();
        return other ? mesh.mirrored() : mesh;
    }

    private static Lock flipped(Lock l) {
        float[] p = l.pts().clone();
        for (int i = 0; i < p.length; i += 3) {
            p[i] = -p[i];
        }
        float[] pivot = {-l.pivot()[0], l.pivot()[1], l.pivot()[2]};
        return new Lock(p, l.width(), l.ridge(), l.segments(), l.bulge(), l.base(), l.tip(), l.cell(), l.swing(), l.up(), l.centre(), pivot, l.front(), l.shard());
    }

    private Mesh done() {
        return new Mesh(Arrays.copyOf(points, pointCount * HairShape.POINT), Arrays.copyOf(faces, faceCount * 4), Arrays.copyOf(uv, faceCount * 8),
                Arrays.copyOf(normals, faceCount * 3), moves);
    }

    // ------------------------------------------------------------ the eight

    /** Two flat clips crossed over the fringe and a pin with a round head beside them. */
    private void pins() {
        clip(30f, 34f, 62f, 12f, "lacquer");
        clip(34f, 10f, 62f, 32f, "lacquer");
        float[] out = way(76f, 26f);
        float[] at = skin(76f, 26f, 0.25f);
        float[] side = unit(add(cross(out, DOWN), 0.35f, DOWN));
        tube(new float[][]{add(at, -1.5f, side), add(at, 1.1f, side)}, 0.13f, "gold", 0f, null);
        float[] head = add(at, 1.35f, side);
        ball(add(head, 0.12f, out), side, 0.62f, "bead", 0f, null, 0f);
        ball(add(head, -0.52f, side), side, 0.36f, "bead_gold", 0f, null, 0f);
    }

    /** A flat clip lying on the hair between two places, with gold ends. */
    private void clip(float az0, float el0, float az1, float el1, String paint) {
        int n = 5;
        float[][] line = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float t = (float) i / n;
            line[i] = skin(az0 + (az1 - az0) * t, el0 + (el1 - el0) * t, 0.3f);
        }
        over(line, 0.12f);
        float[] out = way((az0 + az1) / 2f, (el0 + el1) / 2f);
        strip(line, out, new float[]{0.55f, 0.66f, 0.66f, 0.66f, 0.66f, 0.55f}, 0.2f, paint, 0f, null);
        for (int end = 0; end <= n; end += n) {
            float[] along = unit(sub(line[end], line[end == 0 ? 1 : n - 1]));
            strip(new float[][]{add(add(line[end], -0.35f, along), 0.05f, out), add(add(line[end], 0.22f, along), 0.05f, out)}, out,
                    new float[]{0.84f, 0.7f}, 0.26f, "gold", 0f, null);
        }
    }

    /** A bow where the hair is tied; loose hair gets a band over the head with the bow on it. */
    private void ribbon() {
        if (tied.isEmpty()) {
            int n = 14;
            float[][] line = new float[n + 1][];
            for (int i = 0; i <= n; i++) {
                float e = -8f + 196f * i / n; // from one ear over the crown to the other
                line[i] = e <= 90f ? skin(84f, e, 0.45f) : skin(-84f, 180f - e, 0.45f);
            }
            smooth(line);
            smooth(line);
            float[][] out = new float[n + 1][];
            for (int i = 0; i <= n; i++) {
                out[i] = unit(sub(line[i], CENTRE));
            }
            float[] w = new float[n + 1];
            Arrays.fill(w, 1.15f);
            strip(line, out, w, 0.2f, "cloth", 0f, null);
            float[] at = skin(66f, 50f, 1.05f);
            bow(at, unit(add(way(60f, 40f), 0.7f, new float[]{0f, 0f, -1f})), 0.95f, 3.2f);
            return;
        }
        for (Knot k : tied) {
            float[] foot = foot(k);
            ring(foot, k.to(), k.r(), 0.95f, 0.3f, "cloth");
            float[] out = outward(k);
            bow(add(add(foot, k.r() + 0.4f, out), k.bun() ? 0.5f : 0f, k.to()), unit(add(out, 0.45f, k.to())), tied.size() > 1 ? 0.8f : 1.08f, k.bun() ? 3.4f : 5f);
        }
    }

    /** Two wings, the knot between them, and two ends that flutter. */
    private void bow(float[] at, float[] out, float size, float ends) {
        float[] up = unit(cross(cross(out, new float[]{0f, -1f, 0f}), out));
        float[] side = cross(up, out);
        for (int s = -1; s <= 1; s += 2) {
            float[] away = scale(side, s);
            float[][] line = new float[6][];
            float[] x = {0.1f, 0.6f, 1.3f, 2.1f, 2.7f, 2.95f};
            float[] rise = {0f, 0.12f, 0.35f, 0.42f, 0.28f, 0.1f};
            float[] puff = {0.1f, 0.4f, 0.62f, 0.5f, 0.2f, -0.05f};
            for (int i = 0; i < 6; i++) {
                line[i] = add(add(add(at, x[i] * size, away), rise[i] * size, up), puff[i] * size, out);
            }
            strip(line, out, scaled(size, 0.7f, 1.25f, 1.95f, 2.4f, 2.3f, 1.5f), 0.62f * size, "cloth", 0f, null);
            // the far side of the loop, looking out behind
            for (int i = 0; i < 6; i++) {
                line[i] = add(add(add(at, x[i] * 0.93f * size, away), (rise[i] + 0.34f) * size, up), (puff[i] * 0.4f - 0.3f) * size, out);
            }
            strip(line, out, scaled(size, 0.6f, 1.1f, 1.9f, 2.5f, 2.5f, 1.7f), 0.2f, "cloth", 0f, null);
            // its end
            float[][] end = new float[7][];
            for (int i = 0; i < 7; i++) {
                float t = i / 6f;
                float wave = (float) Math.sin(t * 5f + (s > 0 ? 0f : 1.4f)) * 0.3f;
                end[i] = add(add(add(at, (0.15f + 1.15f * t) * size, away), (0.1f + ends * t * (s > 0 ? 1f : 0.82f)) * size, DOWN), (0.12f + 0.3f * wave + 0.25f * t) * size, out);
            }
            strip(end, out, scaled(size, 0.6f, 0.95f, 1.15f, 1.25f, 1.35f, 1.4f, 1.15f), 0.16f, "cloth", 0.8f, at);
        }
        float[] top = add(add(at, -0.62f * size, up), 0.42f * size, out);
        float[] low = add(add(at, 0.62f * size, up), 0.42f * size, out);
        strip(new float[][]{low, lerp(low, top, 0.25f), lerp(low, top, 0.75f), top}, out, scaled(size, 0.75f, 1.12f, 1.12f, 0.75f), 0.75f * size, "cloth", 0f, null);
    }

    /** Cloth wound around the tail; around the forehead when the hair is loose. */
    private void bandage() {
        if (tied.isEmpty()) {
            float r = round();
            for (int turn = 0; turn < 2; turn++) {
                int n = near ? 24 : 12;
                float[][] line = new float[n + 1][];
                float[][] out = new float[n + 1][];
                for (int i = 0; i <= n; i++) {
                    double a = Math.toRadians(360.0 * i / n + 180);
                    float tilt = turn == 0 ? 0.28f : -0.34f;
                    float y = -6.55f + tilt * (float) Math.sin(a) + (turn == 0 ? -0.42f : 0.42f) + 0.25f * (float) Math.cos(a);
                    line[i] = onSquare(a, r + (turn == 0 ? 0.08f : 0f), y);
                    out[i] = unit(new float[]{line[i][0], 0f, line[i][2]});
                }
                float[] w = new float[n + 1];
                Arrays.fill(w, 1.5f);
                strip(line, out, w, 0.22f, "wrap", 0f, null);
            }
            float[] at = {1.6f, -6.5f, r + 0.3f};
            knotEnds(at, new float[]{0.2f, 0f, 1f}, "wrap", 4.6f);
            return;
        }
        for (Knot k : tied) {
            if (k.bun()) {
                float[] foot = foot(k);
                float[] lean = cross(k.to(), outward(k));
                ring(foot, unit(add(k.to(), 0.12f, lean)), k.r() + 0.04f, 0.95f, 0.3f, "wrap");
                ring(add(foot, 0.8f, k.to()), unit(add(k.to(), -0.16f, lean)), k.r() + 0.02f, 0.9f, 0.28f, "wrap");
                knotEnds(add(add(foot, k.r() + 0.25f, outward(k)), 0.4f, k.to()), outward(k), "wrap", 2.8f);
                continue;
            }
            Tail tail = tail(k);
            int turns = 5;
            for (int i = 0; i < turns; i++) {
                float s = 0.1f + i * 0.92f;
                float[] c = tail.at(s);
                float[] d = tail.way(s);
                float[] lean = cross(d, Math.abs(d[1]) > 0.8f ? new float[]{1f, 0f, 0f} : DOWN);
                d = unit(add(d, i % 2 == 0 ? 0.2f : -0.16f, lean));
                ring(c, d, tail.thick(s) + (i % 2) * 0.05f, 1.12f, 0.26f, "wrap", tail.free(s), k.at());
            }
            float s = 0.1f + (turns - 1) * 0.92f;
            float[] out = outward(k);
            float[] at = add(tail.at(s), tail.thick(s) + 0.15f, out);
            end(at, out, new float[]{0.1f, 1f, 0.12f}, 2.6f, 0.72f, "wrap", 0.9f);
            end(at, out, new float[]{-0.32f, 1f, 0.2f}, 1.9f, 0.66f, "wrap", 0.9f);
        }
    }

    /** How far out a band around the head lies: on the pressed hair, or on the skin where the sides are shaved. */
    private float round() {
        float[] found = new float[12];
        for (int i = 0; i < 12; i++) {
            found[i] = reach(way(i * 30f + 15f, 26f)) * (float) Math.cos(Math.toRadians(26)) * 0.96f;
        }
        Arrays.sort(found);
        return Math.min(4.98f, Math.max(4.22f, found[4] + 0.2f));
    }

    /** A small knot and its two loose ends. */
    private void knotEnds(float[] at, float[] out, String paint, float length) {
        out = unit(out);
        float[] side = unit(cross(DOWN, out));
        end(at, out, add(scale(side, 0.3f), 1f, DOWN), length, 0.95f, paint, 0.85f);
        end(at, out, add(scale(side, -0.38f), 1f, DOWN), length * 0.76f, 0.9f, paint, 0.85f);
        ball(add(at, 0.1f, out), out, 0.62f, paint, 0f, null, 0f);
    }

    /** A strip hanging from {@code at}, swinging with the hair. */
    private void end(float[] at, float[] out, float[] way, float length, float w, String paint, float swing) {
        way = unit(way);
        float[][] line = new float[6][];
        float[] widths = new float[6];
        for (int i = 0; i < 6; i++) {
            float t = i / 5f;
            line[i] = add(add(at, length * t, way), 0.12f + 0.22f * (float) Math.sin(t * 5.5f + length), out);
            widths[i] = w * (i == 0 ? 0.6f : i == 5 ? 0.72f : 1f);
        }
        strip(line, out, widths, 0.14f, paint, swing, at);
    }

    /** Two round bells on a cord. */
    private void bells() {
        if (tied.isEmpty()) {
            float[] at = skin(70f, 20f, 0.6f);
            float[] out = way(70f, 8f);
            ball(at, out, 0.5f, "cord", 0f, null, 0f);
            float[] side = unit(cross(DOWN, out));
            bell(at, add(add(at, 0.75f, out), 0.5f, side), 2.1f, 0.98f);
            bell(at, add(add(at, 0.8f, out), -0.6f, side), 3.3f, 0.86f);
            loop(at, out, side);
            return;
        }
        for (Knot k : tied) {
            float r = k.r();
            float[] foot = foot(k);
            ring(foot, k.to(), r, 0.42f, 0.36f, "cord");
            ring(add(foot, 0.4f, k.to()), k.to(), r - 0.03f, 0.42f, 0.34f, "cord");
            float[] out = outward(k);
            if (out[1] < -0.6f) { // tied on top: they hang down beside it, not onto it
                out = unit(new float[]{k.at()[0] < -1f ? -1f : 1f, -0.1f, 0.25f});
            }
            float[] at = add(add(foot, r + 0.3f, out), k.bun() ? 0.4f : 0f, k.to());
            float[] side = unit(cross(DOWN, out));
            loop(at, out, side);
            bell(at, add(add(at, 0.65f, out), 0.55f, side), 1.9f, tied.size() > 1 ? 0.86f : 1f);
            bell(at, add(add(at, 0.75f, out), -0.6f, side), 3.0f, tied.size() > 1 ? 0.76f : 0.88f);
        }
    }

    /** The cord's own little bow. */
    private void loop(float[] at, float[] out, float[] side) {
        for (int s = -1; s <= 1; s += 2) {
            float[] far = add(add(add(at, 1.5f * s, side), -0.55f, DOWN), 0.3f, out);
            float[] low = add(add(add(at, 1.35f * s, side), 0.35f, DOWN), 0.35f, out);
            tube(new float[][]{add(at, 0.15f, out), lerp(at, far, 0.6f), far, low, lerp(at, low, 0.5f), add(at, 0.2f, out)}, 0.17f, "cord", 0f, null);
        }
    }

    private void bell(float[] from, float[] over, float drop, float size) {
        float[] top = add(over, drop - size, DOWN);
        float total = drop + size;
        float f = (drop - size) / total;
        tube(new float[][]{add(from, 0.1f, DOWN), lerp(add(from, 0.3f, DOWN), top, 0.5f), top}, 0.12f, "cord", 0.75f, from, 0f, f);
        ballAt(top, DOWN, 0.2f * size, "gold", 0.75f, from, f);
        turned(top, DOWN, new float[]{0.12f, 0.34f, 0.8f, 1.22f, 1.42f, 1.86f, 2.08f, 2.12f}, scaled(size, 0.1f, 0.62f, 0.96f, 1.0f, 1.0f, 0.78f, 0.34f, 0.02f),
                size, near ? 8 : 5, "bell", 0.75f, from, f);
    }

    /** Two lacquered sticks through the knot, crossed. */
    private void sticks() {
        if (tied.isEmpty()) {
            float[] at = skin(180f, 44f, 0.05f);
            float[] out = way(180f, 34f);
            stick(add(at, 0.1f, out), new float[]{0.80f, -0.62f, -0.12f}, 5.4f, true);
            stick(add(at, 0.5f, out), new float[]{-0.86f, -0.52f, -0.1f}, 5.0f, false);
            return;
        }
        for (Knot k : tied) {
            float size = tied.size() > 1 ? 0.8f : 1f;
            float[] side = unit(cross(k.to(), Math.abs(k.to()[1]) > 0.8f ? new float[]{0f, 0f, -1f} : new float[]{0f, -1f, 0f}));
            float[] up = unit(cross(side, k.to()));
            if (up[1] > 0f) {
                up = scale(up, -1f);
            }
            float[] at = k.bun() ? k.at() : add(k.at(), 0.15f, k.to());
            boolean left = tied.size() < 2 || k.at()[0] > 0f;
            float reach = (k.r() + 2.5f) * size;
            stick(add(at, 0.25f, k.to()), add(scale(side, left ? 0.86f : -0.86f), 0.55f, up), reach, true);
            if (tied.size() < 2) {
                stick(add(at, -0.2f, k.to()), add(scale(side, -0.8f), 0.62f, up), reach * 0.94f, false);
            }
        }
    }

    /** One stick through {@code at}: tapered below, a gold cap and a ball above, and maybe something small hanging from it. */
    private void stick(float[] at, float[] way, float reach, boolean hangs) {
        way = unit(way);
        float[] low = add(at, -reach, way);
        float[] high = add(at, reach * 0.8f, way);
        float[][] line = {low, lerp(low, high, 0.12f), lerp(low, high, 0.5f), lerp(low, high, 0.88f), high};
        tube(line, new float[]{0.07f, 0.2f, 0.27f, 0.3f, 0.3f}, "lacquer", 0f, null, 0f, 0f);
        tube(new float[][]{add(high, -0.62f, way), add(high, -0.1f, way)}, 0.4f, "gold", 0f, null);
        ball(add(high, 0.45f, way), way, 0.62f, "bead", 0f, null, 0f);
        ball(add(high, 1.08f, way), way, 0.26f, "bead_gold", 0f, null, 0f);
        if (hangs) {
            float[] from = add(high, -0.35f, way);
            tube(new float[][]{from, add(from, 1f, DOWN), add(from, 2f, DOWN)}, 0.08f, "gold", 0.9f, from, 0f, 0.66f);
            ballAt(add(from, 1.1f, DOWN), DOWN, 0.28f, "bead_gold", 0.9f, from, 0.4f);
            ballAt(add(from, 1.75f, DOWN), DOWN, 0.36f, "bead", 0.9f, from, 0.6f);
            leaf(add(from, 1.95f, DOWN), DOWN, new float[]{0f, 0f, -1f}, 1.3f, 0.62f, "gold", 0.9f, from, 0.7f);
        }
    }

    /** A big bloom over the ear, a small one behind it, two leaves. */
    private void flower() {
        float[] out = unit(add(way(62f, 24f), 0.3f, new float[]{0f, 0f, -1f}));
        float[] at = skin(62f, 26f, 0.3f);
        float[] up = unit(cross(cross(out, new float[]{0f, -1f, 0f}), out));
        float[] side = cross(up, out);
        leaf(at, unit(add(add(scale(side, -0.9f), -0.55f, up), 0.05f, out)), out, 3.5f, 1.6f, "leaf", 0f, null, 0f);
        leaf(at, unit(add(add(scale(side, 0.35f), -1f, up), 0.05f, out)), out, 3.1f, 1.4f, "leaf", 0f, null, 0f);
        bloom(add(at, 0.25f, out), out, 2.55f, 0f);
        float[] back = unit(add(way(98f, 30f), 0.1f, new float[]{0f, -1f, 0f}));
        bloom(skin(98f, 34f, 0.35f), back, 1.6f, 25f);
    }

    private void bloom(float[] at, float[] out, float size, float turn) {
        float[] up = unit(cross(cross(out, new float[]{0f, -1f, 0f}), out));
        float[] side = cross(up, out);
        for (int round = 0; round < (near ? 2 : 1); round++) {
            float k = round == 0 ? 1f : 0.62f;
            float lift = round == 0 ? 0.16f : 0.55f;
            for (int i = 0; i < 5; i++) {
                double a = Math.toRadians(turn + i * 72 + round * 36);
                float[] way = add(scale(side, (float) Math.sin(a)), (float) Math.cos(a), up);
                float[][] line = new float[5][];
                float[] far = {0.05f, 0.34f, 0.66f, 0.9f, 1.04f};
                float[] high = {0f, lift * 0.75f, lift * 1.05f, lift * 0.95f, lift * 0.5f};
                float over = (i % 2) * 0.1f + round * 0.12f; // each lies over the next
                for (int j = 0; j < 5; j++) {
                    line[j] = add(add(at, far[j] * size * k, way), high[j] * size * 0.55f + over, out);
                }
                strip(line, out, scaled(size * k, 0.22f, 0.78f, 1.12f, 0.98f, 0.36f), 0.16f, "petal", 0f, null);
            }
        }
        float[] heart = add(at, 0.42f * size, out);
        ball(add(heart, -0.1f * size, out), out, 0.27f * size, "stamen", 0f, null, 0f);
        for (int i = 0; near && i < 6; i++) {
            double a = Math.toRadians(turn + i * 60 + 12);
            float[] way = add(scale(side, (float) Math.sin(a)), (float) Math.cos(a), up);
            float[] tip = add(add(heart, 0.34f * size, way), 0.12f * size, out);
            tube(new float[][]{heart, tip}, 0.07f, "stamen", 0f, null);
            ball(tip, out, 0.15f, "stamen", 0f, null, 0f);
        }
    }

    /** Two feathers hanging behind the ear. */
    private void feather() {
        float[] at = skin(96f, 8f, 0.25f);
        float[] out = way(96f, 0f);
        ball(at, out, 0.5f, "bead", 0f, null, 0f);
        plume(at, out, unit(new float[]{0.16f, 0.88f, 0.5f}), 7.2f, 1.75f);
        plume(add(at, 0.18f, out), unit(add(out, 0.25f, new float[]{0f, 0f, -1f})), unit(new float[]{0.2f, 1f, 0.05f}), 5.4f, 1.45f);
        ring(add(at, 0.35f, DOWN), DOWN, 0.36f, 0.4f, 0.2f, "cord");
    }

    private void plume(float[] at, float[] out, float[] way, float length, float w) {
        float[] shape = {0.10f, 0.12f, 0.66f, 0.95f, 1f, 0.92f, 0.74f, 0.42f, 0.03f};
        int n = shape.length - 1;
        float[][] line = new float[n + 1][];
        float[] widths = new float[n + 1];
        float[] across = unit(cross(way, out));
        for (int i = 0; i <= n; i++) {
            float t = (float) i / n;
            line[i] = add(add(add(at, 0.3f + length * t, way), 0.5f * (float) Math.sin(t * 2.6f), out), 0.55f * t * t, across);
            widths[i] = w * shape[i];
        }
        strip(line, out, widths, 0.24f, "feather", 0.7f, at);
    }

    /** Two strings of beads beside the face. */
    private void beads() {
        string(58f, 14f, 7, "bead", "bead_gold", "bead_white");
        string(76f, 16f, 5, "bead_wood", "bead", "bead_gold");
    }

    private void string(float az, float el, int count, String... kinds) {
        float[] at = skin(az, el, 0.2f);
        float[] out = way(az, 0f);
        ball(at, out, 0.36f, "bead_gold", 0f, null, 0f);
        float step = 1.02f;
        float total = 0.6f + count * step + 1.5f;
        float[][] line = new float[5][];
        for (int i = 0; i < 5; i++) {
            line[i] = hang(at, out, total * i / 4f);
        }
        tube(line, 0.1f, "cord", 0.6f, at, 0f, 1f);
        for (int i = 0; i < count; i++) {
            float s = 0.75f + i * step;
            boolean big = i % 3 == 0;
            ballAt(hang(at, out, s), DOWN, big ? 0.56f : 0.44f, kinds[i % kinds.length], 0.6f, at, s / total);
        }
        float s = 0.5f + count * step;
        turned(hang(at, out, s), DOWN, new float[]{0f, 0.2f, 0.9f, 1.7f, 1.72f}, new float[]{0.1f, 0.3f, 0.38f, 0.5f, 0.02f}, 1f, 5, "cord", 0.6f, at, s / total);
    }

    // ------------------------------------------------------------ the eight of 0.69.0

    /** A pair of horns from above the temples, leaning out and back. */
    private void horns() {
        horn(34f, 40f, new float[]{0.42f, -0.72f, -0.5f}, 5.1f, 0.95f);
        horn(-34f, 40f, new float[]{-0.42f, -0.72f, -0.5f}, 5.1f, 0.95f);
    }

    /** One horn: rooted in the skull (not in the hair), bending up and back to a point. */
    private void horn(float az, float el, float[] way, float length, float thick) {
        float[] at = new float[3];
        HairShape.onCap(az, el, -0.6f, at);
        way = unit(way);
        int n = near ? 8 : 4;
        float[][] line = new float[n + 1][];
        float[] r = new float[n + 1];
        float[] p = at;
        for (int i = 0; i <= n; i++) {
            float t = (float) i / n;
            line[i] = p;
            r[i] = thick * (1f - 0.94f * (float) Math.pow(t, 1.35f)) + (near && i % 2 == 1 && i < n - 1 ? 0.07f : 0f);
            way = unit(add(way, 1.5f / n, new float[]{0f, -0.45f, 0.55f}));
            p = add(p, length / n, way);
        }
        tube(line, r, "horn", 0f, null, 0f, 0f);
        float[] root = unit(sub(line[1], line[0]));
        ring(add(at, 0.75f, root), root, thick * 0.98f, 0.34f, 0.2f, "horn");
    }

    /** Two soft ears with a pale inside, standing on the hair. */
    private void catEars() {
        for (int s = -1; s <= 1; s += 2) {
            float[] at = skin(s * 62f, 62f, -0.9f);
            float[] up = unit(new float[]{s * 0.34f, -1f, 0.05f});
            float[] out = unit(new float[]{s * 0.28f, 0f, -1f});
            out = unit(add(out, -dot(out, up), up));
            float[][] line = new float[6][];
            float[][] in = new float[5][];
            float[] side = cross(up, out);
            for (int i = 0; i < 6; i++) {
                float t = i / 5f;
                line[i] = add(add(add(at, 4.1f * t, up), 0.25f * (float) Math.sin(t * 3f), scale(side, 1f)), 0.35f * t * t, out);
            }
            strip(line, out, new float[]{3.3f, 3.25f, 2.75f, 1.95f, 1.0f, 0.12f}, 1.15f, "fur", 0f, null);
            for (int i = 0; i < 5; i++) {
                float t = 0.16f + i / 4f * 0.62f;
                in[i] = add(add(add(at, 4.1f * t, up), 0.25f * (float) Math.sin(t * 3f), side), 0.42f + 0.3f * t, out);
            }
            strip(in, out, new float[]{1.7f, 1.85f, 1.5f, 0.95f, 0.16f}, 0.3f, "ear", 0f, null);
            for (int i = -1; i <= 1; i++) { // the tuft at its foot
                float[] foot = add(add(add(at, 0.55f, up), i * 0.6f, side), 0.5f, out);
                strip(new float[][]{foot, add(add(foot, 0.9f, up), 0.35f, out), add(add(add(foot, 1.7f, up), 0.3f, out), i * 0.35f, side)}, out,
                        new float[]{0.7f, 0.62f, 0.06f}, 0.2f, "down", 0f, null);
            }
        }
    }

    /** A cord around the head, a little higher in front. */
    private float cordRound(String paint, float w, float y) {
        float r = round();
        int n = near ? 24 : 12;
        float[][] line = new float[n + 1][];
        float[][] out = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            double a = Math.toRadians(360.0 * i / n + 180);
            line[i] = onSquare(a, r + 0.05f, y - 0.3f * (float) Math.cos(a));
            out[i] = unit(new float[]{line[i][0], 0f, line[i][2]});
        }
        float[] widths = new float[n + 1];
        Arrays.fill(widths, w);
        strip(line, out, widths, 0.24f, paint, 0f, null);
        return r;
    }

    /** A painted fox mask pushed to the side of the head, as people wear them at a festival. */
    private void foxMask() {
        float r = cordRound("cord", 0.62f, -5.9f);
        float[] out = unit(new float[]{1f, -0.18f, -0.34f});
        float[] up = unit(add(new float[]{0f, -1f, 0.16f}, -dot(new float[]{0f, -1f, 0.16f}, out), out));
        float[] side = cross(up, out);
        float[] at = {r + 0.75f, -6.1f, -0.7f};
        int n = near ? 9 : 5;
        float[][] line = new float[n + 1][];
        float[][] face = new float[n + 1][];
        float[] w = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float t = (float) i / n; // from the brow to the chin
            line[i] = add(add(at, 2.9f - 6.0f * t, up), 0.5f * (float) Math.sin(t * 3.1f) + (t > 0.5f ? 0.9f * (t - 0.5f) : 0f), out);
            face[i] = out;
            w[i] = 5.4f * (t < 0.12f ? 0.78f + 1.5f * t : t < 0.45f ? 0.96f + 0.1f * t : 1.005f - 1.25f * (t - 0.45f));
        }
        strip(line, face, w, 1.15f, "fox", 0f, null);
        float[] snout = add(add(at, -1.15f, up), 1.0f, out); // the muzzle
        turned(snout, unit(add(scale(out, 1f), 0.25f, scale(up, -1f))), new float[]{-0.4f, 0.5f, 1.1f, 1.35f}, new float[]{1.15f, 0.9f, 0.5f, 0.05f}, 1f, near ? 7 : 5, "china", 0f, null, 0f);
        ball(add(snout, 1.3f, unit(add(scale(out, 1f), 0.25f, scale(up, -1f)))), out, 0.3f, "lacquer", 0f, null, 0f);
        for (int s = -1; s <= 1; s += 2) {
            float[] foot = add(add(at, 2.3f, up), s * 1.75f, side);
            float[] way = unit(add(up, s * 0.22f, side));
            float[][] ear = {foot, add(add(foot, 1.1f, way), 0.1f, out), add(add(foot, 2.1f, way), 0.1f, out), add(foot, 3.2f, way)};
            strip(ear, out, new float[]{2.1f, 1.95f, 1.25f, 0.1f}, 0.6f, "china", 0f, null);
            strip(new float[][]{add(add(foot, 0.7f, way), 0.36f, out), add(add(foot, 1.4f, way), 0.42f, out), add(add(foot, 2.4f, way), 0.28f, out)}, out,
                    new float[]{0.95f, 0.85f, 0.1f}, 0.12f, "lacquer", 0f, null);
        }
        float[] tie = add(add(at, 0.3f, up), 2.55f, side);
        ball(tie, out, 0.4f, "bead", 0f, null, 0f);
        end(tie, out, new float[]{0f, 1f, 0.12f}, 4.2f, 0.5f, "cloth", 0.85f);
        end(tie, out, new float[]{0f, 1f, 0.42f}, 3.2f, 0.5f, "cloth", 0.85f);
    }

    /** Thick goggles pushed up onto the forehead. */
    private void goggles() {
        float r = cordRound("cloth", 1.5f, -6.3f);
        float[] out = unit(new float[]{0f, -0.16f, -1f});
        for (int s = -1; s <= 1; s += 2) {
            float[] at = {s * 1.95f, -6.55f, -r - 0.05f};
            float[] face = unit(add(out, s * 0.16f, new float[]{1f, 0f, 0f}));
            turned(at, face, new float[]{-0.2f, 0.25f, 0.95f, 1.2f, 1.22f}, new float[]{1.75f, 1.8f, 1.66f, 1.5f, 1.2f}, 1f, near ? 12 : 7, "steel", 0f, null, 0f);
            turned(at, face, new float[]{0.95f, 1.12f, 1.3f, 1.36f}, new float[]{1.34f, 1.2f, 0.6f, 0.02f}, 1f, near ? 12 : 7, "glass", 0f, null, 0f);
            ring(add(at, 0.35f, face), face, 1.78f, 0.5f, 0.24f, "strap");
            ball(add(add(at, 0.5f, face), s * 1.85f, new float[]{1f, 0f, 0f}), face, 0.3f, "gold", 0f, null, 0f);
        }
        tube(new float[][]{{-0.55f, -6.6f, -r - 0.55f}, {0f, -6.75f, -r - 0.7f}, {0.55f, -6.6f, -r - 0.55f}}, 0.26f, "steel", 0f, null);
    }

    /** Big headphones: a band over the crown and a cup on each ear. */
    private void headphones() {
        int n = near ? 14 : 8;
        float[][] line = new float[n + 1][];
        float[][] out = new float[n + 1][];
        float[] w = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float e = 14f + 152f * i / n;
            line[i] = e <= 90f ? skin(90f, e, 0.5f) : skin(-90f, 180f - e, 0.5f);
            w[i] = 1.15f;
        }
        smooth(line);
        smooth(line);
        for (int i = 0; i <= n; i++) {
            out[i] = unit(sub(line[i], CENTRE));
        }
        strip(line, out, w, 0.5f, "strap", 0f, null);
        for (int i = 0; i <= n; i++) {
            line[i] = add(line[i], 0.3f, out[i]);
            w[i] = 0.5f;
        }
        strip(line, out, w, 0.24f, "lacquer", 0f, null);
        for (int s = -1; s <= 1; s += 2) {
            float[] at = skin(s * 90f, 2f, 0f);
            at = new float[]{s * Math.min(6.4f, Math.max(4.1f, Math.abs(at[0]))), -3.9f, 0.1f};
            float[] face = {s, 0f, 0f};
            turned(at, face, new float[]{-0.5f, 0.1f, 0.55f, 0.6f}, new float[]{1.7f, 2.05f, 1.9f, 1.6f}, 1f, near ? 12 : 7, "strap", 0f, null, 0f);
            turned(at, face, new float[]{0.5f, 1.15f, 1.5f, 1.55f}, new float[]{1.72f, 1.62f, 1.15f, 0.02f}, 1f, near ? 12 : 7, "lacquer", 0f, null, 0f);
            ring(add(at, 1.2f, face), face, 1.28f, 0.3f, 0.2f, "steel");
            tube(new float[][]{line[s > 0 ? 0 : n], add(at, 0.75f, face)}, 0.3f, "steel", 0f, null);
        }
    }

    /** A ring of small flowers and leaves resting on the hair. */
    private void flowerCrown() {
        int n = 11;
        float[][] line = new float[n * 2 + 1][];
        for (int i = 0; i <= n * 2; i++) {
            float a = 360f * (i % (n * 2)) / (n * 2);
            line[i] = skin(a, 31f + 5f * (float) Math.cos(Math.toRadians(a)), 0.15f);
        }
        smooth(line);
        line[0] = line[n * 2] = scale(add(line[1], 1f, line[n * 2 - 1]), 0.5f);
        tube(line, 0.3f, "leaf", 0f, null);
        for (int i = 0; i < n; i++) {
            float[] at = line[i * 2];
            float[] out = unit(add(sub(at, CENTRE), 0.6f, new float[]{0f, -1f, 0f}));
            float size = i == 0 ? 1.35f : i % 3 == 0 ? 1.2f : 0.95f;
            blossom(add(at, 0.25f, out), out, size, i * 29f, i % 3 == 1);
            float[] on = line[i * 2 + 1];
            float[] away = unit(sub(on, CENTRE));
            float[] along = unit(sub(line[i * 2 + 2 > n * 2 ? 1 : i * 2 + 2], on));
            leaf(on, unit(add(along, i % 2 == 0 ? 0.7f : -0.8f, DOWN)), away, 1.9f, 0.9f, "leaf", 0f, null, 0f);
            leaf(on, unit(add(scale(along, -1f), i % 2 == 0 ? -0.8f : 0.6f, DOWN)), away, 1.6f, 0.8f, "leaf", 0f, null, 0f);
        }
    }

    /** Five petals and a heart. */
    private void blossom(float[] at, float[] out, float size, float turn, boolean white) {
        float[] up = square(out);
        float[] side = cross(up, out);
        for (int i = 0; i < 5; i++) {
            double a = Math.toRadians(turn + i * 72);
            float[] way = add(scale(side, (float) Math.sin(a)), (float) Math.cos(a), up);
            float over = (i % 2) * 0.08f;
            strip(new float[][]{add(at, over, out), add(add(at, 0.55f * size, way), 0.22f * size + over, out), add(add(at, 1.05f * size, way), 0.1f * size + over, out)}, out,
                    scaled(size, 0.3f, 1.05f, 0.4f), 0.16f, white ? "petal_white" : "petal", 0f, null);
        }
        ball(add(at, 0.25f * size, out), out, 0.27f * size, "stamen", 0f, null, 0f);
    }

    /** A plain wide band over the head from ear to ear. */
    private void hairband() {
        int n = near ? 16 : 8;
        float[][] line = new float[n + 1][];
        float[][] out = new float[n + 1][];
        float[] w = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float e = -4f + 188f * i / n;
            line[i] = e <= 90f ? skin(74f, e, 0.75f) : skin(-74f, 180f - e, 0.75f);
            w[i] = 2.1f - 1.0f * (float) Math.pow(Math.abs(2f * i / n - 1f), 4);
        }
        smooth(line);
        smooth(line);
        for (int i = 0; i <= n; i++) {
            out[i] = unit(sub(line[i], CENTRE));
        }
        strip(line, out, w, 0.42f, "cloth", 0f, null);
    }

    /** Down from a place on the hair, a little away from what is below it. */
    private static float[] hang(float[] at, float[] out, float s) {
        return add(add(at, s, DOWN), 0.35f + 0.25f * Math.min(1f, s / 3f), out);
    }

    // ------------------------------------------------------------ where things go

    /** The way from the middle of the head: azimuth 0 the face, 90 their left, elevation 90 the crown. */
    private static float[] way(float azimuth, float elevation) {
        double a = Math.toRadians(azimuth);
        double e = Math.toRadians(elevation);
        return new float[]{(float) (Math.sin(a) * Math.cos(e)), (float) -Math.sin(e), (float) (-Math.cos(a) * Math.cos(e))};
    }

    /** A place on the hair as it lies there (most of it: a spike that sticks out doesn't count), {@code over} above it. */
    private float[] skin(float azimuth, float elevation, float over) {
        float[] found = new float[9];
        int n = 0;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                found[n++] = reach(way(azimuth + i * 7f, elevation + j * 7f));
            }
        }
        Arrays.sort(found);
        float[] bare = new float[3];
        HairShape.onCap(azimuth, elevation, -0.5f, bare);
        float r = Math.max(found[5], len(sub(bare, CENTRE)));
        return add(CENTRE, r + over, way(azimuth, elevation));
    }

    /** How far out the hair goes on a line from the middle of the head. */
    private float reach(float[] d) {
        float[] p = hair.points();
        int[] f = hair.faces();
        float best = 0f;
        float oy = CENTRE[1] / 16f;
        for (int i = 0; i < f.length; i += 4) {
            for (int half = 0; half < 2; half++) {
                int a = f[i] * HairShape.POINT;
                int b = f[i + 1 + half] * HairShape.POINT;
                int c = f[i + 2 + half] * HairShape.POINT;
                float e1x = p[b] - p[a], e1y = p[b + 1] - p[a + 1], e1z = p[b + 2] - p[a + 2];
                float e2x = p[c] - p[a], e2y = p[c + 1] - p[a + 1], e2z = p[c + 2] - p[a + 2];
                float hx = d[1] * e2z - d[2] * e2y, hy = d[2] * e2x - d[0] * e2z, hz = d[0] * e2y - d[1] * e2x;
                float det = e1x * hx + e1y * hy + e1z * hz;
                if (Math.abs(det) < 1e-9f) {
                    continue;
                }
                float sx = -p[a], sy = oy - p[a + 1], sz = -p[a + 2];
                float u = (sx * hx + sy * hy + sz * hz) / det;
                if (u < 0f || u > 1f) {
                    continue;
                }
                float qx = sy * e1z - sz * e1y, qy = sz * e1x - sx * e1z, qz = sx * e1y - sy * e1x;
                float v = (d[0] * qx + d[1] * qy + d[2] * qz) / det;
                if (v < 0f || u + v > 1f) {
                    continue;
                }
                best = Math.max(best, (e2x * qx + e2y * qy + e2z * qz) / det);
            }
        }
        return best * 16f;
    }

    /** A point on a rounded square around the head. */
    private static float[] onSquare(double a, float r, float y) {
        double x = Math.sin(a);
        double z = -Math.cos(a);
        double k = r / Math.pow(Math.pow(Math.abs(x), 8) + Math.pow(Math.abs(z), 8), 0.125);
        return new float[]{(float) (x * k), y, (float) (z * k)};
    }

    /** Where a tie goes: right on the knot, or around the lower half of a bun. */
    private static float[] foot(Knot k) {
        return k.bun() ? add(k.at(), -k.r() * 0.2f, k.to()) : k.at();
    }

    /** The side of a knot people see: up and back for what hangs behind, outward for what hangs beside the face. */
    private static float[] outward(Knot k) {
        float[] want = Math.abs(k.at()[0]) > 2.5f ? new float[]{Math.signum(k.at()[0]) * 0.55f, -0.35f, -0.9f} : new float[]{0f, k.to()[1] > 0.6f ? 0f : -0.85f, k.to()[1] > 0.6f ? 1f : 0.35f};
        if (k.to()[1] < -0.4f && Math.abs(k.at()[0]) < 2.5f) {
            want = new float[]{0f, -0.25f, -1f}; // on top of the head: it faces the way they look
        }
        float dot = dot(want, k.to());
        return unit(add(want, -dot, k.to()));
    }

    /** The hair below a knot: its middle line, how thick it is and how freely it moves, by the way along it. */
    private record Tail(float[][] line, float[] r, float length, float swing) {
        private float[] at(float s) {
            float t = Math.min(line.length - 1.001f, Math.max(0f, s / length * (line.length - 1)));
            int i = (int) t;
            return lerp(line[i], line[i + 1], t - i);
        }

        private float[] way(float s) {
            return unit(sub(at(s + 0.4f), at(Math.max(0f, s - 0.4f))));
        }

        private float thick(float s) {
            float t = Math.min(r.length - 1.001f, Math.max(0f, s / length * (r.length - 1)));
            int i = (int) t;
            return r[i] + (r[i + 1] - r[i]) * (t - i);
        }

        private float free(float s) {
            float f = Math.min(1f, s / length);
            return swing * f * (0.35f + 0.65f * f);
        }
    }

    /** A braid hangs in short plaits, one under the other: its middle line goes through all of them. */
    private Tail braid(Knot k, List<Lock> plaits, int n) {
        float far = 0f;
        for (Lock l : plaits) {
            far = Math.max(far, len(sub(middle(l), k.at())));
        }
        float[][] line = new float[n + 1][];
        float[] r = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float s = far * i / n;
            float[] sum = new float[3];
            float weight = 0f;
            float wide = 0f;
            for (Lock l : plaits) {
                float[] m = middle(l);
                float w = Math.max(0f, 1f - Math.abs(len(sub(m, k.at())) - s) / 1.6f);
                sum = add(sum, w, m);
                wide += w * l.width();
                weight += w;
            }
            line[i] = weight < 1e-3f ? i == 0 ? k.at() : line[i - 1] : scale(sum, 1f / weight);
            r[i] = weight < 1e-3f ? k.r() : 0.62f * wide / weight + 0.35f;
        }
        return new Tail(line, r, far, plaits.get(0).swing());
    }

    private static float[] middle(Lock l) {
        float[] sum = new float[3];
        for (int i = 0; i < l.pts().length; i++) {
            sum[i % 3] += l.pts()[i] / l.points();
        }
        return sum;
    }

    private Tail tail(Knot k) {
        int n = 10;
        List<Lock> plaits = locks.stream().filter(l -> !l.front() && l.swing() > 0.3f && len(sub(l.pivot(), k.at())) < 1.5f).toList();
        if (plaits.stream().filter(l -> len(sub(new float[]{l.pts()[0], l.pts()[1], l.pts()[2]}, k.at())) > 3f).count() > plaits.size() / 2 && !plaits.isEmpty()) {
            return braid(k, plaits, n);
        }
        List<float[][]> lines = new ArrayList<>();
        List<Lock> own = new ArrayList<>();
        for (Lock l : locks) {
            if (!l.front() && l.swing() > 0.3f && len(sub(l.pivot(), k.at())) < 1.5f && l.points() > 2) {
                float[] last = {l.pts()[l.pts().length - 3], l.pts()[l.pts().length - 2], l.pts()[l.pts().length - 1]};
                if (len(sub(last, k.at())) > 4.5f) {
                    own.add(l);
                    lines.add(HairShape.spline(l.pts(), n));
                }
            }
        }
        if (own.isEmpty()) {
            float[][] line = new float[n + 1][];
            float[] r = new float[n + 1];
            for (int i = 0; i <= n; i++) {
                line[i] = add(k.at(), i, k.to());
                r[i] = k.r();
            }
            return new Tail(line, r, n, 0f);
        }
        float[][] line = new float[n + 1][3];
        float[] r = new float[n + 1];
        float length = 0f;
        float swing = 0f;
        for (int i = 0; i <= n; i++) {
            for (float[][] l : lines) {
                line[i] = add(line[i], 1f / lines.size(), l[i]);
            }
            float most = 0f;
            float all = 0f;
            for (int j = 0; j < lines.size(); j++) {
                Lock l = own.get(j);
                float w = l.width() * HairShape.profile((float) i / n, l.bulge(), l.base(), l.tip()) / 2f;
                float reach = Math.min(2.3f, len(sub(lines.get(j)[i], line[i])) + w * 0.62f + 0.12f);
                most = Math.max(most, reach);
                all += reach / lines.size();
            }
            r[i] = 0.4f * most + 0.6f * all;
            length += i == 0 ? 0f : len(sub(line[i], line[i - 1]));
        }
        for (Lock l : own) {
            swing = Math.max(swing, l.swing());
        }
        return new Tail(line, r, length, swing);
    }

    // ------------------------------------------------------------ pieces

    private void strip(float[][] line, float[] out, float[] w, float thick, String paint, float swing, float[] pivot) {
        float[][] outs = new float[line.length][];
        Arrays.fill(outs, out);
        strip(line, outs, w, thick, paint, swing, pivot);
    }

    /** A flat piece along a line: broad across, thickest in the middle, its face to {@code out}. */
    private void strip(float[][] line, float[][] out, float[] w, float thick, String paint, float swing, float[] pivot) {
        int n = line.length - 1;
        float[] along = along(line);
        Piece piece = new Piece(paint, new float[]{0f, 0.5f, 1f, 0.5f, 0f});
        for (int i = 0; i <= n; i++) {
            float[] d = unit(sub(line[Math.min(i + 1, n)], line[Math.max(i - 1, 0)]));
            float[] face = unit(add(out[i], -dot(out[i], d), d));
            float[] side = cross(d, face);
            float t = thick / 2f * Math.min(1f, 0.35f + w[i]);
            piece.add(line[i], d, new float[][]{add(line[i], -w[i] / 2f, side), add(line[i], t, face), add(line[i], w[i] / 2f, side), add(line[i], -t, face)},
                    along[i], swing, pivot, along[i], i == 0 ? -1 : i == n ? 1 : 0);
        }
        piece.done();
    }

    private void tube(float[][] line, float r, String paint, float swing, float[] pivot) {
        tube(line, r, paint, swing, pivot, 0f, 1f);
    }

    private void tube(float[][] line, float r, String paint, float swing, float[] pivot, float f0, float f1) {
        float[] all = new float[line.length];
        Arrays.fill(all, r);
        tube(line, all, paint, swing, pivot, f0, f1);
    }

    /** A round piece along a line; it swings from {@code f0} to {@code f1} of the way along what it is part of. */
    private void tube(float[][] line, float[] r, String paint, float swing, float[] pivot, float f0, float f1) {
        int n = line.length - 1;
        int sides = near ? 5 : 3;
        float[] along = along(line);
        float[] us = new float[sides + 1];
        for (int j = 0; j <= sides; j++) {
            us[j] = (float) j / sides;
        }
        Piece piece = new Piece(paint, us);
        float[] up = null;
        for (int i = 0; i <= n; i++) {
            float[] d = unit(sub(line[Math.min(i + 1, n)], line[Math.max(i - 1, 0)]));
            up = up == null ? square(d) : unit(add(up, -dot(up, d), d));
            piece.add(line[i], d, round(line[i], d, up, r[i], sides), along[i], swing, pivot, f0 + (f1 - f0) * along[i], i == 0 ? -1 : i == n ? 1 : 0);
        }
        piece.done();
    }

    /** A turned piece: rings of the radii {@code r} at the heights {@code h} from {@code at} along {@code axis}. */
    private void turned(float[] at, float[] axis, float[] h, float[] r, float size, int sides, String paint, float swing, float[] pivot, float f) {
        float[] us = new float[sides + 1];
        for (int j = 0; j <= sides; j++) {
            us[j] = (float) j / sides;
        }
        Piece piece = new Piece(paint, us);
        float[] up = square(axis);
        float most = h[h.length - 1] - h[0];
        for (int i = 0; i < h.length; i++) {
            float[] c = add(at, h[i] * size, axis);
            piece.add(c, axis, round(c, axis, up, r[i], sides), (h[i] - h[0]) / most, swing, pivot, f + (1f - f) * (h[i] - h[0]) / most * 0.3f, i == 0 ? -1 : i == h.length - 1 ? 1 : 0);
        }
        piece.done();
    }

    private void ball(float[] c, float[] axis, float r, String paint, float swing, float[] pivot, float f) {
        turned(add(c, -r, axis), axis, new float[]{0f, 0.3f, 1f, 1.7f, 2f}, scaled(r, 0.02f, 0.72f, 1f, 0.72f, 0.02f), r, near ? 7 : 4, paint, swing, pivot, f);
    }

    private void ballAt(float[] c, float[] axis, float r, String paint, float swing, float[] pivot, float f) {
        ball(c, axis, r, paint, swing, pivot, f);
    }

    /** A leaf (or a hammered gold drop): pointed at both ends. */
    private void leaf(float[] at, float[] way, float[] out, float length, float w, String paint, float swing, float[] pivot, float f) {
        float[][] line = new float[5][];
        float[] shape = {0.12f, 0.8f, 1f, 0.66f, 0.03f};
        for (int i = 0; i < 5; i++) {
            float t = i / 4f;
            line[i] = add(add(at, length * t, way), 0.35f * (float) Math.sin(t * 2.8f) * Math.min(1f, length / 2f), out);
        }
        strip(line, out, scaled(w, shape), 0.24f, paint, swing, pivot);
    }

    private void ring(float[] c, float[] axis, float r, float w, float thick, String paint) {
        ring(c, axis, r, w, thick, paint, 0f, null);
    }

    /** A band around an axis. */
    private void ring(float[] c, float[] axis, float r, float w, float thick, String paint, float free, float[] pivot) {
        int n = near ? 12 : 7;
        axis = unit(axis);
        float[] up = square(axis);
        float[] side = cross(axis, up);
        Piece piece = new Piece(paint, new float[]{0f, 0.12f, 0.88f, 1f, 0f});
        for (int i = 0; i <= n; i++) {
            double a = Math.PI * 2 * i / n;
            float[] out = add(scale(up, (float) Math.cos(a)), (float) Math.sin(a), side);
            float[] m = add(c, r, out);
            float[] d = add(scale(up, (float) -Math.sin(a)), (float) Math.cos(a), side);
            piece.add(m, d, new float[][]{add(add(m, -w / 2f, axis), -thick / 2f, out), add(add(m, -w * 0.38f, axis), thick / 2f, out), add(add(m, w * 0.38f, axis), thick / 2f, out),
                    add(add(m, w / 2f, axis), -thick / 2f, out)}, (float) i / n, -free, pivot, 0f, 0);
        }
        piece.done();
    }

    /** Rings of points joined into one inked piece. */
    private final class Piece {
        private final String paint;
        private final float[] us;
        private final int sides;
        private final int first = pointCount;
        private final List<float[]> middles = new ArrayList<>();
        private final List<Float> vs = new ArrayList<>();

        private Piece(String paint, float[] us) {
            this.paint = paint;
            this.us = us;
            this.sides = us.length - 1;
        }

        /** {@code swing} below zero: this much, all of it alike. {@code end}: -1 the first ring, 1 the last (the ink stands out past them). */
        private void add(float[] c, float[] d, float[][] ring, float v, float swing, float[] pivot, float f, int end) {
            float free = swing < 0f ? -swing : swing * f * (0.35f + 0.65f * f);
            moves |= free > 0f;
            float[] pv = pivot == null ? c : pivot;
            for (int ink = 0; ink < (near ? 2 : 1); ink++) {
                for (float[] q : ring) {
                    float[] p = q;
                    if (ink == 1) {
                        float[] o = sub(q, c);
                        p = HairOrnaments.add(HairOrnaments.add(q, INK / Math.max(1e-4f, len(o)), o), end * INK, d);
                    }
                    point(p, free, pv, f);
                }
            }
            middles.add(c);
            vs.add(v);
        }

        private void done() {
            int row = near ? sides * 2 : sides;
            for (int i = 0; i + 1 < middles.size(); i++) {
                int a = first + i * row;
                float[] m = new float[3];
                for (int j = 0; j < sides; j++) {
                    for (int k = 0; k < 3; k++) {
                        m[k] += (points[(a + j) * HairShape.POINT + k] + points[(a + row + j) * HairShape.POINT + k]) * 8f / sides;
                    }
                }
                for (int j = 0; j < sides; j++) {
                    int k = (j + 1) % sides;
                    face(a + j, a + k, a + row + k, a + row + j, m, paint, us[j], us[j + 1], vs.get(i), vs.get(i + 1), false);
                    if (near) {
                        face(a + sides + j, a + sides + k, a + row + sides + k, a + row + sides + j, m, "ink", 0f, 1f, 0f, 1f, true);
                    }
                }
            }
        }
    }

    private void point(float[] p, float free, float[] pivot, float along) {
        if ((pointCount + 1) * HairShape.POINT > points.length) {
            points = Arrays.copyOf(points, points.length * 2);
        }
        int i = pointCount++ * HairShape.POINT;
        for (int k = 0; k < 3; k++) {
            points[i + k] = p[k] / 16f;
            points[i + 4 + k] = pivot[k] / 16f;
        }
        points[i + 3] = free;
        points[i + 7] = along;
    }

    /** The light in the paint comes from over their right shoulder, like the hair's. */
    private static final float[] LIGHT = unit(new float[]{-0.4f, -0.85f, -0.55f});

    /** One face, turned to look away from {@code m} (ink the other way, so only the far side of the outline is drawn). */
    private void face(int a, int b, int c, int d, float[] m, String paint, float u0, float u1, float v0, float v1, boolean ink) {
        float[] pa = at(a);
        float[] pb = at(b);
        float[] pc = at(c);
        float[] pd = at(d);
        float[] n = cross(sub(pc, pa), sub(pd, pb));
        float size = len(n);
        if (size < 1e-5f) {
            return;
        }
        n = scale(n, 1f / size);
        float[] middle = scale(add(add(pa, 1f, pb), 1f, add(pc, 1f, pd)), 0.25f);
        boolean outside = dot(n, sub(middle, m)) > 0f;
        if (!outside) {
            n = scale(n, -1f);
        }
        if ((faceCount + 1) * 8 > uv.length) {
            faces = Arrays.copyOf(faces, faces.length * 2);
            uv = Arrays.copyOf(uv, uv.length * 2);
            normals = Arrays.copyOf(normals, normals.length * 2);
        }
        int f = faceCount++;
        boolean turned = outside == ink;
        faces[f * 4] = a;
        faces[f * 4 + 1] = turned ? d : b;
        faces[f * 4 + 2] = c;
        faces[f * 4 + 3] = turned ? b : d;
        float[] cell = cells().get(paint);
        float lit = dot(n, LIGHT);
        int step = ink ? 0 : lit > 0.3f ? 0 : lit > -0.35f ? 1 : 2;
        float left = cell[0] + step * (cell[2] + 1) + 0.1f;
        float top = cell[1] + 0.1f;
        float[] us = {left + u0 * (cell[2] - 0.2f), left + u1 * (cell[2] - 0.2f)};
        float[] vs = {top + v0 * (cell[3] - 0.2f), top + v1 * (cell[3] - 0.2f)};
        int i = f * 8;
        uv[i] = us[0] / width;
        uv[i + 1] = vs[0] / height;
        uv[i + 2] = (turned ? us[0] : us[1]) / width;
        uv[i + 3] = (turned ? vs[1] : vs[0]) / height;
        uv[i + 4] = us[1] / width;
        uv[i + 5] = vs[1] / height;
        uv[i + 6] = (turned ? us[1] : us[0]) / width;
        uv[i + 7] = (turned ? vs[0] : vs[1]) / height;
        // Minecraft's own light: every face looks up a little, as the hair's do; ink is never lit
        n = ink ? new float[]{0f, -1f, 0f} : unit(add(n, -0.25f, DOWN));
        System.arraycopy(n, 0, normals, f * 3, 3);
    }

    private float[] at(int point) {
        int i = point * HairShape.POINT;
        return new float[]{points[i] * 16f, points[i + 1] * 16f, points[i + 2] * 16f};
    }

    // ------------------------------------------------------------ small sums

    private static float[] along(float[][] line) {
        float[] out = new float[line.length];
        for (int i = 1; i < line.length; i++) {
            out[i] = out[i - 1] + len(sub(line[i], line[i - 1]));
        }
        float total = Math.max(1e-4f, out[line.length - 1]);
        for (int i = 0; i < out.length; i++) {
            out[i] /= total;
        }
        return out;
    }

    /** Takes the bumps out of a line felt on the hair. */
    private static void smooth(float[][] line) {
        float[][] was = line.clone();
        for (int i = 1; i + 1 < line.length; i++) {
            line[i] = add(scale(was[i], 0.5f), 0.25f, add(was[i - 1], 1f, was[i + 1]));
        }
    }

    /** Lifts a stiff thing lying along {@code line} onto the highest hair under it. */
    private static void over(float[][] line, float sag) {
        float most = 0f;
        for (float[] p : line) {
            most = Math.max(most, len(sub(p, CENTRE)));
        }
        for (int i = 0; i < line.length; i++) {
            float[] d = sub(line[i], CENTRE);
            float r = len(d);
            line[i] = add(CENTRE, Math.max(r, most - sag) / r, d);
        }
    }

    private static float[][] round(float[] c, float[] axis, float[] up, float r, int sides) {
        float[] side = cross(axis, up);
        float[][] out = new float[sides][];
        for (int j = 0; j < sides; j++) {
            double a = Math.PI * 2 * j / sides;
            out[j] = add(add(c, (float) Math.cos(a) * r, up), (float) Math.sin(a) * r, side);
        }
        return out;
    }

    /** Some direction square to {@code d}. */
    private static float[] square(float[] d) {
        float[] a = Math.abs(d[1]) > 0.8f ? new float[]{0f, 0f, -1f} : new float[]{0f, -1f, 0f};
        return unit(add(a, -dot(a, d), d));
    }

    private static float[] scaled(float k, float... v) {
        float[] out = v.clone();
        for (int i = 0; i < out.length; i++) {
            out[i] *= k;
        }
        return out;
    }

    private static float[] add(float[] a, float k, float[] b) {
        return new float[]{a[0] + k * b[0], a[1] + k * b[1], a[2] + k * b[2]};
    }

    private static float[] sub(float[] a, float[] b) {
        return add(a, -1f, b);
    }

    private static float[] scale(float[] a, float k) {
        return new float[]{a[0] * k, a[1] * k, a[2] * k};
    }

    private static float[] lerp(float[] a, float[] b, float t) {
        return add(scale(a, 1f - t), t, b);
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static float len(float[] a) {
        return (float) Math.sqrt(dot(a, a));
    }

    private static float[] unit(float[] a) {
        return scale(a, 1f / Math.max(1e-6f, len(a)));
    }

    // ------------------------------------------------------------ files

    /** Reads its files again next time (resource reload). */
    public static synchronized void clear() {
        cells = null;
        knots = null;
    }

    private static synchronized Map<String, float[]> cells() {
        if (cells == null) {
            JsonObject json = HairStyles.json(CELLS);
            Map<String, float[]> out = new HashMap<>();
            json.getAsJsonObject("cells").entrySet().forEach(e -> out.put(e.getKey(), HairStyles.floats(e.getValue().getAsJsonArray())));
            width = json.get("w").getAsInt();
            height = json.get("h").getAsInt();
            cells = out;
        }
        return cells;
    }

    /** Where a hairstyle is tied (nowhere: loose hair). */
    static synchronized List<Knot> knots(String style) {
        if (knots == null) {
            Map<String, List<Knot>> out = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : HairStyles.json(KNOTS).entrySet()) {
                List<Knot> list = new ArrayList<>();
                JsonArray all = e.getValue().getAsJsonArray();
                for (JsonElement one : all) {
                    JsonObject o = one.getAsJsonObject();
                    list.add(new Knot(HairStyles.floats(o.getAsJsonArray("at")), HairStyles.floats(o.getAsJsonArray("to")), o.get("r").getAsFloat(), o.has("bun")));
                }
                out.put(e.getKey(), List.copyOf(list));
            }
            knots = out;
        }
        return knots.getOrDefault(style, List.of());
    }
}
