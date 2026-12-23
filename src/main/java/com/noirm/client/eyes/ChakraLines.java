package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.client.BendyModel;
import com.noirm.client.vfx.Chakra;
import com.noirm.client.vfx.Noise;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The lines chakra runs through, inside a body (docs/WAVE_BOTH_EYES.md; the owner: "pale blue and goes wilder near the heart
 * and important points, closed ones appear black and a bit disconnected"): a coil that never rests round the heart and a
 * smaller one in the belly, a braid down the spine, strands to the crown, the eyes, the hands and the feet, and the 24
 * points. Each line rides its own bone, so it bends with the pose. The Byakugan sees them through everything
 * ({@link com.noirm.client.ByakuganVision}); the Gentle Gates light them on the skin ({@link HyugaLayer}).
 */
public final class ChakraLines {
    /** The bones a line can ride, with where its points are measured from. */
    private enum Frame { WAIST, CHEST, HEAD, RIGHT_ARM, LEFT_ARM, RIGHT_FOREARM, LEFT_FOREARM, RIGHT_LEG, LEFT_LEG, RIGHT_SHIN, LEFT_SHIN }

    /**
     * A line: through {@code at} (model pixels), {@code strands} threads braided {@code round} px about it, {@code wild} px of
     * unrest, belonging to a gate's {@code point} (they go dark together).
     */
    private record Line(Frame frame, int gate, int point, int strands, float round, float wild, float width, float[][] at) {}

    private record Point(Frame frame, int gate, int index, float x, float y, float z) {}

    static final int CHEST = 0, HEAD = 1, ARMS = 2, LEGS = 3;

    private static final Line[] LINES = {
            // the spine: belly to heart to throat to crown
            new Line(Frame.WAIST, CHEST, 4, 3, 0.5f, 0.3f, 0.34f, new float[][]{{0, 11.5f, 0}, {0, 9, 0}, {0, 6, 0}}),
            new Line(Frame.CHEST, CHEST, 3, 3, 0.55f, 0.7f, 0.36f, new float[][]{{0, 0, 0}, {0.4f, -1.5f, 0}, {0.8f, -3, 0}}),
            new Line(Frame.CHEST, CHEST, 0, 3, 0.45f, 0.6f, 0.34f, new float[][]{{0.8f, -3, 0}, {0.4f, -4.6f, 0}, {0, -6.2f, 0}}),
            new Line(Frame.HEAD, HEAD, 4, 2, 0.4f, 0.25f, 0.3f, new float[][]{{0, 0.2f, 0}, {0, -2, 0.4f}, {0, -4.2f, 0}}),
            new Line(Frame.HEAD, HEAD, 0, 2, 0.5f, 0.35f, 0.26f, new float[][]{{0, -4.2f, 0}, {0, -6.4f, 0.4f}, {0, -8.1f, 0}}),
            // to the eyes, and round the temples
            new Line(Frame.HEAD, HEAD, 1, 2, 0.3f, 0.3f, 0.24f, new float[][]{{0, -4.2f, 0}, {-1.2f, -4.6f, -2f}, {-2, -4, -4.1f}}),
            new Line(Frame.HEAD, HEAD, 1, 2, 0.3f, 0.3f, 0.24f, new float[][]{{0, -4.2f, 0}, {1.2f, -4.6f, -2f}, {2, -4, -4.1f}}),
            new Line(Frame.HEAD, HEAD, 2, 1, 0.2f, 0.35f, 0.22f, new float[][]{{0, -4.2f, 0}, {-2.6f, -5.4f, 0.4f}, {-4.1f, -4.5f, -0.4f}, {-2.2f, -4.2f, -4f}}),
            new Line(Frame.HEAD, HEAD, 3, 1, 0.2f, 0.35f, 0.22f, new float[][]{{0, -4.2f, 0}, {2.6f, -5.4f, 0.4f}, {4.1f, -4.5f, -0.4f}, {2.2f, -4.2f, -4f}}),
            // heart to shoulders, ribs
            new Line(Frame.CHEST, CHEST, 1, 2, 0.4f, 0.6f, 0.3f, new float[][]{{0.8f, -3, 0}, {-1.6f, -4.4f, -0.4f}, {-4.2f, -4.6f, 0}}),
            new Line(Frame.CHEST, CHEST, 2, 2, 0.4f, 0.6f, 0.3f, new float[][]{{0.8f, -3, 0}, {2.6f, -4.3f, -0.4f}, {4.2f, -4.6f, 0}}),
            new Line(Frame.CHEST, CHEST, 1, 1, 0.2f, 0.6f, 0.22f, new float[][]{{0.8f, -3, 0}, {-2.4f, -2.6f, -1.6f}, {-3.3f, -0.6f, -1.2f}, {-2.2f, 0.4f, -1f}}),
            new Line(Frame.CHEST, CHEST, 2, 1, 0.2f, 0.6f, 0.22f, new float[][]{{0.8f, -3, 0}, {3.0f, -2.4f, -1.6f}, {3.4f, -0.6f, -1.2f}, {2.2f, 0.4f, -1f}}),
            // belly to hips
            new Line(Frame.WAIST, LEGS, 0, 2, 0.4f, 0.3f, 0.28f, new float[][]{{0, 9, 0}, {-1.2f, 10.6f, 0}, {-1.9f, 12, 0}}),
            new Line(Frame.WAIST, LEGS, 1, 2, 0.4f, 0.3f, 0.28f, new float[][]{{0, 9, 0}, {1.2f, 10.6f, 0}, {1.9f, 12, 0}}),
            // the arms
            new Line(Frame.RIGHT_ARM, ARMS, 0, 3, 0.6f, 0.25f, 0.28f, new float[][]{{1, -0.6f, 0}, {-0.8f, 1, 0}, {-1, 4, 0}}),
            new Line(Frame.LEFT_ARM, ARMS, 1, 3, 0.6f, 0.25f, 0.28f, new float[][]{{-1, -0.6f, 0}, {0.8f, 1, 0}, {1, 4, 0}}),
            new Line(Frame.RIGHT_FOREARM, ARMS, 2, 3, 0.55f, 0.25f, 0.26f, new float[][]{{0, 0, 0}, {0, 2.5f, 0}, {0, 5.2f, 0}}),
            new Line(Frame.LEFT_FOREARM, ARMS, 3, 3, 0.55f, 0.25f, 0.26f, new float[][]{{0, 0, 0}, {0, 2.5f, 0}, {0, 5.2f, 0}}),
            // the hands: a line to each finger
            new Line(Frame.RIGHT_FOREARM, ARMS, 4, 1, 0, 0.2f, 0.18f, new float[][]{{0, 5, 0}, {-1.2f, 5.8f, -1f}, {-1.3f, 6.9f, -1.2f}}),
            new Line(Frame.RIGHT_FOREARM, ARMS, 4, 1, 0, 0.2f, 0.18f, new float[][]{{0, 5, 0}, {0, 6, 0}, {0, 7.1f, 0}}),
            new Line(Frame.RIGHT_FOREARM, ARMS, 4, 1, 0, 0.2f, 0.18f, new float[][]{{0, 5, 0}, {1.2f, 5.8f, 1f}, {1.3f, 6.9f, 1.2f}}),
            new Line(Frame.LEFT_FOREARM, ARMS, 5, 1, 0, 0.2f, 0.18f, new float[][]{{0, 5, 0}, {-1.2f, 5.8f, 1f}, {-1.3f, 6.9f, 1.2f}}),
            new Line(Frame.LEFT_FOREARM, ARMS, 5, 1, 0, 0.2f, 0.18f, new float[][]{{0, 5, 0}, {0, 6, 0}, {0, 7.1f, 0}}),
            new Line(Frame.LEFT_FOREARM, ARMS, 5, 1, 0, 0.2f, 0.18f, new float[][]{{0, 5, 0}, {1.2f, 5.8f, -1f}, {1.3f, 6.9f, -1.2f}}),
            // the legs
            new Line(Frame.RIGHT_LEG, LEGS, 2, 3, 0.65f, 0.2f, 0.3f, new float[][]{{0, 0, 0}, {0, 3, 0}, {0, 6, 0}}),
            new Line(Frame.LEFT_LEG, LEGS, 3, 3, 0.65f, 0.2f, 0.3f, new float[][]{{0, 0, 0}, {0, 3, 0}, {0, 6, 0}}),
            new Line(Frame.RIGHT_SHIN, LEGS, 4, 3, 0.55f, 0.2f, 0.28f, new float[][]{{0, 0, 0}, {0, 3, 0.2f}, {0, 5.6f, 0}, {0, 6, -2.4f}}),
            new Line(Frame.LEFT_SHIN, LEGS, 5, 3, 0.55f, 0.2f, 0.28f, new float[][]{{0, 0, 0}, {0, 3, 0.2f}, {0, 5.6f, 0}, {0, 6, -2.4f}})};

    private static final Point[] POINTS = {
            new Point(Frame.CHEST, CHEST, 0, 0, -4.8f, -2.1f), new Point(Frame.CHEST, CHEST, 1, -2.4f, -3, -2.1f), new Point(Frame.CHEST, CHEST, 2, 2.4f, -3, -2.1f),
            new Point(Frame.CHEST, CHEST, 3, 0, -0.8f, -2.1f), new Point(Frame.WAIST, CHEST, 4, 0, 8.6f, -2.1f), new Point(Frame.WAIST, CHEST, 5, 0, 7, 2.1f),
            new Point(Frame.HEAD, HEAD, 0, 0, -8.1f, 0), new Point(Frame.HEAD, HEAD, 1, 0, -6.2f, -4.1f), new Point(Frame.HEAD, HEAD, 2, -4.1f, -4.5f, -0.4f),
            new Point(Frame.HEAD, HEAD, 3, 4.1f, -4.5f, -0.4f), new Point(Frame.HEAD, HEAD, 4, 0, -0.9f, 4f), new Point(Frame.HEAD, HEAD, 5, 0, -1, -4.1f),
            new Point(Frame.RIGHT_ARM, ARMS, 0, -1, -0.4f, -2), new Point(Frame.LEFT_ARM, ARMS, 1, 1, -0.4f, -2), new Point(Frame.RIGHT_FOREARM, ARMS, 2, 0, 0.6f, 2),
            new Point(Frame.LEFT_FOREARM, ARMS, 3, 0, 0.6f, 2), new Point(Frame.RIGHT_FOREARM, ARMS, 4, 0, 4.8f, -2), new Point(Frame.LEFT_FOREARM, ARMS, 5, 0, 4.8f, -2),
            new Point(Frame.WAIST, LEGS, 0, -2.6f, 10.8f, -2.1f), new Point(Frame.WAIST, LEGS, 1, 2.6f, 10.8f, -2.1f), new Point(Frame.RIGHT_LEG, LEGS, 2, 0, 5.4f, -2.1f),
            new Point(Frame.LEFT_LEG, LEGS, 3, 0, 5.4f, -2.1f), new Point(Frame.RIGHT_SHIN, LEGS, 4, 0, 4.8f, -2.1f), new Point(Frame.LEFT_SHIN, LEGS, 5, 0, 4.8f, -2.1f)};

    /**
     * How to draw them.
     *
     * @param over   ordinary blending (the dark lines and the body of the light ones)
     * @param light  added on top (their glow)
     * @param row    the ramp of the light lines
     * @param closed the points as {@code Tenketsu.told} gives them, or null
     * @param power  how strongly chakra runs, 0-1 (thicker, wilder)
     * @param lift   blocks everything is moved towards the eye (it stays where it is on the screen), so that what lies inside
     *               the body shines out of the skin; 0 when it's drawn through everything anyway
     * @param detail 0 far away (one thread, no fingers), 1 near, 2 right in front of you
     * @param belly  the ramp of what runs in the belly and up the spine (a sealed beast's chakra), or -1: as the rest
     * @param sick   the ramp of the threads that have gone bad (poison, illness), or -1: none
     * @param hands  chakra gathers in the hands (a jutsu is on its way)
     */
    public record Look(VertexConsumer over, VertexConsumer light, int row, float[] closed, float power, float alpha, int detail, float time, int seed, float lift,
                       int belly, int sick, boolean hands) {
        public Look(VertexConsumer over, VertexConsumer light, int row, float[] closed, float power, float alpha, int detail, float time, int seed, float lift) {
            this(over, light, row, closed, power, alpha, detail, time, seed, lift, -1, -1, false);
        }
    }

    private ChakraLines() {}

    private static final Vector3f A = new Vector3f(), B = new Vector3f();
    static final Chakra.Strip STRIP = new Chakra.Strip();

    /** All of them, on {@code model} as it is posed now; {@code stack} stands where its root is drawn. */
    public static void draw(HumanoidModel<?> model, PoseStack stack, Look look) {
        for (Frame frame : Frame.values()) {
            stack.pushPose();
            enter(model, frame, stack);
            Matrix4f m = stack.last().pose();
            for (int i = 0; i < LINES.length; i++) {
                Line line = LINES[i];
                if (line.frame == frame && (look.detail > 0 || line.width > 0.2f)) {
                    line(m, line, look, i);
                }
            }
            if (frame == Frame.CHEST) {
                coil(m, 0.8f, -3f, 0f, 2.1f, 1.5f, CHEST, 0, 3, look, 71);
            } else if (frame == Frame.WAIST) {
                coil(m, 0f, 9f, 0f, 1.5f, 0.7f, CHEST, 4, 2, look, 97);
            } else if (frame == Frame.HEAD && look.detail > 0) {
                coil(m, 0f, -4.6f, 0f, 1.7f, 0.6f, HEAD, 1, 2, look, 113);
            } else if (look.hands && (frame == Frame.RIGHT_FOREARM || frame == Frame.LEFT_FOREARM)) {
                coil(m, 0f, 6f, 0f, 2.6f, 1.6f, ARMS, frame == Frame.RIGHT_FOREARM ? 4 : 5, 3, look, frame == Frame.RIGHT_FOREARM ? 131 : 151);
            }
            if (look.detail > 0) {
                for (Point point : POINTS) {
                    if (point.frame == frame) {
                        point(m, point, look);
                    }
                }
            }
            stack.popPose();
        }
    }

    private static void enter(HumanoidModel<?> model, Frame frame, PoseStack stack) {
        BendyModel<?> bendy = model instanceof BendyModel<?> b ? b : null;
        switch (frame) {
            case WAIST -> model.body.translateAndRotate(stack);
            case CHEST -> child(model.body, bendy == null ? null : bendy.upperTorso, 0, 6, stack);
            case HEAD -> model.head.translateAndRotate(stack);
            case RIGHT_ARM -> model.rightArm.translateAndRotate(stack);
            case LEFT_ARM -> model.leftArm.translateAndRotate(stack);
            case RIGHT_FOREARM -> child(model.rightArm, bendy == null ? null : bendy.rightForearm, -1, 4, stack);
            case LEFT_FOREARM -> child(model.leftArm, bendy == null ? null : bendy.leftForearm, 1, 4, stack);
            case RIGHT_LEG -> model.rightLeg.translateAndRotate(stack);
            case LEFT_LEG -> model.leftLeg.translateAndRotate(stack);
            case RIGHT_SHIN -> child(model.rightLeg, bendy == null ? null : bendy.rightShin, 0, 6, stack);
            case LEFT_SHIN -> child(model.leftLeg, bendy == null ? null : bendy.leftShin, 0, 6, stack);
        }
    }

    /** The lower half of a limb; a stiff vanilla limb just goes on down. */
    private static void child(ModelPart parent, ModelPart joint, float x, float y, PoseStack stack) {
        parent.translateAndRotate(stack);
        if (joint != null) {
            joint.translateAndRotate(stack);
        } else {
            stack.translate(x / 16f, y / 16f, 0);
        }
    }

    private static boolean dead(Look look, int gate, int point) {
        return look.closed != null && (look.closed[8] > 0 || look.closed[gate] >= point + 0.75f);
    }

    /** Is its whole gate shut: then what still runs there barely runs. */
    private static float runs(Look look, int gate) {
        return look.closed != null && look.closed[gate + 4] > 0 ? 0.35f : 1f;
    }

    private static void line(Matrix4f m, Line line, Look look, int index) {
        boolean dead = dead(look, line.gate, line.point);
        int strands = look.detail == 0 ? 1 : line.strands;
        int steps = (line.at.length - 1) * (look.detail == 2 ? 6 : look.detail == 1 ? 4 : 2);
        float wild = line.wild * (0.7f + 0.9f * look.power) * (dead ? 0.15f : 1f);
        for (int s = 0; s < strands; s++) {
            float phase = 6.2831853f * s / Math.max(1, strands) + index;
            STRIP.clear();
            for (int i = 0; i <= steps; i++) {
                float t = i / (float) steps;
                B.set(0, 0, 0);
                along(line.at, t, B);
                // held together at both ends, loose between
                float loose = (float) Math.sin(Math.PI * t);
                float turn = phase + t * 4.2f + look.time * 0.9f;
                float round = line.round * (0.25f + 0.75f * loose);
                float n = index * 7.3f + s * 3.1f + look.seed * 0.17f;
                B.x += (float) Math.cos(turn) * round + (Noise.noise(t * 4f + n, look.time * 1.7f, 1.5f) - 0.5f) * 2f * wild * loose;
                B.z += (float) Math.sin(turn) * round + (Noise.noise(t * 4f + n, look.time * 1.7f, 9.5f) - 0.5f) * 2f * wild * loose;
                B.y += (Noise.noise(t * 4f + n, look.time * 1.5f, 5.5f) - 0.5f) * wild * loose;
                B.div(16f);
                m.transformPosition(B);
                lift(look, B);
                STRIP.add(B.x, B.y, B.z);
            }
            int row = line.frame == Frame.WAIST || index == 1 || index == 2 ? spine(look) : look.row;
            if (look.sick >= 0 && (strands > 1 ? s == strands - 1 : index % 2 == 0)) {
                row = look.sick; // every braid carries one thread of it
            }
            strand(look, dead, line.width * (s == 0 ? 1f : 0.72f), runs(look, line.gate), index * 13 + s, row);
        }
    }

    /** Loops that never lie still round the heart (and, quieter, in the belly and behind the eyes). */
    private static void coil(Matrix4f m, float x, float y, float z, float radius, float wild, int gate, int point, int loops, Look look, int id) {
        boolean dead = dead(look, gate, point);
        int steps = look.detail == 2 ? 26 : look.detail == 1 ? 18 : 10;
        float beat = 1f + 0.12f * (float) Math.pow(Math.max(0, Math.sin(look.time * 6.6f)), 6); // the heart
        int count = look.detail == 0 ? 1 : loops, row = id == 71 || id == 97 ? spine(look) : look.row;
        boolean beast = look.belly >= 0 && id == 97; // what sleeps in the belly is far bigger than its host
        if (beast) {
            radius *= 1.7f;
            count += look.detail;
        }
        for (int l = 0; l < count; l++) {
            float lean = 1.1f * l + look.time * 0.35f * (l % 2 == 0 ? 1 : -1);
            STRIP.clear();
            for (int i = 0; i <= steps; i++) {
                float a = 6.2831853f * i / steps, n = id + l * 11.7f;
                // the noise runs in a circle too, so the loop closes
                float r = radius * beat * (1f + (dead ? 0.1f : wild * 0.42f * (0.7f + 0.6f * look.power))
                        * (Noise.fbm((float) Math.cos(a) * 1.6f + n, (float) Math.sin(a) * 1.6f + look.seed * 0.3f, look.time * 1.8f) * 2f - 1f));
                float cx = (float) Math.cos(a) * r, cy = (float) Math.sin(a) * r;
                float tilt = (float) Math.sin(lean) * 0.8f;
                B.set((x + cx * (float) Math.cos(lean)) / 16f, (y + cy) / 16f, (z + (cx * (float) Math.sin(lean) + cy * tilt) * 0.75f) / 16f);
                m.transformPosition(B);
                lift(look, B);
                STRIP.add(B.x, B.y, B.z);
            }
            strand(look, dead, beast ? 0.5f : 0.3f, runs(look, gate), id + l, l == 0 && look.sick >= 0 ? look.sick : row);
        }
        if (!dead) {
            A.set(x / 16f, y / 16f, z / 16f);
            m.transformPosition(A);
            lift(look, A);
            dot(look.light, A, radius * 2.4f / 16f * beat, row, Chakra.HALO, look.alpha * (0.35f + 0.35f * look.power) * runs(look, gate), id);
        }
    }

    private static void lift(Look look, Vector3f at) {
        if (look.lift > 0) {
            at.mul(1f - look.lift / Math.max(look.lift * 2, at.length()));
        }
    }

    /** The ramp of the belly, the spine and the heart: a sealed beast's own colour. */
    private static int spine(Look look) {
        return look.belly >= 0 ? look.belly : look.row;
    }

    /** What {@link #STRIP} holds, as one thread. */
    static void strand(Look look, boolean dead, float width, float runs, int seed, int row) {
        // (far away a thread would be thinner than a pixel: it never gets thinner than one)
        float w = Math.max(width / 16f * (1.2f + 0.6f * look.power), 0.0011f * STRIP.off()), far = STRIP.length() * 4;
        if (dead) {
            STRIP.draw(look.over, null, w * 1.15f, row, Chakra.DEAD_LINE, 0f, look.alpha, seed, far);
            return;
        }
        float a = look.alpha * runs;
        STRIP.draw(look.over, null, w, row, Chakra.LINE, 0.8f, a, seed, far);
        if (look.detail > 0) {
            STRIP.draw(look.light, null, w * 2.8f, row, Chakra.LINE, 1f, a * 0.35f, seed, far);
        }
    }

    private static void point(Matrix4f m, Point point, Look look) {
        A.set(point.x / 16f, point.y / 16f, point.z / 16f);
        m.transformPosition(A);
        lift(look, A);
        float size = 1.5f / 16f;
        if (dead(look, point.gate, point.index)) {
            // black, with a thin dark red edge
            dot(look.over, A, size * 1.5f, look.row, Chakra.DEAD_LINE, look.alpha, 3);
        } else {
            float beat = 0.75f + 0.25f * (float) Math.sin(look.time * 5f + point.index * 1.9f + point.gate);
            dot(look.light, A, size * 2.6f * beat, look.row, Chakra.HALO, look.alpha * runs(look, point.gate), 5);
            dot(look.light, A, size * beat, look.row, Chakra.HALO, look.alpha * runs(look, point.gate), 6);
        }
    }

    /** A square facing the eye round {@code at} (view space). */
    static void dot(VertexConsumer vc, Vector3f at, float size, int row, int mode, float alpha, int seed) {
        float h = size / 2;
        if (mode == Chakra.DEAD_LINE) { // no gaps in a dot: a short fat dead line, its middle
            Chakra.vertex(vc, null, null, at.x - h, at.y - h, at.z, 0, 0.02f, 0, 0, 1, row, mode, 0, alpha, 0, seed);
            Chakra.vertex(vc, null, null, at.x + h, at.y - h, at.z, 1, 0.02f, 0, 0, 1, row, mode, 0, alpha, 0, seed);
            Chakra.vertex(vc, null, null, at.x + h, at.y + h, at.z, 1, 0.03f, 0, 0, 1, row, mode, 0, alpha, 0, seed);
            Chakra.vertex(vc, null, null, at.x - h, at.y + h, at.z, 0, 0.03f, 0, 0, 1, row, mode, 0, alpha, 0, seed);
            return;
        }
        Chakra.vertex(vc, null, null, at.x - h, at.y - h, at.z, 0, 1, 0, 0, 1, row, mode, 0, alpha, 0, seed);
        Chakra.vertex(vc, null, null, at.x + h, at.y - h, at.z, 1, 1, 0, 0, 1, row, mode, 0, alpha, 0, seed);
        Chakra.vertex(vc, null, null, at.x + h, at.y + h, at.z, 1, 0, 0, 0, 1, row, mode, 0, alpha, 0, seed);
        Chakra.vertex(vc, null, null, at.x - h, at.y + h, at.z, 0, 0, 0, 0, 1, row, mode, 0, alpha, 0, seed);
    }

    /** A smooth way through {@code at} (Catmull-Rom), {@code t} 0-1, added to {@code out}. */
    static void along(float[][] at, float t, Vector3f out) {
        float f = t * (at.length - 1);
        int i = Math.min(at.length - 2, (int) f);
        f -= i;
        float[] p0 = at[Math.max(0, i - 1)], p1 = at[i], p2 = at[i + 1], p3 = at[Math.min(at.length - 1, i + 2)];
        out.x += spline(p0[0], p1[0], p2[0], p3[0], f);
        out.y += spline(p0[1], p1[1], p2[1], p3[1], f);
        out.z += spline(p0[2], p1[2], p2[2], p3[2], f);
    }

    private static float spline(float a, float b, float c, float d, float t) {
        return 0.5f * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
    }
}
