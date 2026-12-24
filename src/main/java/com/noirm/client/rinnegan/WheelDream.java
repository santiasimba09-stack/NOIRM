package com.noirm.client.rinnegan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.Theme;
import com.noirm.rinnegan.Rinnegan;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * The five nights before the rings: a paper wheel turns in the dark, stops, and one of the twelve old pictures on its rim is drawn
 * by a brush nobody holds. Under it one line about you. A night shows two or three; the whole wheel has gone round by the last.
 */
public final class WheelDream {
    private static final ResourceLocation PICTURES = Noirm.id("textures/gui/eyes/wheel.png");
    private static final int PAPER = 0xFFE2D6BE, INK = 0xFF16121A;
    /** What is painted in this is from their own life. */
    private static final int YOURS = 0xFF8E1F22;
    /** The dark comes, each picture stays, and the dark goes (ms). */
    private static final int DARK = 1400, EACH = 5200, LIFTS = 1500;

    private static int night = -1;
    /** The pictures that are the player's own, and whose they are: the first they killed, their village, their crew, their rival, whom they lost. */
    private static final int[] OWN = {1, 4, 5, 8, 11};
    private static String[] names = new String[0];
    private static long startedAt;
    private static int heard;

    private WheelDream() {}

    static void start(int which, String somebody) {
        night = Mth.clamp(which, 0, Rinnegan.NIGHTS.length - 1);
        names = somebody.split("\n", -1);
        startedAt = Anim.now();
        heard = -1;
    }

    /** Who a picture is about, "" nobody. */
    private static String who(int picture) {
        for (int i = 0; i < OWN.length; i++) {
            if (OWN[i] == picture && i < names.length) {
                return names[i];
            }
        }
        return "";
    }

    public static boolean playing() {
        return night >= 0;
    }

