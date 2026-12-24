package com.noirm.client.rinnegan;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.Theme;
import com.noirm.network.NoirmNetwork;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.sound.NoirmSounds;
import com.noirm.time.TimeFlow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Random;

/**
 * Black water without a shore, under a sky of slow rings: where somebody stands who should have died ({@code rinnegan/SageGift}). In
 * front of them sits a figure drawn only in light, with two ringed eyes. It says four things and asks one; for the answer one of its
 * eyes goes out, crosses the water, and opens in them.
 */
public final class SageScene extends Screen implements NoirmStyled {
    /** The world goes dark, the water comes (ms); one line fades in; how long the eye takes across the water, and the light at the end. */
    private static final int DARK = 1300, COMES = 2600, LINE = 700, CROSSES = 2600, FLASH = 350, AFTER = 1900;
    private static final int LINES = 4, ANSWERS = 3;
    /** Where the words stand (share of the view's height). */
    private static final float TEXT = 0.73f;
    private static final int LIGHT = 0xFFE4DAFF, GLOW = 0xFF8E78E8;
    /** The figure's strokes, its right half (x out from the middle, y up from the water; 1 = about half as tall as it sits). */
    private static final float[][] STROKES = {
            {.08f, 1.15f, .24f, 1.10f, .38f, 1.00f, .46f, .82f, .52f, .58f, .50f, .42f, .33f, .35f, .11f, .37f}, // shoulder and sleeve
            {.10f, .30f, .40f, .35f, .66f, .25f, .76f, .13f, .62f, .045f, .30f, .02f, 0f, .03f}, // the knee
            {.02f, 1.505f, .13f, 1.485f, .205f, 1.38f, .235f, 1.20f, .245f, .98f, .215f, .76f, .245f, .52f}, // hair
            {.07f, 1.47f, .15f, 1.33f, .165f, 1.12f, .145f, .93f}, // and the lock before the ear
            {.075f, 1.17f, .035f, 1.02f, 0f, .86f}, // the collar
            {.125f, 1.145f, .075f, .98f, .02f, .78f},
            {.31f, .90f, .335f, .70f, .275f, .52f, .13f, .43f}, // the fold of the arm
            {.41f, .74f, .445f, .56f, .40f, .44f},
            {.16f, .235f, .40f, .215f, .60f, .15f}, // folds over the legs
            {0f, .165f, .25f, .135f, .47f, .085f},
            {0f, .455f, .07f, .44f, .115f, .39f, .07f, .345f, 0f, .335f}, // the hands in its lap
    };
    /** How wide it is at each height, for the dark inside it. */
    private static final float[] BODY = {0f, .62f, .045f, .70f, .13f, .76f, .25f, .66f, .35f, .50f, .42f, .50f, .58f, .52f, .82f, .46f, 1.0f, .38f, 1.10f, .24f, 1.16f, .12f};

    private final long born = Anim.now();
    private final float[] stars = new float[170 * 4];
    private int line = -1, answer = -1, over = -1;
    private long lineAt, answeredAt;
    private boolean sent;
    /** The second time: he gives nothing, he asks what became of it ({@link #truth}: he knows). */
    private final boolean again;
    private final int truth;

    private SageScene(boolean again, int truth) {
        super(Component.translatable("screen.noirm.sage"));
        this.again = again;
        this.truth = truth;
        Random random = new Random(71);
        for (int i = 0; i < stars.length; i++) {
            stars[i] = random.nextFloat();
        }
    }

