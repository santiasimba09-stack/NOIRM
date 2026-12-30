package com.noirm.client.creator;

import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Random;

/**
 * The room you make yourself in ({@code tools/uigen/gen_dojo.py}): a garden through open doors, the room, what stands nearer. The three
 * slide against each other as you turn and swell a little as the camera comes close. Your clan's cloths hang beside the doorway.
 */
final class Dojo {
    enum Light {
        DAY("day", "sun", 0xFFFFFF, 0x3A2418), SUNSET("sunset", "dusk", 0xFFF1E2, 0x32100E), NIGHT("night", "moon", 0xBFCDF0, 0x05060E);

        final String key;
        final String icon;
        /** The light on you, and the shadow at your feet. */
        final int onYou;
        final int shade;

        Light(String key, String icon, int onYou, int shade) {
            this.key = key;
            this.icon = icon;
            this.onYou = onYou;
            this.shade = shade;
        }

        Light next() {
            return values()[(ordinal() + 1) % values().length];
        }

        ResourceLocation texture(String layer) {
            return Noirm.id("textures/gui/creator/" + layer + "_" + key + ".png");
        }
    }

    private static final ResourceLocation CLOTH = Noirm.id("textures/gui/creator/cloth.png");
    /** The sheets' size, the middle of the doorway, and where you stand, in their pixels. */
    private static final int SW = 1600;
    private static final int SH = 800;
    private static final float DOOR_X = 640;
    static final float FEET_Y = 684;

    private Light light = Light.SUNSET;
    private Light before = Light.SUNSET;
    private float fade = 1f;
    private final float[][] bits = new float[46][];
    private final Random random = new Random(9);
    private float time;

    Light light() {
        return light;
    }

    void next() {
        before = light;
        light = light.next();
        fade = 0f;
    }

    void set(Light to) {
        light = to;
        before = to;
        fade = 1f;
    }

    /** The light on you right now, between two times of day. */
    int onYou() {
        return com.noirm.client.ui.Theme.mix(0xFF000000 | before.onYou, 0xFF000000 | light.onYou, fade);
    }

    /** GUI pixels per sheet pixel for a screen. */
    static float scale(int w, int h, float cx) {
        return Math.max(h / 750f, Math.max((cx + 10) / (DOOR_X - 20), (w - cx + 10) / (SW - DOOR_X - 20)));
    }

    /**
     * @param cx   where you stand
     * @param feet the floor under you
     * @param turn how far you are turned, -1..1 (the room slides)
     * @param near how close the camera is, 0..1
     */
    void draw(GuiGraphics g, int w, int h, float cx, float feet, float turn, float near, String clan, float dt) {
        time += dt;
        fade = Math.min(1f, fade + dt / 14f);
        float k = scale(w, h, cx);
        if (fade < 1f) {
            layers(g, before, cx, feet, turn, near, k, clan, 1f);
        }
        layers(g, light, cx, feet, turn, near, k, clan, fade);
    }

    private void layers(GuiGraphics g, Light at, float cx, float feet, float turn, float near, float k, String clan, float a) {
        layer(g, at.texture("sky"), cx, feet, turn * 2.5f, 1f + near * 0.03f, k, a);
        layer(g, at.texture("room"), cx, feet, turn * 5f, 1f + near * 0.10f, k, a);
        cloths(g, at, cx, feet, turn * 5f, 1f + near * 0.10f, k, clan, a);
        layer(g, at.texture("front"), cx, feet, turn * 9f, 1f + near * 0.17f, k, a);
    }

    private static void layer(GuiGraphics g, ResourceLocation id, float cx, float feet, float slide, float grow, float k, float a) {
        g.pose().pushPose();
        place(g, cx, feet, slide, grow, k);
        RenderSystem.enableBlend();
        g.setColor(1f, 1f, 1f, a);
        g.blit(id, 0, 0, 0, 0, SW, SH, SW, SH);
        g.setColor(1f, 1f, 1f, 1f);
        g.pose().popPose();
    }

    /** Sheet pixels from here on. */
    private static void place(GuiGraphics g, float cx, float feet, float slide, float grow, float k) {
        g.pose().translate(cx + slide, feet, 0);
        g.pose().scale(k * grow, k * grow, 1f);
        g.pose().translate(-DOOR_X, -FEET_Y, 0);
    }