    private static void draw(GuiGraphics g, int w, int h) {
        if (night < 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int[] shown = Rinnegan.NIGHTS[night];
        long t = Anim.now() - startedAt;
        int whole = DARK + shown.length * EACH + LIFTS;
        if (t >= whole || mc.player == null) {
            night = -1;
            return;
        }
        float in = Anim.easeInOutCubic(Mth.clamp(t / (float) DARK, 0f, 1f)) * (1 - Anim.easeInOutCubic(Mth.clamp((t - whole + LIFTS) / (float) LIFTS, 0f, 1f)));
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(0, 0, w, h, Theme.alpha(0xFF07050C, in));
        float step = Mth.clamp((t - DARK) / (float) EACH, 0f, shown.length - 0.0001f);
        int now = (int) step;
        float u = t < DARK ? 0f : step - now; // through this picture
        int picture = shown[now], before = now == 0 ? shown[0] - 2 : shown[now - 1];
        if (now != heard && t >= DARK) {
            heard = now;
            mc.getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.RINNE_BOWL.get(), 0.55f + 0.03f * picture, 0.8f));
        }
        // the wheel: mostly under the edge of the view, its rim turning past
        float turned = Mth.lerp(Anim.easeInOutCubic(Mth.clamp(u / 0.26f, 0f, 1f)), before, picture);
        float r = h * 0.86f, cx = w / 2f, cy = h * 1.20f;
        IrisArt.halo(g, cx, cy, r * 0.98f, r * 1.25f, 0x30B9A4FF, 0x00B9A4FF, in);
        for (int i = 0; i < 12; i++) {
            float mid = -Mth.HALF_PI + (i - turned) * Mth.PI / 6, half = Mth.PI / 12 - 0.008f;
            float off = Math.abs(Mth.wrapDegrees((i - turned) * 30f)) / 30f, lit = Mth.clamp(1.15f - off, 0f, 1f);
            boolean seen = i <= picture;
            IrisArt.wedge(g, cx, cy, r * 0.60f, r, mid - half, mid + half, Theme.alpha(Theme.mix(0xFF2A2238, PAPER, 0.10f + 0.80f * lit), 1f),
                    Theme.alpha(Theme.mix(0xFF1C1628, PAPER, 0.08f + 0.88f * lit), 1f), in);
            if (seen) {
                float come = i < picture || now > 0 && i == before ? 1f : Mth.clamp((u - 0.24f) / 0.30f, 0f, 1f);
                float front = i == picture ? Anim.easeInOutCubic(Mth.clamp((u - 0.26f) / 0.2f, 0f, 1f)) * (1 - Anim.easeInOutCubic(Mth.clamp((u - 0.93f) / 0.07f, 0f, 1f))) : 0f; // it leans out of the wheel
                float size = r * (0.37f + 0.10f * front), at = 0.805f + 0.055f * front;
                picture(g, i, cx + Mth.cos(mid) * r * at, cy + Mth.sin(mid) * r * at, size, mid + Mth.HALF_PI, come, in * (0.25f + 0.75f * lit), who(i).isEmpty() ? INK : YOURS, i == picture ? 1f : 0f);
            }
        }
        for (int k = 0; k < 3; k++) {
            RinneArt.ring(g, cx, cy, r * new float[] {0.59f, 1.01f, 0.40f}[k], h * 0.006f, k, -turned * 0.5f, 0xFFCDBEFF, in * 0.8f);
        }
        // one line about you
        float said = Mth.clamp((u - 0.36f) / 0.12f, 0f, 1f) * (1 - Mth.clamp((u - 0.92f) / 0.08f, 0f, 1f)) * in;
        if (said > 0.03f) {
            String key = "rinnegan.noirm.wheel." + picture;
            String who = who(picture);
            Component line = who.isEmpty() ? Component.translatable(key) : Component.translatable(key + ".named", Component.translatable(who).withStyle(st -> st.withColor(0xE8746B)));
            List<FormattedCharSequence> lines = mc.font.split(line, Math.min(300, w - 40));
            int y = Math.round(h * 0.15f) - lines.size() * 5;
            for (FormattedCharSequence one : lines) {
                g.drawString(mc.font, one, Math.round((w - mc.font.width(one)) / 2f), y, Theme.alpha(0xFFE9E0FF, said), false);
                y += 12;
            }
        }
        g.pose().popPose();
    }

    /**
     * The colour a picture on the rim is painted in: ink, until the path under it is known. Two pictures stand over every path: the
     * first has all its colour at a quarter of the way, the second at half of it (forty uses; nobody ever gets to the end).
     */
    static int inkOf(int picture) {
        return Theme.mix(INK, Theme.mix(0xFF000000 | under(picture).color(), 0xFF000000, 0.38f), comes(picture));
    }

    /** The paper under it, a little of the same colour. */
    static int paperOf(int picture, int paper) {
        return Theme.mix(paper, 0xFF000000 | under(picture).color(), 0.30f * comes(picture));
    }

    /** The path a picture stands over. */
    static com.noirm.rinnegan.RinnePath under(int picture) {
        return com.noirm.rinnegan.RinnePath.byId((picture + 1) / 2 % 6);
    }

    private static float comes(int picture) {
        return Mth.clamp(ClientRinne.state().used()[under(picture).ordinal()] / 25f - (picture % 2 == 1 ? 0 : 1), 0, 1);
    }

    /** One picture, drawn from left to right as a brush would, {@code come} 0-1. */
    static void picture(GuiGraphics g, int which, float cx, float cy, float size, float turn, float come, float alpha, int ink) {
        picture(g, which, cx, cy, size, turn, come, alpha, ink, 0f);
    }

    /** {@code alive} 0-1: what is painted moves, the way somebody would have drawn it eight times over. */
    static void picture(GuiGraphics g, int which, float cx, float cy, float size, float turn, float come, float alpha, int ink, float alive) {
        if (come <= 0f || alpha <= 0.02f) {
            return;
        }
        int cells = alive > 0f ? CELLS : 24;
        float s = size / 2f, edge = come * (cells + 7f), t = Anim.now() % 1_000_000L / 1000f;
        float r = (ink >> 16 & 255) / 255f, gr = (ink >> 8 & 255) / 255f, b = (ink & 255) / 255f;
        float u0 = which % 4 / 4f, v0 = which / 4 / 3f;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotation(turn));
        org.joml.Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShaderTexture(0, PICTURES);
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);
        com.mojang.blaze3d.vertex.BufferBuilder out = com.mojang.blaze3d.vertex.Tesselator.getInstance().getBuilder();
        out.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR);
        int rows = alive > 0f ? cells : 1;
        float[] p = new float[2];
        for (int i = 0; i < cells; i++) {
            float left = Mth.clamp((edge - i) / 7f, 0f, 1f) * alpha, right = Mth.clamp((edge - i - 1) / 7f, 0f, 1f) * alpha;
            if (left <= 0.01f) {
                break;
            }
            for (int j = 0; j < rows; j++) {
                for (int k = 0; k < 4; k++) {
                    int ix = i + (k == 2 || k == 3 ? 1 : 0), iy = j + (k == 1 || k == 2 ? 1 : 0);
                    float x = 2f * ix / cells - 1, y = 2f * iy / rows - 1;
                    p[0] = x;
                    p[1] = y;
                    if (alive > 0f) {
                        moves(which, x, y, t, p);
                        p[0] = Mth.lerp(alive, x, p[0]);
                        p[1] = Mth.lerp(alive, y, p[1]);
                    }
                    // (a hair inside its square, or the picture beside it would show at the edge)
                    float u = u0 + Mth.lerp(ix / (float) cells, 0.002f, 0.248f), v = v0 + Mth.lerp(iy / (float) rows, 0.003f, 0.330f);
                    out.vertex(m, p[0] * s, p[1] * s, 0).uv(u, v).color(r, gr, b, ix == i ? left : right).endVertex();
                }
            }
        }
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(out.end());
        RenderSystem.enableCull();
        g.pose().popPose();
    }

    private static final int CELLS = 28;

    /** What each of the twelve does. {@code x} and {@code y} are -1 to 1, y down; {@code to} is where that point goes. */
    private static void moves(int which, float x, float y, float t, float[] to) {
        float up = Mth.clamp((0.75f - y) / 1.5f, 0f, 1f); // 0 at its feet, 1 over its head
        switch (which) {
            case 0 -> { // the blind walker leans on the stick, and goes on
                float step = Mth.sin(t * 2.6f);
                to[0] += 0.07f * step * up * up;
                to[1] += 0.035f * Math.abs(Mth.cos(t * 2.6f)) * -(up > 0.02f ? 1 : 0) * Mth.clamp(up * 5, 0, 1);
            }
            case 1 -> { // the wheel turns under the pot, and the steam goes up
                float pot = Mth.clamp(1.1f - Math.abs(x) * 1.6f, 0f, 1f) * Mth.clamp((y + 0.35f) * 5, 0f, 1f);
                to[0] += x * 0.09f * Mth.sin(t * 5.2f + y * 4) * pot;
                to[0] += y < -0.3f ? 0.07f * Mth.sin(t * 2.4f + y * 7) * Mth.clamp((-0.3f - y) * 3, 0, 1) : 0;
            }
            case 2 -> { // it swings
                float hangs = Mth.clamp((y + 0.62f) * 2.2f, 0f, 1f);
                turned(to, -0.1f, -0.72f, 0.20f * Mth.sin(t * 2.1f) * hangs * hangs);
            }
            case 3 -> { // the boat rocks, and the water runs the other way
                float boat = Mth.clamp((0.62f - y) * 6, 0f, 1f);
                turned(to, 0f, 0.45f, 0.075f * Mth.sin(t * 1.5f) * boat);
                to[1] += 0.035f * Mth.sin(t * 1.5f + 1) * boat;
                to[0] += (1 - boat) * 0.06f * Mth.sin(t * 1.9f + y * 9);
            }
            case 4 -> { // a wind goes round the house
                to[0] += 0.035f * Mth.sin(t * 1.7f + y * 3) * up * up;
                to[0] += x > 0.65f ? 0.10f * Mth.sin(t * 2.9f) * Mth.clamp((x - 0.65f) * 6, 0, 1) * Mth.clamp((0.8f - y) * 2, 0, 1) : 0;
            }
            case 5 -> { // they nearly touch
                float near = 0.5f - 0.5f * Mth.cos(t * 1.1f);
                to[0] -= Math.signum(x) * 0.045f * near * up * Mth.clamp(Math.abs(x) * 7, 0, 1);
                to[1] += 0.015f * Mth.sin(t * 1.1f);
            }
            case 6 -> { // it blinks; the arrow still shakes
                float shut = (float) Math.pow(Math.max(0, Mth.sin(t * 1.25f)), 26);
                boolean arrow = x > 0.15f && y < -0.25f;
                to[1] = arrow ? y : Mth.lerp(shut * Mth.clamp(1.25f - Math.abs(y), 0, 1), y, 0.06f);
                to[0] += arrow ? 0.014f * Mth.sin(t * 31) * Mth.clamp((x - 0.15f) * 3, 0, 1) : 0;
                to[1] += y > 0.55f ? 0.12f * (t * 0.7f % 1f) * Mth.clamp((y - 0.55f) * 6, 0, 1) : 0;
            }
            case 7 -> { // the bowl goes to the mouth, and comes back
                float arm = Mth.clamp((-0.10f - x) * 3.5f, 0, 1) * Mth.clamp((0.25f - y) * 4, 0, 1), lifts = 0.5f - 0.5f * Mth.cos(t * 1.6f);
                to[0] += 0.09f * lifts * arm;
                to[1] -= 0.10f * lifts * arm;
                to[0] -= 0.03f * lifts * up * (1 - arm);
            }
            case 8 -> { // the hand pulls; the branch gives a little, and not more
                float pulls = (0.5f - 0.5f * Mth.cos(t * 1.8f)), hand = Mth.clamp((y + 0.62f) * 2.4f, 0, 1) * Mth.clamp(1.3f - Math.abs(x - 0.15f) * 1.5f, 0, 1);
                to[1] += 0.10f * pulls * hand + 0.05f * pulls * Mth.clamp(1 - Math.abs(x), 0, 1) * (1 - hand);
            }
            case 9 -> { // somebody turns over in there
                float knock = (float) Math.pow(Math.max(0, Mth.sin(t * 1.3f)), 8);
                turned(to, 0f, 0.75f, 0.05f * Mth.sin(t * 17) * knock);
                float in = Mth.clamp(1 - (float) Mth.length(x, y - 0.22f) / 0.36f, 0, 1);
                turned(to, 0f, 0.22f, 0.5f * Mth.sin(t * 0.8f) * in);
            }
            case 10 -> { // it breathes, and the light with it
                float far = (float) Mth.length(x, y + 0.40f), breath = Mth.sin(t * 1.9f);
                float light = Mth.clamp((far - 0.36f) * 6, 0, 1) * Mth.clamp((0.1f - y) * 4, 0, 1);
                to[0] += x * (0.10f * breath * light + 0.03f * breath * (1 - light));
                to[1] += (y + 0.40f) * 0.10f * breath * light - 0.03f * breath * (1 - light) * Mth.clamp(1.2f - Math.abs(x) * 2, 0, 1);
            }
            default -> { // they walk; what they carry swings; the moon stays where it is
                float walk = Mth.clamp((y + 0.52f) * 6, 0, 1) * Mth.clamp((0.70f - y) * 6, 0, 1), step = t * 3.1f + (x > 0 ? 1.4f : 0);
                to[1] -= 0.045f * Math.abs(Mth.sin(step)) * walk;
                to[0] += 0.035f * Mth.sin(step) * walk;
            }
        }
        // and the ink itself is never drawn twice alike
        int drawn = (int) (t * 7), n = Math.round(x * 97) * 31 + Math.round(y * 89) * 17 + drawn * 131;
        to[0] += (Math.floorMod(n * 7919, 200) / 100f - 1) * 0.005f;
        to[1] += (Math.floorMod(n * 104729, 200) / 100f - 1) * 0.005f;
    }

    private static void turned(float[] to, float ox, float oy, float angle) {
        float x = to[0] - ox, y = to[1] - oy, c = Mth.cos(angle), s = Mth.sin(angle);
        to[0] = ox + x * c - y * s;
        to[1] = oy + x * s + y * c;
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class WheelDreamRegistration {
        private WheelDreamRegistration() {}

        @SubscribeEvent
        public static void registerWheelDream(RegisterGuiOverlaysEvent event) {
            IGuiOverlay overlay = (gui, g, partial, w, h) -> draw(g, w, h);
            event.registerAboveAll("wheel_dream", overlay);
        }
    }

    /** Nothing else is on the view while it turns. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class WheelDreamEvents {
        private WheelDreamEvents() {}

        @SubscribeEvent
        public static void hideOthers(RenderGuiOverlayEvent.Pre event) {
            if (night >= 0 && Anim.now() - startedAt > DARK && !event.getOverlay().id().getPath().equals("wheel_dream")) {
                event.setCanceled(true);
            }
        }
    }
}
