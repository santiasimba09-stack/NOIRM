package com.noirm.client.ink;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static com.noirm.client.ink.InkPass.*;

/**
 * A weapon filled with its holder's nature (Sasuke's lightning in the Kusanagi): lightning runs up the steel and jumps off it, fire licks
 * along the edge, water flows round it, wind makes it longer and thinner than the steel is, earth grows a crust of stone. Where the
 * blade runs is read off the weapon's own model, so it fits every weapon. In the first person it is drawn after your hands.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class InkBlades {
    private static final int KNOTS = 12;

    /** The blade's middle line over the hand, in the model's own measure: x, y, z and half its width at twelve places. */
    private record Line(float[][] at) {}

    private record Held(Vec3[] line, float[] wide, Nature nature, float much, float seed) {}

    private static final Map<BakedModel, Line> LINES_OF = new WeakHashMap<>();
    private static final List<Held> IN_HAND = new ArrayList<>();
    private static final Matrix4f VIEW = new Matrix4f();

    private InkBlades() {}

    /** The world's view this frame (it only turns). */
    static void view(Matrix4f view) {
        VIEW.set(view);
        IN_HAND.clear();
    }

    private static Line lineOf(BakedModel model, ItemStack stack) {
        return LINES_OF.computeIfAbsent(model, m -> {
            float[][] low = new float[KNOTS][], high = new float[KNOTS][];
            List<float[]> points = new ArrayList<>();
            RandomSource random = RandomSource.create(42);
            float top = 0;
            for (BakedModel pass : m.getRenderPasses(stack, false)) {
                for (int side = -1; side < 6; side++) {
                    for (BakedQuad quad : pass.getQuads(null, side < 0 ? null : Direction.from3DDataValue(side), random, net.minecraftforge.client.model.data.ModelData.EMPTY, null)) {
                        int[] data = quad.getVertices();
                        int step = data.length / 4;
                        float[][] v = new float[4][];
                        for (int i = 0; i < 4; i++) {
                            v[i] = new float[] {Float.intBitsToFloat(data[i * step]), Float.intBitsToFloat(data[i * step + 1]), Float.intBitsToFloat(data[i * step + 2])};
                            top = Math.max(top, v[i][1]);
                        }
                        for (int i = 0; i < 4; i++) { // its edges too, so that a long plain face counts at every height
                            for (int k = 0; k < 8; k++) {
                                float f = k / 8f;
                                float[] a = v[i], b = v[(i + 1) % 4];
                                points.add(new float[] {Mth.lerp(f, a[0], b[0]), Mth.lerp(f, a[1], b[1]), Mth.lerp(f, a[2], b[2])});
                            }
                        }
                    }
                }
            }
            float foot = Math.min(0.72f, top - 0.2f), high0 = top;
            if (points.isEmpty() || high0 < 0.55f) {
                return new Line(null);
            }
            for (float[] q : points) {
                int i = Math.round((q[1] - foot) / (high0 - foot) * (KNOTS - 1));
                if (i >= 0 && i < KNOTS) {
                    if (low[i] == null) {
                        low[i] = q.clone();
                        high[i] = q.clone();
                    }
                    for (int k = 0; k < 3; k++) {
                        low[i][k] = Math.min(low[i][k], q[k]);
                        high[i][k] = Math.max(high[i][k], q[k]);
                    }
                }
            }
            float[][] out = new float[KNOTS][];
            for (int i = 0; i < KNOTS; i++) {
                float y = Mth.lerp(i / (KNOTS - 1f), foot, high0);
                out[i] = low[i] == null ? i == 0 ? new float[] {0.5f, y, 0.5f, 0.03f} : new float[] {out[i - 1][0], y, out[i - 1][2], out[i - 1][3]}
                        : new float[] {(low[i][0] + high[i][0]) / 2, y, (low[i][2] + high[i][2]) / 2, Math.max(0.02f, (high[i][0] - low[i][0]) / 2)};
            }
            return new Line(out);
        });
    }

    /** From the item renderer, in the weapon's own place: {@code much} 0-1 of {@code nature} is in it. */
    public static void hold(ItemStack stack, ItemDisplayContext how, PoseStack pose, BakedModel model, Nature nature, float much) {
        boolean first = how.firstPerson();
        if (!first && how != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND && how != ItemDisplayContext.THIRD_PERSON_LEFT_HAND || InkWorld.stage != null) {
            return;
        }
        Line line = lineOf(model, stack);
        if (line.at == null) {
            return;
        }
        Matrix4f back = new Matrix4f(VIEW).invert().mul(pose.last().pose());
        Vec3[] at = new Vec3[KNOTS];
        float[] wide = new float[KNOTS];
        Vector3f v = new Vector3f();
        float scale = back.getScale(v).x;
        for (int i = 0; i < KNOTS; i++) {
            back.transformPosition(v.set(line.at[i][0], line.at[i][1], line.at[i][2]));
            at[i] = eye().add(v.x, v.y, v.z);
            wide[i] = line.at[i][3] * scale;
        }
        Held held = new Held(at, wide, nature, much, (System.identityHashCode(stack.getItem()) & 63) + (first ? 0 : 5));
        if (first) {
            IN_HAND.add(held);
        } else {
            draw(held);
        }
    }

    /** Your own hands are done: now what is in the blades. */
    public static void hands() {
        if (IN_HAND.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        InkPass.hands(mc, VIEW, RenderSystem.getProjectionMatrix(), () -> IN_HAND.forEach(InkBlades::draw));
        IN_HAND.clear();
    }

    /** With a shader pack the hands are drawn by the pack, and nobody says when: then it is done here, before the HUD. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void lateBlades(RenderGuiEvent.Pre event) {
        if (!IN_HAND.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            float wide = (float) mc.getWindow().getWidth() / mc.getWindow().getHeight();
            InkPass.hands(mc, VIEW, new Matrix4f().setPerspective(70 * Mth.DEG_TO_RAD, wide, 0.05f, 200), () -> IN_HAND.forEach(InkBlades::draw));
            IN_HAND.clear();
        }
    }

    private static void draw(Held h) {
        float time = (InkWorld.clock + Minecraft.getInstance().getFrameTime()) / 20f, much = h.much;
        Vec3[] at = h.line;
        Vec3 foot = at[0], tip = at[KNOTS - 1], along = tip.subtract(foot).normalize();
        float length = (float) tip.distanceTo(foot), seed = h.seed;
        int beat = Mth.floor(time * 12);
        switch (h.nature) {
            case LIGHTNING -> {
                InkTones t = InkLooks.tones(InkLook.LIGHTNING);
                for (int i = 0; i < 3; i++) { // threads that run the whole steel and never lie still
                    int step = beat / 2 + i;
                    float from = i == 0 ? 0 : 0.35f * InkKinds.hash(seed + step * 3.1f + i), to = i == 0 ? 1.06f : 0.6f + 0.45f * InkKinds.hash(seed + step * 1.7f + i);
                    Vec3 a = on(h, from, seed + step + i), b = on(h, to, seed + step * 2 + i), d = b.subtract(a);
                    body(InkShapes.BOLT, BOLT, LIGHTNING, t).at(a).p(0.012f + 0.01f * much, 0.07f + 0.09f * much, 0.35f, 0).q((float) d.x, (float) d.y, (float) d.z, 0.35f).ink(0.012f).seed(seed + step * 5.3f + i * 11);
                }
                for (int i = 0; i < 3; i++) { // sparks that leap off it
                    int step = (beat + i * 2) / 3;
                    if (InkKinds.hash(seed + step * 7.7f + i * 3) < 0.25f + 0.4f * much) {
                        Vec3 a = on(h, InkKinds.hash(seed + step * 2.3f + i), 0), d = side(seed + step * 1.9f + i).scale(0.16 + 0.34 * much * InkKinds.hash(step + i));
                        body(InkShapes.BOLT, BOLT, LIGHTNING, t).at(a).p(0.01f, 0.09f, 0.4f, 0).q((float) d.x, (float) d.y, (float) d.z, 0.8f).ink(0.01f).seed(seed + step * 3.3f + i * 7);
                    }
                }
            }
            case FIRE -> {
                InkTones t = InkLooks.tones(InkLook.FIRE);
                int tongues = 5 + Math.round(length * 5);
                for (int i = 0; i < tongues; i++) { // small at the hand, wild at the tip
                    float k = (i + 0.5f) / tongues, s = (0.045f + 0.075f * k) * (0.5f + 0.6f * much);
                    body(InkShapes.ONE_FLAME, FLAMES, FIRE, t).at(on(h, k, 0)).turn(0, seed + i * 2.1f, 0).p(s * 1.5f, 2.6f + 1.2f * much, 0.5f, 2.2f).ink(0.014f).seed(seed + i * 3.7f).bothSides();
                }
                for (int i = 0; i < 3; i++) { // sparks go up from it
                    float u = Mth.frac(time * 1.3f + i / 3f);
                    Vec3 p = on(h, 0.3f + 0.7f * InkKinds.hash(seed + i + Mth.floor(time * 1.3f + i / 3f)), 0).add(side(seed + i * 9).scale(0.1 * u)).add(0, 0.15 + u * 0.55, 0);
                    body(InkShapes.BALL, LUMP, FIRE, t).at(p).size(0.02f * (1 - u) + 0.004f).seed(seed + i);
                }
            }
            case WATER -> {
                InkTones t = InkLooks.tones(InkLook.WATER);
                Body b = body(InkShapes.TUBE, SPINE, WATER, t).p(0, 1, 0.3f, 3.2f).size(1, 1, length).solid(0.62f).ink(0.014f).seed(seed);
                for (int i = 0; i < KNOTS; i++) {
                    float k = i / (KNOTS - 1f);
                    Vec3 p = on(h, k * 1.07f, 0);
                    b.spine(i, p.x, p.y, p.z, (wide(h, k) * 0.55f + 0.03f + 0.02f * Mth.sin(time * 9 - k * 11)) * (0.6f + 0.5f * much) * (i == KNOTS - 1 ? 0.2f : 1));
                }
                coil(h, t, WATER, time, 0.07f + 0.05f * much, 0.02f, 2.2f, seed);
                for (int i = 0; i < 4; i++) { // it drips
                    float c = time * 1.1f + i / 4f, u = Mth.frac(c);
                    Vec3 p = on(h, 0.2f + 0.8f * InkKinds.hash(seed + i * 5 + Mth.floor(c)), 0).add(0, -0.9 * u * u, 0);
                    body(InkShapes.BALL, LUMP, WATER, t).at(p).size(0.02f, 0.032f, 0.02f).life(1, u * 0.4f).ink(0.008f).seed(i);
                }
            }
            case WIND -> {
                InkTones t = InkLooks.tones(InkLook.WIND);
                float longer = 1 + 0.55f * much; // thinner and longer than the steel
                for (int layer = 0; layer < 2; layer++) {
                    Body b = body(InkShapes.TUBE, SPINE, WIND, t).p(0, 1, 0.12f, 5).size(1, 1, length * 2).solid(layer == 0 ? 0.85f : 0.4f).seed(seed + layer * 9).bothSides();
                    for (int i = 0; i < KNOTS; i++) {
                        float k = i / (KNOTS - 1f);
                        Vec3 p = on(h, k * longer, 0);
                        b.spine(i, p.x, p.y, p.z, (layer == 0 ? 0.022f : 0.05f) * (float) Math.pow(1 - k, 0.6) * (0.7f + 0.5f * much) + 0.003f);
                    }
                }
                coil(h, t, WIND, time * 1.8f, 0.1f + 0.05f * much, 0.012f, 3.1f, seed);
                coil(h, t, WIND, time * 1.8f + 0.5f, 0.15f + 0.07f * much, 0.009f, 2.3f, seed + 4);
            }
            case EARTH -> {
                InkTones t = InkLooks.tones(InkLook.EARTH);
                int stones = 6 + Math.round(length * 7);
                for (int i = 0; i < stones; i++) { // a crust that grows from the hand to the tip
                    float k = (i + 0.5f) / stones, up = Mth.clamp((much * 1.25f - k) * 5, 0, 1);
                    if (up > 0) {
                        float s = (0.05f + wide(h, k) * 0.5f) * up * (0.75f + 0.5f * InkKinds.hash(seed + i * 3.1f));
                        Vec3 p = on(h, k, 0).add(side(i * 1.7f).scale(wide(h, k) * 0.35));
                        body(InkShapes.ROCK, LUMP, STONE, t).at(p).facing(along).turn(i * 1.9f, 0, i * 2.7f).size(s, s * 0.8f, s * 1.35f).ink(0.014f).seed(seed + i);
                    }
                }
                for (int i = 0; i < 3; i++) {
                    float c = time * 0.8f + i / 3f, u = Mth.frac(c);
                    Vec3 p = on(h, 0.2f + 0.8f * InkKinds.hash(i * 5 + Mth.floor(c)), 0).add(0, -0.9 * u * u, 0);
                    body(InkShapes.ROCK, LUMP, STONE, t).at(p).turn(u * 5, u * 3, 0).size(0.018f * (1 - 0.5f * u)).seed(i);
                }
            }
            default -> { }
        }
    }

    /** A thread wound round the blade, running to the tip. */
    private static void coil(Held h, InkTones t, int stuff, float time, float wide, float thick, float turns, float seed) {
        Vec3 along = h.line[KNOTS - 1].subtract(h.line[0]).normalize(), side = Math.abs(along.y) > 0.9 ? new Vec3(1, 0, 0) : along.cross(new Vec3(0, 1, 0)).normalize(), up = along.cross(side);
        float run = Mth.frac(time * 0.9f);
        Body b = body(InkShapes.TUBE, SPINE, stuff, t).p(0, 1, 0.1f, 3).size(1, 1, 1).seed(seed).ink(stuff == WATER ? 0.01f : 0).bothSides();
        for (int i = 0; i < KNOTS; i++) {
            float k = i / (KNOTS - 1f), on = run * 1.3f - 0.3f + k * 0.45f, a = on * turns * Mth.TWO_PI + seed;
            Vec3 p = on(h, Mth.clamp(on, 0, 1.15f), 0).add(side.scale(Mth.cos(a) * wide)).add(up.scale(Mth.sin(a) * wide));
            b.spine(i, p.x, p.y, p.z, thick * Mth.sin(k * Mth.PI) * Mth.sin(Mth.clamp(run, 0, 1) * Mth.PI) + 0.0015f);
        }
    }

    /** The place {@code k} of the way up the blade (over 1: past the tip); with a {@code spread}, somewhere on its width. */
    private static Vec3 on(Held h, float k, float spread) {
        float s = Mth.clamp(k, 0, 1) * (KNOTS - 1);
        int i = Math.min(KNOTS - 2, (int) s);
        Vec3 p = h.line[i].lerp(h.line[i + 1], s - i);
        if (k > 1) {
            p = p.add(h.line[KNOTS - 1].subtract(h.line[0]).scale(k - 1));
        }
        return spread == 0 ? p : p.add(side(spread).scale(wide(h, k) * 0.8));
    }

    private static float wide(Held h, float k) {
        return h.wide[Mth.clamp(Math.round(k * (KNOTS - 1)), 0, KNOTS - 1)];
    }

    private static Vec3 side(float n) {
        float a = InkKinds.hash(n * 1.31f) * Mth.TWO_PI, y = InkKinds.hash(n * 2.17f + 5) * 2 - 1, r = Mth.sqrt(1 - y * y);
        return new Vec3(Mth.cos(a) * r, y, Mth.sin(a) * r);
    }
}
