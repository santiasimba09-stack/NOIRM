package com.noirm.client.workout;

import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Skin;
import com.noirm.client.ui.Theme;
import com.noirm.workout.Exercise;
import com.noirm.workout.Exercise.Kind;
import com.noirm.workout.Exercise.Part;
import com.noirm.workout.Gains;
import com.noirm.workout.GymPackets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * What you see while you train (art: {@code tools/uigen/gen_gym_ui.py}): the count painted inside a ring of ink, a thin ring that closes on it (let go when they meet), a
 * small figure whose parts darken as they tire, a gold twinkle for a perfect one; while running a line with your heart on it; and a card for records and good mornings.
 */
public final class GymHud {
    private static final ResourceLocation DIGITS = Noirm.id("textures/gui/gym/digits.png"), RING = Noirm.id("textures/gui/gym/ring.png"), FIGURE = Noirm.id("textures/gui/gym/figure.png"),
            SWEEP = Noirm.id("textures/gui/gym/sweep.png");
    private static final int INK = 0xF4F1EADB, SHADE = 0xFF120D0B, GOLD = 0xFFFFC94A, BLOOD = 0xFFC23A2C;
    private static final Deque<GymPackets.Moment> MOMENTS = new ArrayDeque<>();
    private static long momentAt;
    private static float runShown, heartShown;

    private GymHud() {}

    static void moment(GymPackets.Moment m) {
        if (MOMENTS.isEmpty()) {
            momentAt = System.currentTimeMillis();
        }
        if (MOMENTS.size() < 5) {
            MOMENTS.add(m);
        }
    }

