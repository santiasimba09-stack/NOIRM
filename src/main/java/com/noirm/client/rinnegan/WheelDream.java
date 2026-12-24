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
                float size = r * 0.37f;
                picture(g, i, cx + Mth.cos(mid) * r * 0.805f, cy + Mth.sin(mid) * r * 0.805f, size, mid + Mth.HALF_PI, come, in * (0.25f + 0.75f * lit), who(i).isEmpty() ? INK : YOURS);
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
        if (come <= 0f || alpha <= 0.02f) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotation(turn));
        float s = size / 256f;
        g.pose().scale(s, s, 1f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        float r = (ink >> 16 & 255) / 255f, gr = (ink >> 8 & 255) / 255f, b = (ink & 255) / 255f;
        int columns = 32, wide = 256 / columns;
        float edge = come * (columns + 9);
        for (int i = 0; i < columns; i++) {
            float a = Mth.clamp((edge - i) / 9f, 0f, 1f) * alpha;
            if (a > 0.01f) {
                g.setColor(r, gr, b, a);
                g.blit(PICTURES, -128 + i * wide, -128, which % 4 * 256 + i * wide, which / 4 * 256, wide, 256, 1024, 768);
            }
        }
        g.setColor(1f, 1f, 1f, 1f);
        g.pose().popPose();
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