    static void open(boolean again, int truth) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof SageScene) {
            return;
        }
        mc.getSoundManager().stop();
        mc.setScreen(new SageScene(again, truth));
        play(NoirmSounds.RINNE_DROP.get(), 0.7f, 1f);
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ---------------------------------------------------------------- how it goes

    private long age() {
        return Anim.now() - born;
    }

    private void next() {
        if (answer >= 0 || line >= LINES || line >= 0 && Anim.now() - lineAt < LINE / 2) {
            return;
        }
        line++;
        lineAt = Anim.now();
        play(NoirmSounds.RINNE_BOWL.get(), 0.5f + 0.06f * line, 0.8f);
    }

    private void choose(int which) {
        if (answer < 0 && line == LINES && Anim.now() - lineAt > LINE) {
            answer = which;
            answeredAt = Anim.now();
            play(NoirmSounds.RINNE_BOWL.get(), 0.9f, 1f);
        }
    }

    /** Ms since the eye let go of its face; below 0 before that. */
    private long crossing() {
        return answer < 0 ? Long.MIN_VALUE / 2 : Anim.now() - answeredAt - (again ? AFTER * 3 : AFTER);
    }

    private void done() {
        if (!sent) {
            sent = true;
            TimeFlow.set(1f);
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.ANSWER, answer + 1));
            minecraft.setScreen(null);
        }
    }

    // ---------------------------------------------------------------- drawn

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        if (RinneOpening.canStop(minecraft)) {
            TimeFlow.set(0f);
        }
        long t = age();
        float dark = Mth.clamp(t / (float) DARK, 0f, 1f), here = Anim.easeInOutCubic(Mth.clamp((t - DARK) / (float) COMES, 0f, 1f));
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(0, 0, width, height, Theme.alpha(0xFF020106, dark));
        if (here > 0f) {
            float time = t / 1000f;
            water(g, time, here);
            figure(g, time, here);
        }
        if (line < 0 && t > DARK + COMES + 500) {
            next();
        }
        words(g, mx, my);
        long c = crossing();
        if (c > 0 && again) { // the light goes out of the water, and of him
            g.fill(0, 0, width, height, Theme.alpha(0xFF020106, Mth.clamp(c / (float) CROSSES, 0f, 1f)));
        } else if (c > 0) {
            cross(g, c);
        }
        g.pose().popPose();
        if (c > CROSSES + FLASH) {
            done();
        }
    }

    private float horizon() {
        return height * 0.60f;
    }

    /** The sky, and the same sky upside down in the water, drawn a little apart by every ring that runs over it. */
    private void water(GuiGraphics g, float time, float here) {
        float hy = horizon(), cx = width / 2f;
        g.fillGradient(0, 0, width, (int) hy, Theme.alpha(0xFF04020A, here), Theme.alpha(0xFF1A1236, here));
        g.fillGradient(0, (int) hy, width, height, Theme.alpha(0xFF100A24, here), Theme.alpha(0xFF020106, here));
        for (int half = 0; half < 2; half++) {
            boolean below = half == 1;
            g.enableScissor(0, below ? (int) hy : 0, width, below ? height : (int) hy);
            for (int i = 0; i < stars.length; i += 4) {
                float x = stars[i] * width, y = stars[i + 1] * hy, shine = 0.35f + 0.65f * Mth.sin(time * (0.4f + stars[i + 2]) + stars[i + 3] * 6f);
                float size = 0.35f + 0.5f * stars[i + 2], a = here * Mth.clamp(shine, 0.05f, 1f) * (below ? 0.35f : 0.9f);
                if (below) {
                    y = hy + (hy - y) * 0.66f;
                    x += Mth.sin(time * 1.3f + y * 0.35f) * 1.2f;
                }
                g.pose().pushPose();
                g.pose().translate(x, y, 0);
                g.pose().scale(size, size, 1f);
                g.fill(-1, -1, 1, 1, Theme.alpha(0xFFDDD2FF, a));
                g.pose().popPose();
            }
            g.pose().pushPose();
            float cy = hy - height * 0.235f;
            if (below) {
                g.pose().translate(Mth.sin(time * 0.9f) * 1.5f, hy + (hy - cy) * 0.66f, 0);
                g.pose().scale(1f, -0.66f, 1f);
            } else {
                g.pose().translate(0, cy, 0);
            }
            for (int k = 0; k < 9; k++) {
                float r = height * (0.20f + 0.115f * k + 0.012f * Mth.sin(time * 0.5f - k * 0.7f)), come = Mth.clamp(here * 3f - k * 0.22f, 0f, 1f);
                RinneArt.ring(g, cx, 0, r, height * (0.0045f - 0.0002f * k), k, time * (k % 2 == 0 ? 0.045f : -0.03f), k % 3 == 0 ? 0xFFD8CCFF : 0xFF8674D8,
                        come * (below ? 0.22f : 0.55f) * (1f - k * 0.075f));
            }
            g.pose().popPose();
            g.disableScissor();
        }
        // where the water meets the sky: a thread of light
        g.fillGradient(0, (int) hy - 1, width, (int) hy + 1, Theme.alpha(0xFF6A58B8, 0.35f * here), Theme.alpha(0xFF6A58B8, 0.05f * here));
        // rings that leave the figure and come to your feet
        g.enableScissor(0, (int) hy, width, height);
        for (int k = 0; k < 4; k++) {
            float f = Mth.frac(time * 0.11f + k * 0.25f), r = height * (0.16f + 1.1f * f);
            g.pose().pushPose();
            g.pose().translate(cx, hy + height * 0.055f + height * 0.05f * f, 0);
            g.pose().scale(1f, 0.21f, 1f);
            RinneArt.ring(g, 0, 0, r, height * 0.007f, k + 3, 0f, 0xFFB9A4FF, here * 0.45f * Mth.sin(f * Mth.PI));
            g.pose().popPose();
        }
        g.disableScissor();
    }

    private float size() {
        return height * 0.335f;
    }

    /** The one who sits there: a dark shape with a line of light round it, drawn stroke by stroke as it comes. */
    private void figure(GuiGraphics g, float time, float here) {
        float s = size(), cx = width / 2f, base = horizon() + height * 0.055f + Mth.sin(time * 0.8f) * 0.8f;
        float drawn = Mth.clamp((age() - DARK - COMES * 0.35f) / 2600f, 0f, 1f), breath = 1f + 0.006f * Mth.sin(time * 1.1f);
        IrisArt.halo(g, cx, base - s * 0.8f, 0, s * 1.5f, 0x503C2C90, 0x003C2C90, here);
        lights(g, cx, base, s, time, drawn, false);
        // the open ring behind the head
        float hx = cx, hy = base - s * 1.34f * breath, halo = s * 0.36f;
        for (int i = 0; i < 40; i++) {
            float a = -Mth.HALF_PI + 0.42f + (Mth.TWO_PI - 0.84f) * i / 40f, b = a + (Mth.TWO_PI - 0.84f) / 40f;
            if (i / 40f < drawn) {
                IrisArt.wedge(g, hx, hy, halo, halo + s * 0.013f, a, b, 0xFFF4EEFF, 0xFFB7A2FF, 0.9f);
                IrisArt.wedge(g, hx, hy, halo - s * 0.05f, halo + s * 0.07f, a, b, 0x308E78E8, 0x008E78E8, 1f);
            }
            if (i % 4 == 0 && i / 40f < drawn) {
                IrisArt.halo(g, hx + Mth.cos(a) * halo * 1.13f, hy + Mth.sin(a) * halo * 1.13f, 0, s * 0.011f, 0xFFE4DAFF, 0x80B7A2FF, drawn);
            }
        }
        // the reflection first, then the body and its lines
        for (int pass = 0; pass < 2; pass++) {
            g.pose().pushPose();
            g.pose().translate(cx, pass == 0 ? base + 1 : base, 0);
            g.pose().scale(s, pass == 0 ? s * 0.45f : -s * breath, 1f);
            float much = pass == 0 ? 0.28f * drawn : drawn;
            inside(g, here * (pass == 0 ? 0.35f : 0.94f));
            lines(g, drawn, much, time, s);
            g.pose().popPose();
        }
        // the eyes: they open last
        float open = Anim.easeOutCubic(Mth.clamp((age() - DARK - COMES - 200) / 700f, 0f, 1f)), gone = Mth.clamp((crossing() + 400) / 500f, 0f, 1f);
        for (int side = -1; side <= 1; side += 2) {
            float ex = cx + side * s * 0.056f, ey = base - s * 1.325f * breath, still = side == 1 && !again ? 1f - gone : 1f; // the one that is yours
            if (open * still > 0.02f) {
                IrisArt.halo(g, ex, ey, 0, s * 0.10f, 0x90B9A4FF, 0x00B9A4FF, open * still);
                RinneArt.eye(g, ex, ey, s * 0.045f * (0.6f + 0.4f * open), 4f * open, 0f, time * 0.2f, null, time, open * still);
            }
            if (still < 1f) {
                IrisArt.wedge(g, ex, ey - s * 0.03f, s * 0.036f, s * 0.042f, 0.7f, 2.44f, LIGHT, LIGHT, 1f - still);
            }
        }
        lights(g, cx, base, s, time, drawn, true);
    }

    /** Six small lights, one for each path, that go round it; {@code front}: those on this side of it. */
    private void lights(GuiGraphics g, float cx, float base, float s, float time, float drawn, boolean front) {
        for (int i = 0; i < 6; i++) {
            float a = time * 0.22f + i * Mth.TWO_PI / 6, depth = Mth.sin(a);
            if (depth > 0 != front) {
                continue;
            }
            float x = cx + Mth.cos(a) * s * 1.05f, y = base - s * (0.78f - 0.20f * depth) + Mth.sin(time * 0.9f + i) * s * 0.02f, r = s * (0.020f + 0.007f * depth);
            int color = 0xFF000000 | RinnePath.values()[i].color();
            float much = Mth.clamp(drawn * 3f - i * 0.3f, 0f, 1f) * (0.75f + 0.25f * depth);
            IrisArt.halo(g, x, y, 0, r * 6f, Theme.alpha(color, 0.38f), color & 0xFFFFFF, much);
            IrisArt.halo(g, x, y, 0, r, 0xFFFFFFFF, color, much);
            RinneArt.ring(g, x, y, r * 2.1f, r * 0.22f, i, time, Theme.mix(color, 0xFFFFFFFF, 0.4f), much * 0.8f);
        }
    }

    private static void begin(boolean light) {
        RenderSystem.enableBlend();
        if (light) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void end() {
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
    }

    private static void inside(GuiGraphics g, float alpha) {
        g.flush();
        begin(false);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = g.pose().last().pose();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i + 3 < BODY.length; i += 2) {
            float y0 = BODY[i], w0 = BODY[i + 1], y1 = BODY[i + 2], w1 = BODY[i + 3];
            int c = 0xFF0B0720;
            tri(b, m, -w0, y0, w0, y0, w1, y1, c, alpha);
            tri(b, m, -w0, y0, w1, y1, -w1, y1, c, alpha);
        }
        for (int i = 0; i < 24; i++) { // the head and the hair round it
            float a0 = i * Mth.TWO_PI / 24, a1 = (i + 1) * Mth.TWO_PI / 24;
            tri(b, m, 0, 1.30f, Mth.cos(a0) * 0.20f, 1.30f + Mth.sin(a0) * 0.205f, Mth.cos(a1) * 0.20f, 1.30f + Mth.sin(a1) * 0.205f, 0xFF0B0720, alpha);
        }
        BufferUploader.drawWithShader(b.end());
        end();
    }

    private static void lines(GuiGraphics g, float drawn, float alpha, float time, float s) {
        begin(true);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = g.pose().last().pose();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        float[] wide = {0.050f, 0.020f, 0.0065f}, much = {0.10f, 0.26f, 0.95f};
        int[] color = {GLOW, 0xFFAE98FF, LIGHT};
        for (int pass = 0; pass < 3; pass++) {
            for (int k = 0; k < STROKES.length; k++) {
                float upTo = Mth.clamp(drawn * 2.4f - k * 0.12f, 0f, 1f), pulse = 0.8f + 0.2f * Mth.sin(time * 1.4f - k);
                for (int side = -1; side <= 1; side += 2) {
                    stroke(b, m, STROKES[k], side, upTo, wide[pass] * (k < 3 ? 1f : 0.62f), color[pass], alpha * much[pass] * pulse * (k < 3 ? 1f : 0.7f));
                }
            }
            for (int i = 0; i < 28; i++) { // the face: only its edge
                float a0 = -Mth.HALF_PI + i * Mth.TWO_PI / 28, a1 = a0 + Mth.TWO_PI / 28;
                if (i / 28f < drawn) {
                    segment(b, m, Mth.cos(a0) * 0.118f, 1.31f + Mth.sin(a0) * 0.155f, Mth.cos(a1) * 0.118f, 1.31f + Mth.sin(a1) * 0.155f, wide[pass] * 0.7f, wide[pass] * 0.7f,
                            color[pass], alpha * much[pass] * 0.8f);
                }
            }
        }
        BufferUploader.drawWithShader(b.end());
        end();
    }

    /** One stroke through its points, bent smoothly, thin at both ends. */
    private static void stroke(BufferBuilder b, Matrix4f m, float[] p, int side, float upTo, float wide, int color, float alpha) {
        int points = p.length / 2, steps = (points - 1) * 7;
        float px = 0, py = 0, pw = 0;
        for (int i = 0; i <= steps; i++) {
            float f = i / (float) steps;
            if (f > upTo) {
                return;
            }
            float at = f * (points - 1);
            int k = Math.min((int) at, points - 2);
            float u = at - k, x = side * bend(p, k, u, 0), y = bend(p, k, u, 1), w = wide * (0.35f + 0.65f * Mth.sin(Mth.clamp(f, 0.04f, 0.96f) * Mth.PI));
            if (i > 0) {
                segment(b, m, px, py, x, y, pw, w, color, alpha);
            }
            px = x;
            py = y;
            pw = w;
        }
    }

    private static float bend(float[] p, int k, float u, int axis) {
        int n = p.length / 2;
        float a = p[Math.max(0, k - 1) * 2 + axis], b = p[k * 2 + axis], c = p[(k + 1) * 2 + axis], d = p[Math.min(n - 1, k + 2) * 2 + axis];
        return 0.5f * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (3 * b - a - 3 * c + d) * u * u * u);
    }

    private static void segment(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, float w0, float w1, int color, float alpha) {
        float dx = x1 - x0, dy = y1 - y0, len = Math.max(1e-4f, Mth.sqrt(dx * dx + dy * dy)), nx = -dy / len, ny = dx / len;
        int edge = color & 0xFFFFFF;
        for (int side = -1; side <= 1; side += 2) { // bright in the middle, nothing at the rim
            point(b, m, x0, y0, color, alpha);
            point(b, m, x0 + nx * w0 * side, y0 + ny * w0 * side, edge, alpha);
            point(b, m, x1 + nx * w1 * side, y1 + ny * w1 * side, edge, alpha);
            point(b, m, x0, y0, color, alpha);
            point(b, m, x1 + nx * w1 * side, y1 + ny * w1 * side, edge, alpha);
            point(b, m, x1, y1, color, alpha);
        }
    }

    private static void tri(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, float x2, float y2, int color, float alpha) {
        point(b, m, x0, y0, color, alpha);
        point(b, m, x1, y1, color, alpha);
        point(b, m, x2, y2, color, alpha);
    }

    private static void point(BufferBuilder b, Matrix4f m, float x, float y, int c, float alpha) {
        b.vertex(m, x, y, 0).color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, (int) ((c >>> 24) * Mth.clamp(alpha, 0f, 1f))).endVertex();
    }

    /** One of its eyes on the way to yours: a point of light over the water that turns out to be an eye as wide as the world. */
    private void cross(GuiGraphics g, long c) {
        float f = Mth.clamp(c / (float) CROSSES, 0f, 1f), s = size(), time = c / 1000f, near = f * f * f;
        float x = Mth.lerp(near, width / 2f + s * 0.052f, width / 2f), y = Mth.lerp(near, horizon() + height * 0.055f - s * 1.325f, height / 2f) + Mth.sin(f * Mth.PI) * height * 0.05f;
        float r = Mth.lerp(near * f, s * 0.036f, height * 1.15f);
        g.fill(0, 0, width, height, Theme.alpha(0xFF05030C, 0.75f * f * f));
        IrisArt.halo(g, x, y, r * 0.8f, r * 2.2f, 0x90B9A4FF, 0x00B9A4FF, 1f);
        RinneArt.eye(g, x, y, r, 5f, 0f, time * 0.35f, null, time, 1f);
        float white = Mth.clamp((c - CROSSES + 500) / 500f, 0f, 1f);
        g.fill(0, 0, width, height, Theme.alpha(0xFFF3EEFF, white * white));
        if (c > CROSSES - 60 && c < CROSSES + 200 && over != 99) {
            over = 99;
            play(NoirmSounds.RINNE_OPEN.get(), 1.1f, 1f);
        }
    }

    private void words(GuiGraphics g, int mx, int my) {
        if (line < 0 || crossing() > 0) {
            return;
        }
        float in = Mth.clamp((Anim.now() - lineAt) / (float) LINE, 0f, 1f);
        Component text;
        if (answer >= 0) {
            in = Mth.clamp((Anim.now() - answeredAt) / (float) LINE, 0f, 1f) * Mth.clamp(-crossing() / 300f, 0f, 1f);
            text = Component.translatable(again ? "rinnegan.noirm.sage.again.reply." + (answer == truth ? "" : "lie.") + truth : "rinnegan.noirm.sage.reply." + answer);
        } else {
            text = Component.translatable("rinnegan.noirm.sage." + (again ? "again." : "") + (line < LINES ? "line." + line : "ask"));
        }
        int y = Math.round(height * TEXT);
        g.fillGradient(0, y - 26, width, y - 6, 0x00020106, Theme.alpha(0xFF020106, 0.62f)); // quiet water behind the words
        g.fill(0, y - 6, width, height, Theme.alpha(0xFF020106, 0.62f));
        Component who = Component.translatable("rinnegan.noirm.sage.name");
        g.drawString(font, who, (width - font.width(who)) / 2, y - 13, Theme.alpha(0xFF9C8CD8, Math.max(0.05f, in)), false);
        List<FormattedCharSequence> rows = font.split(text, Math.min(330, width - 40));
        for (FormattedCharSequence row : rows) {
            g.drawString(font, row, (width - font.width(row)) / 2, y, Theme.alpha(0xFFF1EBFF, Math.max(0.05f, in)), true);
            y += 11;
        }
        if (answer >= 0) {
            return;
        }
        if (line < LINES) {
            float blink = in >= 1f ? 0.45f + 0.35f * Mth.sin(age() / 260f) : 0f;
            if (blink > 0.05f) {
                IrisArt.halo(g, width / 2f, y + 7, 1.4f, 2.4f, 0xFFCDBEFF, 0x60CDBEFF, blink);
            }
            return;
        }
        int now = at(mx, my);
        if (now != over && now >= 0) {
            play(NoirmSounds.RINNE_TURN.get(), 1.1f + 0.1f * now, 0.35f);
        }
        over = now;
        for (int i = 0; i < ANSWERS; i++) {
            float come = Mth.clamp((Anim.now() - lineAt - LINE - i * 180) / 400f, 0f, 1f);
            if (come <= 0.05f) {
                continue;
            }
            Component say = Component.translatable("rinnegan.noirm.sage." + (again ? "again." : "") + "answer." + i);
            int w = font.width(say), x = (width - w) / 2, ay = row(i);
            boolean on = i == over;
            g.drawString(font, say, x, ay, Theme.alpha(on ? 0xFFFFFFFF : 0xFFB9ABE6, come), true);
            float r = on ? 4.2f : 3f;
            for (int side = -1; side <= 1; side += 2) {
                RinneArt.ring(g, width / 2f + side * (w / 2f + 12), ay + 4, r, 0.7f, i, age() / 900f, on ? 0xFFF1EBFF : 0xFF7E6CC4, come);
            }
            if (on) {
                IrisArt.halo(g, width / 2f - (w / 2f + 12), ay + 4, 0, 1.4f, 0xFFFFFFFF, 0xFFCDBEFF, 1f);
                IrisArt.halo(g, width / 2f + (w / 2f + 12), ay + 4, 0, 1.4f, 0xFFFFFFFF, 0xFFCDBEFF, 1f);
            }
        }
    }

    private int row(int i) {
        return Math.round(height * TEXT) + 18 + i * 14;
    }

    private int at(double mx, double my) {
        for (int i = 0; i < ANSWERS; i++) {
            if (my >= row(i) - 4 && my < row(i) + 11 && Math.abs(mx - width / 2f) < 130) {
                return i;
            }
        }
        return -1;
    }

    // ---------------------------------------------------------------- the hands

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int which = at(mx, my);
        if (line == LINES && which >= 0) {
            choose(which);
        } else {
            next();
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (line == LINES && key >= org.lwjgl.glfw.GLFW.GLFW_KEY_1 && key < org.lwjgl.glfw.GLFW.GLFW_KEY_1 + ANSWERS) {
            choose(key - org.lwjgl.glfw.GLFW.GLFW_KEY_1);
        } else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE || key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER) {
            next();
        }
        return true;
    }

    /** Nobody walks away from here. */
    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