    private static void tint(int argb, float alpha) {
        RenderSystem.setShaderColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, alpha * (argb >>> 24) / 255f);
    }

    private static void cell(GuiGraphics g, ResourceLocation tex, float cx, float cy, float w, float h, int i, int cellW, int cellH, int cells, int color, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        tint(color, alpha);
        g.pose().pushPose();
        g.pose().translate(cx - w / 2f, cy - h / 2f, 0);
        g.pose().scale(w / cellW, h / cellH, 1f);
        g.blit(tex, 0, 0, i * cellW, 0, cellW, cellH, cellW * cells, cellH);
        g.pose().popPose();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /** A painted number with its shadow of ink. */
    public static void number(GuiGraphics g, int n, float cx, float cy, float h, int color, float alpha) {
        String s = Integer.toString(Math.max(0, n));
        float w = h * 66f / 84f, step = w * 0.8f, x = cx - step * (s.length() - 1) / 2f;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < s.length(); i++) {
                float d = pass == 0 ? h * 0.05f : 0f;
                cell(g, DIGITS, x + step * i + d, cy + d, w, h, s.charAt(i) - '0', 66, 84, 10, pass == 0 ? SHADE : color, alpha * (pass == 0 ? 0.8f : 1f));
            }
        }
    }

    static void ring(GuiGraphics g, float cx, float cy, float r, int which, int color, float alpha) {
        cell(g, RING, cx, cy, r * 2f, r * 2f, which, 192, 192, 2, color, alpha);
    }

    /** How tired each part is, in ink: pale when fresh, red when worked, black when done. */
    static void figure(GuiGraphics g, float cx, float cy, float h, float[] tired, float alpha) {
        float w = h * 78f / 120f;
        cell(g, FIGURE, cx + 1.5f, cy + 1.5f, w, h, 0, 78, 120, 5, SHADE, alpha * 0.7f);
        cell(g, FIGURE, cx, cy, w, h, 0, 78, 120, 5, INK, alpha);
        int[] cells = {1, 2, 3, 4};
        for (Part p : Part.values()) {
            float t = Mth.clamp(tired[p.ordinal()], 0f, 1f);
            int c = t < 0.6f ? Theme.mix(INK, BLOOD, t / 0.6f) : Theme.mix(BLOOD, 0xFF3A0F0C, (t - 0.6f) / 0.4f);
            cell(g, FIGURE, cx + 1.2f, cy + 1.2f, w, h, cells[p.ordinal()], 78, 120, 5, SHADE, alpha * 0.8f);
            cell(g, FIGURE, cx, cy, w, h, cells[p.ordinal()], 78, 120, 5, c, alpha);
        }
    }

    private static void render(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        if (GymPlay.active()) {
            session(g, mc.font, partial, width, height);
        }
        run(g, mc.font, width, height);
        moments(g, mc.font, width, height);
    }

    private static void session(GuiGraphics g, Font font, float partial, int width, int height) {
        Exercise e = GymPlay.exercise;
        long now = System.currentTimeMillis();
        float in = Mth.clamp((GymPlay.age + partial) / 8f, 0f, 1f), since = (now - GymPlay.markAt) / 1000f;
        float cx = width * 0.5f + Math.min(118f, width * 0.27f), cy = height * 0.46f, r = 31f;
        float phase = GymPlay.phase(partial);

        // the ring that closes, and where it has to be
        float near = near(phase);
        float flash = Mth.clamp(1f - since / 0.45f, 0f, 1f);
        int color = switch (GymPlay.mark) {
            case PERFECT -> GOLD;
            case BAD, MISS -> BLOOD;
            default -> INK;
        };
        ring(g, cx + 1.5f, cy + 1.5f, r, 0, SHADE, 0.75f * in);
        ring(g, cx, cy, r * (1f + 0.10f * flash), 0, Theme.mix(INK, color, flash), in);
        boolean blind = GymPlay.logs == 3; // the ears have to do it
        if (near >= 0f && !blind) {
            float w = GymPlay.window() / Math.max(8f, e.pace() * 0.5f);
            boolean open = near < w;
            ring(g, cx, cy, r * (1f + 1.25f * near), 1, open ? GOLD : INK, in * (open ? 1f : 0.35f + 0.6f * (1f - near)));
        }
        float pop = Mth.clamp(1f - (now - GymPlay.countAt) / 260f, 0f, 1f);
        number(g, GymPlay.count, cx, cy, 27f * (1f + 0.45f * pop * pop), GymPlay.count > 0 && GymPlay.mark == GymPlay.Mark.PERFECT && flash > 0f ? Theme.mix(INK, GOLD, flash) : INK, in);
        if (GymPlay.mark == GymPlay.Mark.PERFECT && since < 0.6f) {
            twinkle(g, cx, cy, r, since / 0.6f);
        }

        // whose turn: the left hand, the right one, or a breath
        if (e.kind() == Kind.BEAT && e.group().equals("post") || e.kind() == Kind.STROKE && !e.id().equals("climb_one")) {
            boolean breath = GymPlay.breathe;
            if (!blind) {
                side(g, font, cx - r - 15, cy, breath ? "" : key(e, true), GymPlay.left && !breath, in);
                side(g, font, cx + r + 15, cy, breath ? "" : key(e, false), !GymPlay.left && !breath, in);
            }
            if (breath) {
                Component c = Component.translatable("hud.noirm.gym.breathe");
                HudKit.text(g, font, c, Math.round(cx - font.width(c) / 2f), Math.round(cy - r - 14), Theme.CHAKRA_LIGHT, in);
            }
        }
        if (e.kind() == Kind.HOLD) { // a stroke of ink with the needle on it
            float half = 36f, y = cy + r + 11;
            Skin.stroke(g, Math.round(cx - half - 4), Math.round(y - 1), Math.round(half * 2 + 8), 4, SHADE, 0.7f * in);
            g.fill(Math.round(cx - half * 0.16f), Math.round(y), Math.round(cx + half * 0.16f), Math.round(y + 2), Theme.alpha(GOLD, 0.8f * in));
            float x = cx + Mth.clamp(GymPlay.lean, -1f, 1f) * half;
            int c = Theme.mix(INK, BLOOD, Mth.clamp(Math.abs(GymPlay.lean) * 1.3f - 0.2f, 0f, 1f));
            g.fill(Math.round(x - 1), Math.round(y - 4), Math.round(x + 1), Math.round(y + 6), Theme.alpha(c, in));
        }

        // what, how heavy, how many in you
        int y = Math.round(cy + r + (e.kind() == Kind.HOLD ? 22 : 10));
        Component name = e.label();
        HudKit.text(g, font, name, Math.round(cx - font.width(name) / 2f), y, Theme.TEXT, in);
        String more = (GymPlay.kilos > 0f ? LiftModels.kilos(GymPlay.kilos) + "   " : "") + I18n.get("hud.noirm.gym.in_you", GymPlay.possible);
        HudKit.text(g, font, more, Math.round(cx - font.width(more) / 2f), y + 11, Theme.TEXT_DIM, in);
        if (GymPlay.count == 0 && GymPlay.age < 160 || GymPlay.mark == GymPlay.Mark.MISS && since < 2.5f) {
            Component how = Component.translatable("hud.noirm.gym.how." + how(e));
            HudKit.text(g, font, how, Math.round(width / 2f - font.width(how) / 2f), height - 64, Theme.TEXT, in);
        }
        figure(g, width * 0.5f - Math.min(118f, width * 0.27f), cy, 62f, GymPlay.tired, in);
    }

    /** The hint for this exercise. */
    private static String how(Exercise e) {
        return e.inWater() ? e.kind() == Kind.HOLD ? "hold" : "swim" : e.group().equals("climb") ? e.id() : e.group().equals("post") && e.kind() == Kind.BEAT ? e.id().equals("dodge") ? GymPlay.logs == 3 ? "dodge_blind" : GymPlay.logs == 2 ? "dodge_five" : "dodge" : "post"
                : e.kind().name().toLowerCase(Locale.ROOT);
    }

    private static String key(Exercise e, boolean left) {
        var o = Minecraft.getInstance().options;
        var k = e.kind() == Kind.STROKE || e.id().equals("dodge") ? left ? o.keyLeft : o.keyRight : left ? o.keyAttack : o.keyUse;
        String s = k.getTranslatedKeyMessage().getString();
        return k == o.keyAttack || k == o.keyUse ? I18n.get(left ? "hud.noirm.gym.left" : "hud.noirm.gym.right") : s;
    }

    private static void side(GuiGraphics g, Font font, float x, float y, String text, boolean on, float alpha) {
        HudKit.text(g, font, text, Math.round(x - font.width(text) / 2f), Math.round(y - 4), on ? GOLD : Theme.TEXT_FAINT, alpha * (on ? 1f : 0.6f));
    }

    /** How far off the right moment is, 1 to 0, or -1 when there is nothing to wait for. */
    private static float near(float phase) {
        Exercise e = GymPlay.exercise;
        return switch (e.kind()) {
            case REPS -> switch (GymPlay.at) {
                case TOP -> 1f;
                case DOWN -> Mth.clamp(1f - phase * 2f, 0f, 1f);
                case BOTTOM -> 0f;
                case UP -> -1f;
            };
            case HOLD -> 1f - phase % 1f;
            case BEAT -> {
                float beat = e.group().equals("post") ? phase * 2f % 1f : phase % 1f;
                yield GymPlay.struck ? -1f : 1f - beat;
            }
            case STROKE -> GymPlay.strokes == 0 ? 1f : Mth.clamp((float) GymPlay.climbLeft() * 2f, 0f, 1f);
        };
    }

    /** Four thin points of gold that open and close. */
    private static void twinkle(GuiGraphics g, float cx, float cy, float r, float t) {
        float open = Mth.sin(t * Mth.PI), a = open;
        for (int i = 0; i < 3; i++) {
            float x = cx + Mth.cos(i * 2.2f + 5.4f) * r, y = cy + Mth.sin(i * 2.2f + 5.4f) * r, len = (i == 0 ? 13f : 7f) * open;
            g.pose().pushPose();
            g.pose().translate(x, y, 5);
            for (int k = 0; k < 4; k++) {
                g.pose().pushPose();
                g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(k * 90f + t * 25f));
                for (int s = 0; s < 4; s++) {
                    float half = (4 - s) * 0.35f;
                    float from = len * s / 4f, to = len * (s + 1) / 4f;
                    g.pose().pushPose();
                    g.pose().translate(-half, from, 0);
                    g.pose().scale(half * 2f, to - from, 1f);
                    g.fill(0, 0, 1, 1, Theme.alpha(s == 0 ? 0xFFFFF6D8 : GOLD, a));
                    g.pose().popPose();
                }
                g.pose().popPose();
            }
            g.pose().popPose();
        }
    }

    /** Running: the pace, the heart (gold where it trains best), how far, laps. */
    private static void run(GuiGraphics g, Font font, int width, int height) {
        GymPackets.RunState r = GymClient.run;
        runShown = Mth.lerp(0.1f, runShown, r != null ? 1f : 0f);
        if (r == null || runShown < 0.03f) {
            return;
        }
        heartShown = Mth.lerp(0.08f, heartShown, r.heart());
        int w = 150, x = width / 2 - w / 2, y = height - 74;
        Skin.stroke(g, x - 5, y - 2, w + 10, 7, SHADE, 0.7f * runShown);
        g.fill(x, y, x + w, y + 3, Theme.alpha(0xFF4A3D36, runShown));
        g.fill(x + Math.round(w * 0.55f), y, x + Math.round(w * 0.78f), y + 3, Theme.alpha(GOLD, 0.85f * runShown));
        g.fill(x + Math.round(w * 0.92f), y, x + w, y + 3, Theme.alpha(BLOOD, runShown));
        float beat = 0.5f + 0.5f * Mth.sin(System.currentTimeMillis() / (float) (260 - 170 * heartShown));
        int hx = x + Math.round(w * Mth.clamp(heartShown, 0f, 1f)), size = 3 + Math.round(beat);
        g.fill(hx - 1, y - size, hx + 1, y + 3 + size, Theme.alpha(r.blown() ? BLOOD : INK, runShown));
        String left = I18n.get("hud.noirm.run.pace." + r.pace()), right = r.metres() >= 1000 ? String.format(Locale.ROOT, "%.2f km", r.metres() / 1000f) : Math.round(r.metres()) + " m";
        HudKit.text(g, font, left, x, y - 14, r.blown() ? BLOOD : Theme.TEXT, runShown);
        HudKit.text(g, font, right, x + w - font.width(right), y - 14, Theme.TEXT, runShown);
        String time = String.format(Locale.ROOT, "%d:%02d", r.seconds() / 60, r.seconds() % 60) + (r.laps() > 0 ? "   " + I18n.get("hud.noirm.run.laps", r.laps()) : "");
        HudKit.text(g, font, time, width / 2 - font.width(time) / 2, y - 14, Theme.TEXT_DIM, runShown);
    }

    /** The brush pulls the ground for a card, left to right. */
    static void sweep(GuiGraphics g, float cx, float cy, float w, float h, float t, float alpha) {
        float k = Mth.clamp(t * 4.5f, 0f, 1f);
        k = 1f - (1f - k) * (1f - k);
        int cut = Math.max(1, Math.round(512 * k));
        tint(SHADE, alpha);
        g.pose().pushPose();
        g.pose().translate(cx - w / 2f, cy - h / 2f, 0);
        g.pose().scale(w / 512f, h / 160f, 1f);
        g.blit(SWEEP, 0, 0, 0, 0, cut, 160, 512, 160);
        g.pose().popPose();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /** A card is up: other titles wait. */
    public static boolean busy() {
        return !MOMENTS.isEmpty() || Minecraft.getInstance().screen instanceof MontageScreen;
    }

    /** A record in gold, or what a good night gave. */
    private static void moments(GuiGraphics g, Font font, int width, int height) {
        GymPackets.Moment m = MOMENTS.peek();
        if (m == null) {
            return;
        }
        float t = (System.currentTimeMillis() - momentAt) / 1000f, end = m.kind().equals("arc") ? 8f : m.kind().equals("morning") ? 5.5f : 3.6f;
        if (t > end) {
            MOMENTS.poll();
            momentAt = System.currentTimeMillis();
            return;
        }
        float a = Mth.clamp(Math.min(t * 4f, (end - t) * 2f), 0f, 1f), slide = (1f - Mth.clamp(t * 5f, 0f, 1f)) * 14f;
        int cx = width / 2, y = Math.round(height * 0.16f - slide);
        if (m.kind().equals("record")) {
            Gains.Grew l = m.lines().isEmpty() ? new Gains.Grew("", 0, 0) : m.lines().get(0);
            Component title = Component.translatable("hud.noirm.gym.record"), what = Component.translatable("record.noirm." + m.title());
            int w = Math.max(110, font.width(what) + 30);
            sweep(g, cx, y + 20, w + 46, 66, t, 0.86f * a);
            HudKit.text(g, font, title, cx - font.width(title) / 2, y, GOLD, a);
            number(g, Math.round(l.after()), cx, y + 22, 22f, GOLD, a);
            HudKit.text(g, font, what, cx - font.width(what) / 2, y + 35, Theme.TEXT, a);
            if (t < 0.9f) {
                twinkle(g, cx, y + 20, 34f, t / 0.9f);
            }
            return;
        }
        Component title = Component.translatable("hud.noirm.gym." + m.kind(), m.title());
        int w = Math.max(150, font.width(title) + 24), h = 18 + m.lines().size() * 11;
        sweep(g, cx, y + h / 2f - 2, w + 56, h + 28, t, 0.86f * a);
        HudKit.text(g, font, title, cx - font.width(title) / 2, y, GOLD, a);
        int row = y + 14;
        for (Gains.Grew l : m.lines()) {
            float k = Mth.clamp((t - 0.4f - (row - y) * 0.02f) * 1.4f, 0f, 1f);
            String name = I18n.exists("body.noirm." + l.key()) ? I18n.get("body.noirm." + l.key()) : I18n.get("skill.noirm." + l.key());
            String v = String.format(Locale.ROOT, "%.1f  >  %.1f", l.before(), Mth.lerp(k, l.before(), l.after()));
            HudKit.text(g, font, name, cx - w / 2 + 12, row, Theme.TEXT, a);
            HudKit.text(g, font, v, cx + w / 2 - 12 - font.width(v), row, k >= 1f ? GOLD : Theme.TEXT_DIM, a);
            row += 11;
        }
    }

    /** Registers the overlay while the game loads. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class GymHudRegistration {
        private GymHudRegistration() {}

        @SubscribeEvent
        public static void registerGymOverlay(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("gym", GymHud::render);
        }
    }
}
