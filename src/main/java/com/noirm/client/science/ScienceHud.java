package com.noirm.client.science;

import com.noirm.Noirm;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Skin;
import com.noirm.client.ui.Theme;
import com.noirm.client.workout.GymHud;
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

import java.util.List;
import java.util.Locale;

/** On the screen while somebody dreams of a fight (0.66.0): who it is and who still stands, a brushed count before it begins, how it ended, and what it taught. */
public final class ScienceHud {
    /** How long the last card stays up. */
    public static final int RESULT_TICKS = 20 * 10;

    private ScienceHud() {}

    static void renderSim(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = gui.getMinecraft();
        SciencePackets.SimState s = ScienceClient.sim();
        if (!s.active() || mc.options.hideGui) {
            return;
        }
        Font font = mc.font;
        float age = ScienceClient.simAge() + partialTick;
        int cx = width / 2;
        // who, and a stroke for each of them that still stands
        String name = Paper.who(s.name().getString());
        HudKit.text(g, font, name, cx - font.width(name) / 2, 8, Theme.TEXT, 1f);
        for (int i = 0; i < s.count(); i++) {
            boolean up = i < s.copiesLeft() || s.countdown() > 0;
            Skin.stroke(g, cx - s.count() * 11 + i * 22 + 1, 20, 20, 4, up ? Theme.TEXT : 0xFF7A241C, up ? 0.95f : 0.6f);
        }
        int left = Math.max(0, s.left() - (s.countdown() > 0 || s.over() ? 0 : (int) age));
        if (left < 20 * 60 && s.countdown() <= 0) { // the last minute of the night
            String time = Simulator.formatTime(left);
            HudKit.text(g, font, time, cx - font.width(time) / 2, 28, 0xFFC96A5C, 1f);
        }
        // three, two, one
        int countdown = (int) Math.max(0, s.countdown() - age);
        if (countdown > 0) {
            int n = (countdown + 19) / 20;
            float within = 1f - (countdown % 20) / 20f;
            GymHud.number(g, n, cx, height * 0.36f, 46f * (1.25f - 0.25f * Math.min(1f, within * 4f)), Theme.TEXT, Math.min(1f, (1f - within) * 2.5f));
        }
        if (s.eject() > 0 && !s.over()) { // waking up
            float f = s.eject() / (float) Simulator.EJECT_TICKS;
            g.fill(0, 0, width, height, Theme.alpha(0xFFE8E2D4, f * f * 0.8f));
            Component wake = Component.translatable("hud.noirm.sim.ejecting");
            HudKit.text(g, font, wake, cx - font.width(wake) / 2, height / 2 + 24, Theme.TEXT, 1f);
        }
        if (s.over()) {
            float in = Mth.clamp(age / 8f, 0f, 1f);
            String how = Component.translatable(s.won() ? "hud.noirm.sim.complete" : "hud.noirm.sim.fallen." + (s.why().isEmpty() ? "left" : s.why())).getString();
            int y = Math.round(height * 0.36f), w = Math.max(150, font.width(how) * 2 + 60);
            Skin.stroke(g, cx - Math.round(w / 2f * in), y - 15, Math.round(w * in), 30, s.won() ? 0xFF14121A : 0xFF4A1512, 0.9f);
            g.pose().pushPose();
            g.pose().translate(cx, y - 7, 0);
            g.pose().scale(2f, 2f, 1f);
            g.drawString(font, how, -font.width(how) / 2, 0, Theme.alpha(s.won() ? 0xFFF0E8D8 : 0xFFE7B9AE, Math.max(0.05f, in)), false);
            g.pose().popPose();
        }
    }

    // ---------------------------------------------------------------- what it taught

    static void renderResult(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = gui.getMinecraft();
        SciencePackets.SimResult r = ScienceClient.result();
        if (r == null || mc.options.hideGui) {
            return;
        }
        float age = ScienceClient.resultAge() + partialTick - DreamVeil.TICKS * 0.6f;
        if (age < 0) {
            return;
        }
        if (age > RESULT_TICKS) {
            ScienceClient.dismissResult();
            return;
        }
        float a = Math.min(Mth.clamp(age / 8f, 0f, 1f), Mth.clamp((RESULT_TICKS - age) / 20f, 0f, 1f));
        if (a < 0.05f) {
            return;
        }
        Font font = mc.font;
        List<SciencePackets.Gain> gains = r.gains().stream().filter(x -> x.xp() > 0.05f || x.points() > 0).toList();
        int w = 164, h = 46 + Math.max(1, gains.size()) * 11, x = width - w - 10, y = height / 2 - h / 2;
        g.fill(x, y, x + w, y + h, Theme.alpha(0xFFDDD3BD, 0.93f * a));
        g.fill(x + 2, y + 2, x + w - 2, y + 3, Theme.alpha(Paper.INK, 0.25f * a));
        g.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, Theme.alpha(Paper.INK, 0.25f * a));
        boolean woke = "eject".equals(r.why()) || "left".equals(r.why()) || r.why().isEmpty();
        g.drawString(font, Component.translatable(r.won() ? "hud.noirm.sim.result.won" : woke ? "hud.noirm.sim.result.eject" : "hud.noirm.sim.result.lost"), x + 8, y + 7,
                Theme.alpha(r.won() ? Paper.INK : Paper.RED, a), false);
        g.drawString(font, font.plainSubstrByWidth(Paper.who(r.name().getString()), w - 16), x + 8, y + 18, Theme.alpha(Paper.FADED, a), false);
        String line = Component.translatable("hud.noirm.sim.result.line", r.beaten(), r.count(), Simulator.formatTime(r.ticks())).getString();
        if (r.best()) {
            String best = Component.translatable("hud.noirm.sim.result.best").getString();
            g.drawString(font, best, x + w - 8 - font.width(best), y + 28, Theme.alpha(Paper.GOLD, a), false);
        }
        g.drawString(font, line, x + 8, y + 28, Theme.alpha(Paper.FADED, a), false);
        int ly = y + 41;
        if (gains.isEmpty()) {
            g.drawString(font, Component.translatable("hud.noirm.sim.result.nothing"), x + 8, ly, Theme.alpha(Paper.FADED, a), false);
        }
        for (SciencePackets.Gain gain : gains) {
            g.drawString(font, Component.translatable("stat.noirm." + gain.key().toLowerCase(Locale.ROOT)), x + 8, ly, Theme.alpha(Paper.INK, a), false);
            String much = gain.points() > 0 ? "+" + gain.points() : String.format(Locale.ROOT, "+%.1f XP", gain.xp());
            g.drawString(font, much, x + w - 8 - font.width(much), ly, Theme.alpha(gain.points() > 0 ? Paper.GOLD : Paper.FADED, a), false);
            ly += 11;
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
            event.registerAboveAll("dream_veil", (gui, g, partialTick, width, height) -> DreamVeil.render(g, width, height, partialTick));
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class ScienceHudEvents {
        private ScienceHudEvents() {}

        @SubscribeEvent
        public static void scienceLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            ScienceClient.reset();
        }

        /** Between the two worlds the eyes are shut: no "joining world". */
        @SubscribeEvent
        public static void shutEyes(net.minecraftforge.client.event.ScreenEvent.Render.Post event) {
            if (event.getScreen() instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen && (DreamSky.inside() || ScienceClient.sim().active() || DreamVeil.covers())) {
                event.getGuiGraphics().fill(0, 0, event.getScreen().width, event.getScreen().height, 600, DreamVeil.ink());
            }
        }
    }
}
