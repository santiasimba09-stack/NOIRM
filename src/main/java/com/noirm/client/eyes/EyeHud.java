package com.noirm.client.eyes;

import com.noirm.Noirm;
import com.noirm.client.ui.HudLayout;
import com.noirm.dojutsu.EyeSide;
import com.noirm.dojutsu.EyeSync;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Two eye icons in the bottom-left corner (docs/WAVE_EYES.md): each eye drawn as it is, red with its tomoe or its
 * Mangekyō, dark when blind, under a band when covered, with its own strain bar below. Kamui adds the count of what
 * it holds, a swirl while you're intangible, and the time left when someone else's Kamui holds you.
 * Drawn pixel by pixel (no texture), so any pattern colour works.
 */
public final class EyeHud {
    /** One eye icon's size in GUI pixels. */
    static final int W = 24, H = 13;
    private static final int GAP = 4;

    private EyeHud() {}

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.screen instanceof ChatScreen) {
            return; // out of the way of the chat box, which opens over the same corner
        }
        keyCard(g, mc, width, height);
        EyeSync.EyeState s = ClientEyes.state();
        boolean eyes = (s.left().present() || s.right().present()) && com.noirm.vfx.VfxSettings.eyeIcons();
        com.noirm.dojutsu.EyePackets.Growth growth = ClientGrowth.now();
        if (!eyes && !s.inside() && growth.shockSeconds() == 0) {
            return; // no Sharingan: only someone held in a Kamui gets a line (the time until they're let out)
        }
        float t = mc.player.tickCount + partialTick;
        int x = HudLayout.MARGIN;
        int y = height - HudLayout.MARGIN - H - 5;
        boolean bar = com.noirm.client.rinnegan.CentreView.bar(); // in the Centre the wheel below says it all
        if (bar) {
            com.noirm.client.rinnegan.RinneHud.eyes(g, x, y, W, H, GAP, partialTick);
        } else if (eyes) {
            // On screen the wearer's right eye is on the left, as in a mirror-less portrait: right, then left.
            // Hundreds of one-pixel fills: batched into one draw.
            g.drawManaged(() -> {
                drawEye(g, x, y, s, EyeSide.RIGHT, t);
                drawEye(g, x + W + GAP, y, s, EyeSide.LEFT, t);
            });
            pattern(g, x, y, s, EyeSide.RIGHT, t);
            pattern(g, x + W + GAP, y, s, EyeSide.LEFT, t);
            com.noirm.client.rinnegan.RinneHud.eyes(g, x, y, W, H, GAP, partialTick);
        }
        ClientSusanoo.State giant = ClientSusanoo.of(mc.player.getId());
        if (giant != null) {
            susanoo(g, mc, giant, x, y - (growth.shockSeconds() > 0 ? 36 : 25), t);
        }
        int textX = eyes ? x + 2 * W + GAP + 5 : x;
        int line = y + 1;
        if (growth.shockSeconds() > 0) { // the timing shock, with the time it still lasts
            g.drawString(mc.font, Component.translatable("hud.noirm.eyes.shock", EyesScreen.clock(growth.shockSeconds())), x, y - 12, 0xE8A050, true);
        } else if (System.currentTimeMillis() - ClientGrowth.changedAt() < NOTE_MS && (growth.free() > 0 || growth.waiting())) {
            g.drawString(mc.font, growth.waiting() ? Component.translatable("hud.noirm.eyes.waiting")
                    : Component.translatable("hud.noirm.eyes.points", growth.free(), com.noirm.client.PowerKeys.SHARINGAN.getTranslatedKeyMessage()),
                    x, y - 12, growth.waiting() ? 0xF06050 : 0xE8C060, true);
        }
        if (s.phaseTicks() > 0) {
            g.drawString(mc.font, Component.translatable("hud.noirm.eyes.intangible", s.phaseTicks() / 20), textX, line, 0xB8B8F0, true);
            line += 10;
        }
        if (s.inside()) {
            g.drawString(mc.font, Component.translatable(s.safety() >= 0 ? "hud.noirm.eyes.held" : "hud.noirm.eyes.inside",
                    Math.max(0, s.safety())), textX, line, 0x9090C0, true);
            line += 10;
        }
        if ((s.stored() > 0 || s.captives() > 0) && line < y + H + 4) {
            g.drawString(mc.font, Component.translatable("hud.noirm.eyes.holding", s.captives(), s.stored()), textX, line, 0x8A8AA8, true);
        }
    }

    /** Your Susanoo: its stage and what strength it has left, in its own colour, cracking as it goes. */
    private static void susanoo(GuiGraphics g, Minecraft mc, ClientSusanoo.State s, int x, int y, float t) {
        int w = 92, color = 0xFF000000 | s.color;
        float left = Mth.clamp(s.health / 100f, 0f, 1f);
        Component name = Component.translatable(s.worn ? "hud.noirm.susanoo.worn" : "hud.noirm.susanoo." + s.stage);
        g.drawString(mc.font, name, x, y, com.noirm.client.ui.Theme.mix(color, 0xFFFFFFFF, 0.55f), true);
        int by = y + 11;
        g.fill(x - 1, by - 1, x + w + 1, by + 6, 0xB0000000);
        int end = x + Math.round(w * left);
        boolean low = left < 0.3f;
        float beat = low ? 0.5f + 0.5f * Mth.sin(t * 0.5f) : 1f;
        g.fillGradient(x, by, end, by + 5, com.noirm.client.ui.Theme.mix(color, 0xFFFFFFFF, 0.45f * beat), com.noirm.client.ui.Theme.mix(color, 0xFF000000, 0.35f));
        for (int i = 0; i < 7; i++) { // it cracks as it weakens
            int cx = x + 8 + i * 12 + (i * 5) % 4;
            if (cx < end && left < 0.95f - i * 0.11f) {
                g.fill(cx, by, cx + 1, by + 2, 0xD0000000);
                g.fill(cx + 1, by + 2, cx + 2, by + 4, 0xD0000000);
                g.fill(cx, by + 4, cx + 1, by + 5, 0xD0000000);
            }
        }
        if (s.guard) {
            g.fill(x - 1, by - 1, x + w + 1, by, 0xFFFFFFFF);
            g.fill(x - 1, by + 5, x + w + 1, by + 6, 0xFFFFFFFF);
        }
    }

    /** How long a note about free points or a missing moment stays by the icons. */
    private static final int NOTE_MS = 9000;
    private static long cardSince;

    /** Your eyes have opened and you have never pressed the eye key: the card that shows it (question 30). */
    private static void keyCard(GuiGraphics g, Minecraft mc, int width, int height) {
        boolean show = ClientGrowth.now().card() && (ClientEyes.state().active() || com.noirm.client.ClientCombat.isCombatMode()) && mc.screen == null
                && !AwakeningScene.titled();
        long now = System.currentTimeMillis();
        if (!show) {
            cardSince = 0;
            return;
        }
        if (cardSince == 0) {
            cardSince = now;
        }
        float in = com.noirm.client.ui.Anim.easeOutBack(Mth.clamp((now - cardSince) / 260f, 0f, 1f));
        Component text = Component.translatable("hud.noirm.eyes.card");
        String key = com.noirm.client.PowerKeys.SHARINGAN.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
        int keyW = Math.max(18, mc.font.width(key) + 10);
        int w = keyW + mc.font.width(text) + 26, h = 30;
        int x = (width - w) / 2, y = Math.round(height * 0.27f - (1 - in) * 24);
        com.noirm.client.ui.Ui.panel(g, x, y, w, h);
        float press = 0.5f + 0.5f * Mth.sin(now % 100000 / 180f);
        int down = press > 0.8f ? 1 : 0; // the key bobs, as if tapped
        com.noirm.client.ui.Ui.roundRect(g, x + 8, y + 7 + 2, keyW, 16, 0xFF4A0A0E);
        com.noirm.client.ui.Ui.roundRect(g, x + 8, y + 6 + down, keyW, 16, com.noirm.client.ui.Theme.mix(0xFF8E1820, 0xFFD8262E, press));
        g.drawString(mc.font, key, x + 8 + (keyW - mc.font.width(key)) / 2, y + 10 + down, 0xFFFFF0E8, false);
        g.drawString(mc.font, text, x + keyW + 16, y + 11, com.noirm.client.ui.Theme.TEXT, false);
    }

    private static void drawEye(GuiGraphics g, int x, int y, EyeSync.EyeState s, EyeSide side, float t) {
        EyeSync.Eye eye = s.eye(side);
        // The lid's shadow, so the icon reads on any background.
        almond(g, x - 1, y - 1, W + 2, H + 2, 0x90000000);
        if (!eye.present()) {
            if (s.transplanted()) {
                naturalEye(g, x, y);
            } else {
                // An empty socket: a closed, dark line.
                almond(g, x, y + H / 2 - 1, W, 3, 0xFF2A2020);
            }
            return;
        }
        boolean covered = s.covered() && s.transplanted() && eye.present();
        int sclera = eye.blind() ? 0xFFB8B0A8 : 0xFFF2EEE6;
        almond(g, x, y, W, H, sclera);
        int cx = x + W / 2, cy = y + H / 2;
        int r = 5;
        boolean open = s.active() && !eye.blind();
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                float d = Mth.sqrt(dx * dx + dy * dy);
                if (d > r + 0.3f || !insideAlmond(cx + dx - x, cy + dy - y)) {
                    continue;
                }
                g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, irisColor(s, eye, open, dx, dy, d, t));
            }
        }
        if (eye.blind()) {
            // A clouded eye: a pale film across it.
            almond(g, x + 2, y + 2, W - 4, H - 4, 0x60C8C0B8);
        }
        if (covered) {
            // The cloth over the eye: a navy band with a steel glint, like the slanted forehead protector.
            g.fill(x - 2, y - 1, x + W + 2, y + H + 1, 0xF0182038);
            g.fill(x - 2, y + 2, x + W + 2, y + 3, 0xFF34446A);
            g.fill(x + 3, y + H / 2 - 1, x + W - 3, y + H / 2 + 1, 0xFF8C96A8);
        }
        if (side == EyeSide.RIGHT && s.phaseTicks() > 0) {
            swirl(g, cx, cy, t, 0xC0B8B8F0);
        }
        // The strain bar: green, then yellow, then red; grey when the eye can't strain (Eternal).
        float strain = Mth.clamp(eye.strain() / 100f, 0f, 1f);
        int barY = y + H + 2;
        g.fill(x, barY, x + W, barY + 2, 0xA0000000);
        int color = s.eternal() ? 0xFF8C8CA0 : strain < 0.7f ? 0xFF5CC85C : strain < 0.85f ? 0xFFE8C23A : 0xFFD03030;
        if (eye.blind()) {
            color = 0xFF505050;
        }
        g.fill(x, barY, x + Math.round(W * (eye.blind() ? 1f : strain)), barY + 2, color);
        long flash = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime() - ClientEyes.changedAt();
        if (flash >= 0 && flash < 20) {
            almond(g, x, y, W, H, ((int) (0x80 * (1 - flash / 20f)) << 24) | 0xFFFFFF);
        }
    }

    /** An open Mangekyō: its own pattern over the iris, turning slowly. */
    private static void pattern(GuiGraphics g, int x, int y, EyeSync.EyeState s, EyeSide side, float t) {
        EyeSync.Eye eye = s.eye(side);
        if (!s.mangekyo() || s.shut() || !s.active() || !eye.present() || eye.blind() || s.covered() && s.transplanted()) {
            return;
        }
        com.noirm.client.MangekyoEffects.drawPattern(g, x + W / 2f, y + H / 2f, H - 1, s.pattern(), t * 1.2f, 1f);
    }

    /** Your own eye beside an implanted one (Kakashi's right): plain, dark, no strain bar. */
    private static void naturalEye(GuiGraphics g, int x, int y) {
        almond(g, x, y, W, H, 0xFFF2EEE6);
        int cx = x + W / 2, cy = y + H / 2;
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                float d = Mth.sqrt(dx * dx + dy * dy);
                if (d > 4.3f || !insideAlmond(cx + dx - x, cy + dy - y)) {
                    continue;
                }
                g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, d < 1.6f ? 0xFF0A0606 : d > 3.5f ? 0xFF1A1414 : 0xFF3A2E28);
            }
        }
    }

    /** The iris and pupil at (dx, dy) from the centre. */
    private static int irisColor(EyeSync.EyeState s, EyeSync.Eye eye, boolean open, int dx, int dy, float d, float t) {
        if (eye.blind()) {
            return d < 1.6f ? 0xFF4A4646 : 0xFF6E6A66;
        }
        if (!open) {
            // Dormant: a plain dark eye.
            return d < 1.6f ? 0xFF0A0606 : (d > 4.4f ? 0xFF1A1010 : 0xFF2E2220);
        }
        boolean white = com.noirm.client.ClientPowers.localFused(); // a child of both clans
        if (d > 4.6f) {
            return white ? 0xFF3A345C : 0xFF120606; // the iris rim
        }
        if (d < 1.4f) {
            return white ? 0xFFCFC6EA : 0xFF050000;
        }
        if (d > 2.4f && d < 3.4f) {
            // Tomoe: one dot per stage on the ring, turning.
            for (int i = 0; i < s.stage(); i++) {
                double at = i * Math.PI * 2 / Math.max(1, s.stage()) + t * 0.03;
                double tx = Math.cos(at) * 2.9, ty = Math.sin(at) * 2.9;
                if ((dx - tx) * (dx - tx) + (dy - ty) * (dy - ty) < 1.1) {
                    return 0xFF050000;
                }
            }
            return white ? 0xFFD8506A : 0xFFB0101A; // the faint ring the tomoe sit on
        }
        return white ? 0xFFF6F2FF : 0xFFD81E24;
    }

    /** A small Kamui swirl over an eye (intangible). */
    private static void swirl(GuiGraphics g, int cx, int cy, float t, int color) {
        for (int i = 0; i < 18; i++) {
            double a = i * 0.7 + t * 0.15;
            double rad = 2 + i * 0.4;
            int px = cx + (int) Math.round(Math.cos(a) * rad);
            int py = cy + (int) Math.round(Math.sin(a) * rad * 0.6);
            g.fill(px, py, px + 1, py + 1, color);
        }
    }

    /** Fills an almond (eye) shape. */
    static void almond(GuiGraphics g, int x, int y, int w, int h, int color) {
        for (int row = 0; row < h; row++) {
            float f = (float) Math.pow(Math.sin(Math.PI * (row + 0.5) / h), 0.6);
            int half = Math.round(w * 0.5f * f);
            g.fill(x + w / 2 - half, y + row, x + w / 2 + half, y + row + 1, color);
        }
    }

    private static boolean insideAlmond(int px, int py) {
        if (py < 0 || py >= H) {
            return false;
        }
        float f = (float) Math.pow(Math.sin(Math.PI * (py + 0.5) / H), 0.6);
        int half = Math.round(W * 0.5f * f);
        return px >= W / 2 - half && px < W / 2 + half;
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class EyeHudRegistration {
        private EyeHudRegistration() {}

        @SubscribeEvent
        public static void registerEyeOverlay(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("eyes", EyeHud::render);
        }
    }
}