    /** Your clan's colours, hung either side of the doorway; they breathe a little. */
    private void cloths(GuiGraphics g, Light at, float cx, float feet, float slide, float grow, float k, String clan, float a) {
        if (clan.isEmpty()) {
            return;
        }
        int dye = com.noirm.client.ui.Theme.mix(0xFF000000 | Crests.colour(clan), at == Light.NIGHT ? 0xFF1A2040 : at == Light.SUNSET ? 0xFF7A2A20 : 0xFFFFFFFF,
                at == Light.NIGHT ? 0.45f : at == Light.SUNSET ? 0.22f : 0.06f);
        int mark = at == Light.NIGHT ? 0xFFB9BDD0 : at == Light.SUNSET ? 0xFFFFE0B0 : 0xFFF6ECD4;
        for (int side = -1; side <= 1; side += 2) {
            g.pose().pushPose();
            place(g, cx, feet, slide, grow, k);
            g.pose().translate(DOOR_X + side * 394, 166, 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(Mth.sin(time * 0.035f + side) * 0.7f));
            Desk.tint(g, Desk.alpha(dye, a));
            g.blit(CLOTH, -58, 0, 116, 316, 0, 0, 186, 510, 186, 510);
            Desk.untint(g);
            Crests.draw(g, clan, -40, 78, 80, Desk.alpha(mark, a * 0.92f));
            g.pose().popPose();
        }
    }

    /** What drifts through the light in front of the doorway: dust by day, leaves at sunset, fireflies at night. */
    void air(GuiGraphics g, float cx, float feet, float k, float dt, boolean front) {
        float reach = 330 * k;
        RenderSystem.enableBlend();
        for (int i = 0; i < bits.length; i++) {
            float[] b = bits[i];
            if (b == null || b[4] <= 0f || b[1] > feet + 20 * k * 2) {
                b = bits[i] = new float[] {cx + (random.nextFloat() * 2 - 1) * reach, feet - (b == null ? random.nextFloat() : 0.55f + random.nextFloat() * 0.5f) * 500 * k,
                        random.nextFloat(), random.nextFloat() * 6.28f, 300 + random.nextFloat() * 500};
            }
            if (b[2] > 0.72f != front) {
                continue;
            }
            b[4] -= dt;
            float in = Math.min(1f, b[4] / 60f);
            float x;
            switch (light) {
                case DAY -> {
                    b[0] += Mth.sin(time * 0.01f + b[3]) * 0.06f * dt;
                    b[1] += 0.05f * dt * (0.4f + b[2]);
                    float shine = 0.25f + 0.35f * (Mth.sin(time * 0.05f + b[3] * 3) * 0.5f + 0.5f);
                    diamond(g, b[0], b[1], 0.7f + b[2] * 0.7f, Desk.alpha(0xFFF6D8, shine * in));
                }
                case SUNSET -> {
                    if (i % 2 == 0) {
                        b[0] += (0.22f + Mth.sin(time * 0.03f + b[3]) * 0.35f) * dt;
                        b[1] += (0.28f + b[2] * 0.25f) * dt;
                        leaf(g, b[0], b[1], 1.6f + b[2] * 1.8f, time * 0.05f * (b[3] > 3 ? 1 : -1) + b[3], Desk.alpha(i % 3 == 0 ? 0xE0703A : i % 3 == 1 ? 0xB8362A : 0xF0A040, in));
                    } else {
                        b[1] += 0.04f * dt;
                        diamond(g, b[0], b[1], 0.6f + b[2] * 0.5f, Desk.alpha(0xFFD9A0, (0.2f + 0.35f * Mth.sin(time * 0.04f + b[3]) * Mth.sin(time * 0.04f + b[3])) * in));
                    }
                }
                case NIGHT -> {
                    if (i % 3 != 0) {
                        break;
                    }
                    b[0] += Mth.sin(time * 0.021f + b[3]) * 0.3f * dt;
                    b[1] += Mth.cos(time * 0.017f + b[3] * 2) * 0.18f * dt;
                    float glow = Math.max(0f, Mth.sin(time * 0.045f + b[3] * 4)) * in;
                    diamond(g, b[0], b[1], 3.4f, Desk.alpha(0x9BE07A, glow * 0.18f));
                    diamond(g, b[0], b[1], 1.1f, Desk.alpha(0xF0FFC0, glow));
                }
            }
        }
    }

    private static void diamond(GuiGraphics g, float x, float y, float r, int argb) {
        leaf(g, x, y, r, 0f, argb, 1f);
    }

    private static void leaf(GuiGraphics g, float x, float y, float r, float turn, int argb) {
        leaf(g, x, y, r, turn, argb, 0.5f + 0.4f * Mth.cos(turn * 1.7f));
    }

    private static void leaf(GuiGraphics g, float x, float y, float r, float turn, int argb, float squash) {
        var m = g.pose().last().pose();
        var out = g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        float c = Mth.cos(turn);
        float s = Mth.sin(turn);
        float[][] at = {{0, -r}, {-r * squash, 0}, {0, r}, {r * squash, 0}};
        for (float[] p : at) {
            out.vertex(m, x + p[0] * c - p[1] * s, y + p[0] * s + p[1] * c, 0).color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24).endVertex();
        }
    }
}
