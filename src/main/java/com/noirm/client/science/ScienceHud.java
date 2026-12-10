package com.noirm.client.science;

import com.noirm.Noirm;
import com.noirm.science.SciencePackets;
import com.noirm.science.Simulator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/**
 * The science HUDs (docs/WAVE_SCIENCE.md): the simulation's (record name, timer, copies left as diamonds, the 3-2-1
 * countdown, a frame of light, a glitch when a copy breaks, the eject bar, the end banner), the results card after a
 * run (what each stat learned), the reflex trainer's round, the chakra press's dial and the data rush.
 */
public final class ScienceHud {
    /** How long the results card stays up. */
    public static final int RESULT_TICKS = 20 * 12;

    private ScienceHud() {}

    // ---------------------------------------------------------------- the simulation

    static void renderSim(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = gui.getMinecraft();
        SciencePackets.SimState s = ScienceClient.sim();
        if (!s.active() || mc.options.hideGui) {
            return;
        }
        Font font = mc.font;
        float age = ScienceClient.simAge() + partialTick;
        float t = ScienceClient.now() + partialTick;
        HoloUi.screenFrame(g, width, height, t, 1f);
        // Glitch after a copy breaks: shifted bars and a tint.
        float glitch = Math.max(0f, 1f - ScienceClient.sinceGlitch() / 10f);
        if (glitch > 0) {
            for (int i = 0; i < 6; i++) {
                int y = (int) ((Mth.sin(t * 13 + i * 7) * 0.5f + 0.5f) * height);
                g.fill(0, y, width, y + 2 + i % 3, HoloUi.alpha(i % 2 == 0 ? HoloUi.CYAN : HoloUi.PINK, glitch * 0.3f));
            }
        }
        // Top centre: name, timer, copies.
        int cx = width / 2;
        int top = 6;
        String name = s.name().getString();
        g.fill(cx - 80, top - 2, cx + 80, top + 30, 0x80051424);
        HoloUi.brackets(g, cx - 80, top - 2, 160, 32, HoloUi.CYAN, 4);
        HoloUi.glowText(g, font, name, cx - font.width(name) / 2, top + 1, HoloUi.WHITE);
        int left = Math.max(0, s.left() - (s.countdown() > 0 || s.over() ? 0 : (int) age));
        String time = Simulator.formatTime(left);
        g.drawString(font, time, cx - font.width(time) / 2, top + 12, left < 20 * 30 ? HoloUi.PINK : HoloUi.CYAN, false);
        for (int i = 0; i < s.count(); i++) {
            float x = cx - (s.count() - 1) * 6 + i * 12;
            boolean alive = i < s.copiesLeft() || s.countdown() > 0;
            HoloUi.diamond(g, x, top + 25, 3.5f, alive ? HoloUi.CYAN : HoloUi.alpha(HoloUi.CYAN_DIM, 0.5f));
        }
        Component meta = Component.translatable("hud.noirm.sim.meta", Component.translatable("sim.noirm.arena." + s.arena()), s.strength());
        g.pose().pushPose();
        g.pose().translate(cx + 84, top + 2, 0);
        g.pose().scale(0.7f, 0.7f, 1f);
        g.drawString(font, meta, 0, 0, HoloUi.CYAN_DIM, false);
        g.pose().popPose();

        // The countdown.
        int countdown = (int) Math.max(0, s.countdown() - age);
        if (countdown > 0 || (s.countdown() > 0 && countdown == 0 && age - s.countdown() < 12)) {
            int n = (countdown + 19) / 20;
            float within = 1f - (countdown % 20) / 20f;
            String text = n > 0 ? String.valueOf(n) : Component.translatable("hud.noirm.sim.fight").getString().toUpperCase(Locale.ROOT);
            float scale = 5f - within * 1.5f;
            int color = HoloUi.alpha(n > 0 ? HoloUi.CYAN : HoloUi.WHITE, 1f - within * 0.6f);
            HoloUi.arc(g, cx, height / 2f - 30, 26 + within * 12, -Mth.HALF_PI, -Mth.HALF_PI + Mth.TWO_PI * (1 - within), 2f, HoloUi.alpha(HoloUi.CYAN, 0.7f));
            HoloUi.bigText(g, font, text, cx, height / 2f - 30, scale, color);
        }

        // The eject bar (holding sneak).
        if (s.eject() > 0 && !s.over()) {
            float f = s.eject() / (float) Simulator.EJECT_TICKS;
            int w = 120;
            int y = height / 2 + 30;
            Component eject = Component.translatable("hud.noirm.sim.ejecting");
            g.drawString(font, eject, cx - font.width(eject) / 2, y - 11, HoloUi.PINK, false);
            HoloUi.bar(g, cx - w / 2, y, w, 4, f, HoloUi.PINK, t);
        }

        // The end banner.
        if (s.over()) {
            String banner = Component.translatable(s.won() ? "hud.noirm.sim.complete" : "hud.noirm.sim.fallen." + s.why()).getString()
                    .toUpperCase(Locale.ROOT);
            float in = HoloUi.ease(age, 0, 10);
            int y = height / 2 - 40;
            g.fill(0, y - 14, width, y + 14, HoloUi.alpha(0xFF020A14, 0.7f * in));
            g.fill(0, y - 14, width, y - 13, HoloUi.alpha(s.won() ? HoloUi.CYAN : HoloUi.PINK, in));
            g.fill(0, y + 13, width, y + 14, HoloUi.alpha(s.won() ? HoloUi.CYAN : HoloUi.PINK, in));
            HoloUi.bigText(g, font, HoloUi.decode(banner, in * 1.3f, 21), cx, y, 2.2f, s.won() ? HoloUi.CYAN : HoloUi.PINK);
        }
    }

    // ---------------------------------------------------------------- the results card

    static void renderResult(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = gui.getMinecraft();
        SciencePackets.SimResult r = ScienceClient.result();
        if (r == null || mc.options.hideGui) {
            return;
        }
        float age = ScienceClient.resultAge() + partialTick;
        if (age > RESULT_TICKS) {
            ScienceClient.dismissResult();
            return;
        }
        float fade = age > RESULT_TICKS - 20 ? (RESULT_TICKS - age) / 20f : 1f;
        Font font = mc.font;
        int shown = 0;
        for (SciencePackets.Gain gain : r.gains()) {
            if (gain.xp() > 0.05f || gain.points() > 0) {
                shown++;
            }
        }
        int w = 170, h = 52 + Math.max(1, shown) * 11;
        int x = width - w - 10, y = height / 2 - h / 2;
        g.pose().pushPose();
        g.pose().translate((1 - HoloUi.ease(age, 0, 12)) * 60, 0, 0);
        HoloUi.panel(g, x, y, w, h, age, Math.min(1f, age / 10f) * fade);
        if (age > 8) {
            int titleColor = HoloUi.alpha(r.won() ? HoloUi.CYAN : HoloUi.PINK, fade);
            boolean ejected = "eject".equals(r.why()) || "left".equals(r.why()) || r.why().isEmpty();
            String title = Component.translatable(r.won() ? "hud.noirm.sim.result.won" : ejected ? "hud.noirm.sim.result.eject"
                    : "hud.noirm.sim.result.lost").getString().toUpperCase(Locale.ROOT);
            HoloUi.glowText(g, font, HoloUi.decode(title, HoloUi.ease(age, 8, 12) * 1.3f, 4), x + 6, y + 5, titleColor);
            g.drawString(font, font.plainSubstrByWidth(r.name().getString(), w - 12), x + 6, y + 16, HoloUi.alpha(HoloUi.WHITE, fade), false);
            Component line = Component.translatable("hud.noirm.sim.result.line", r.beaten(), r.count(), Simulator.formatTime(r.ticks()));
            g.drawString(font, line, x + 6, y + 27, HoloUi.alpha(HoloUi.CYAN_DIM, fade), false);
            if (r.best()) {
                Component best = Component.translatable("hud.noirm.sim.result.best");
                HoloUi.chip(g, font, best, x + w - 10 - font.width(best), y + 26, HoloUi.alpha(HoloUi.GOLD, fade));
            }
            int ly = y + 40;
            int i = 0;
            if (shown == 0) {
                g.drawString(font, Component.translatable("hud.noirm.sim.result.nothing"), x + 6, ly, HoloUi.alpha(HoloUi.CYAN_DIM, fade), false);
            }
            for (SciencePackets.Gain gain : r.gains()) {
                if (gain.xp() <= 0.05f && gain.points() <= 0) {
                    continue;
                }
                float in = HoloUi.ease(age, 14 + i * 4, 8) * fade;
                String stat = Component.translatable("stat.noirm." + gain.key().toLowerCase(Locale.ROOT)).getString();
                g.drawString(font, stat, x + 8, ly, HoloUi.alpha(HoloUi.WHITE, in), false);
                String xp = "+" + String.format(Locale.ROOT, "%.1f", gain.xp() * Math.min(1f, (age - 14 - i * 4) / 16f)) + " XP";
                g.drawString(font, xp, x + 92, ly, HoloUi.alpha(HoloUi.CYAN, in), false);
                if (gain.points() > 0) {
                    g.drawString(font, "+" + gain.points(), x + w - 34, ly, HoloUi.alpha(HoloUi.GOLD, in), false);
                }
                if (gain.capped()) {
                    g.drawString(font, "■", x + w - 12, ly, HoloUi.alpha(HoloUi.AMBER, in), false);
                }
                ly += 11;
                i++;
            }
        }
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- the reflex trainer

    static void renderReflex(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = gui.getMinecraft();
        SciencePackets.ReflexState s = ScienceClient.reflexState();
        if (s == null || mc.options.hideGui) {
            return;
        }
        Font font = mc.font;
        float t = ScienceClient.now() + partialTick;
        int left = Math.max(0, s.left() - (int) ScienceClient.reflexAge());
        int cx = width / 2, y = 8;
        g.fill(cx - 70, y - 2, cx + 70, y + 30, 0x80051424);
        HoloUi.brackets(g, cx - 70, y - 2, 140, 32, HoloUi.CYAN, 4);
        Component title = Component.translatable("hud.noirm.reflex.title");
        g.drawString(font, title, cx - 66, y + 1, HoloUi.CYAN, false);
        String time = Simulator.formatTime(left);
        g.drawString(font, time, cx + 66 - font.width(time), y + 1, left < 200 ? HoloUi.PINK : HoloUi.WHITE, false);
        HoloUi.bar(g, cx - 66, y + 12, 132, 3, left / (float) com.noirm.science.Machines.REFLEX_TICKS, HoloUi.CYAN, t);
        Component score = Component.translatable("hud.noirm.reflex.score", s.score(), s.dodged(), s.fired(), s.hit());
        g.pose().pushPose();
        g.pose().translate(cx - 66, y + 19, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, score, 0, 0, HoloUi.WHITE, false);
        g.pose().popPose();
        if (s.streak() >= 3) {
            String streak = "×" + s.streak();
            float pulse = 1.2f + 0.1f * Mth.sin(t * 0.6f);
            HoloUi.bigText(g, font, streak, cx + 84, y + 14, pulse, s.streak() >= 10 ? HoloUi.GOLD : HoloUi.CYAN);
        }
    }

    // ---------------------------------------------------------------- registration

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ScienceHudRegistration {
        private ScienceHudRegistration() {}

        @SubscribeEvent
        public static void registerScienceOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("science_sim", ScienceHud::renderSim);
            event.registerAboveAll("science_result", ScienceHud::renderResult);
            event.registerAboveAll("science_reflex", ScienceHud::renderReflex);
            event.registerAboveAll("science_press", (gui, g, partialTick, width, height) -> {
                if (!gui.getMinecraft().options.hideGui) {
                    PressHud.render(g, width, height, partialTick);
                }
            });
            event.registerAboveAll("science_data_rush", (gui, g, partialTick, width, height) -> DataRush.render(g, width, height, partialTick));
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class ScienceHudEvents {
        private ScienceHudEvents() {}

        @SubscribeEvent
        public static void scienceLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            ScienceClient.reset();
        }
    }
}
