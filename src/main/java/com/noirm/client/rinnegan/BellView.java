package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.rinnegan.RinneBell;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneVerdict;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The word over the world while a bell waits: "Guilty?", what it has heard, and the two keys that answer it. No page opens, the fight goes on round it. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class BellView {
    private static RinneBell bell;
    private static int hears, asked;
    private static float there, before;

    private BellView() {}

    @SubscribeEvent
    public static void bellAsks(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        before = there;
        if (mc.level == null || mc.player == null) {
            bell = null;
            there = 0;
            return;
        }
        if (bell == null || bell.isRemoved() || bell.asks() != mc.player.getId()) {
            bell = null;
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof RinneBell one && one.asks() == mc.player.getId()) {
                    bell = one;
                    hears = one.hears();
                    asked = 0;
                }
            }
        }
        asked++;
        there = Mth.clamp(there + (bell != null ? 0.12f : -0.16f), 0f, 1f);
    }

    /** Does a bell wait for the local player's word? */
    public static boolean asks() {
        return bell != null;
    }

    private static void question(GuiGraphics g, float partial, int width, int height) {
        float t = Mth.lerp(partial, before, there);
        Minecraft mc = Minecraft.getInstance();
        if (t <= 0.02f || mc.player == null || mc.options.hideGui) {
            return;
        }
        Font font = mc.font;
        float ease = t * t * (3 - 2 * t), time = mc.player.tickCount + partial, cx = width / 2f, y = height * 0.60f + 6 * (1 - ease);
        int tint = 0xFF000000 | RinnePath.NARAKA.color();
        IrisArt.halo(g, cx, y + 16, 0, 150, Theme.alpha(0xFF0A0610, 0.66f), 0x000A0610, ease);
        Component word = Component.translatable("bell.noirm.guilty");
        float big = 2.4f + 0.04f * Mth.sin(time * 0.12f);
        PoseStack pose = g.pose();
        for (int k = 2; k >= 0; k--) { // the word, and its own echo behind it
            float s = big * (1 + k * (0.10f + 0.04f * Mth.sin(time * 0.24f)));
            pose.pushPose();
            pose.translate(cx - font.width(word) * s / 2, y - 4 * s + 2, 0);
            pose.scale(s, s, 1);
            g.drawString(font, word, 0, 0, Theme.alpha(k == 0 ? 0xFFFFF4E4 : tint, ease * (k == 0 ? 1f : 0.26f / k)), k == 0);
            pose.popPose();
        }
        Component heard = Component.translatable("bell.noirm.hears", RinneVerdict.heard(hears));
        float small = Math.max(Ui.smallScale(), 0.75f), wide = font.width(heard) * small;
        Ui.small(g, font, heard, Math.round(cx - wide / 2), Math.round(y + 16), small, Theme.alpha(hears < RinneVerdict.WICKED ? 0xFFFFB0A4 : 0xFFCFE8D8, ease));
        float left = bell == null ? 0 : Mth.clamp(1 - (asked + partial) / RinneVerdict.WAITS, 0f, 1f), half = 74;
        g.fill(Math.round(cx - half * left), Math.round(y + 27), Math.round(cx + half * left), Math.round(y + 28), Theme.alpha(tint, ease * 0.9f));
        answer(g, font, true, cx - 8, y + 33, ease);
        answer(g, font, false, cx + 8, y + 33, ease);
    }

    /** Its key in a small box, and the word beside it: "guilty" ends left of the middle, "let them go" begins right of it. */
    private static void answer(GuiGraphics g, Font font, boolean guilty, float x, float y, float alpha) {
        Component key = (CentreView.on() ? guilty ? Minecraft.getInstance().options.keyAttack : Minecraft.getInstance().options.keyUse : guilty ? PathWheel.FIRST : PathWheel.SECOND).getTranslatedKeyMessage();
        Component text = Component.translatable(guilty ? "bell.noirm.yes" : "bell.noirm.no");
        int k = font.width(key) + 6, w = k + 5 + font.width(text), at = Math.round(guilty ? x - w : x), top = Math.round(y);
        int color = guilty ? 0xFFFF8A7A : 0xFFFFE3A0;
        g.fill(at, top, at + k, top + 12, Theme.alpha(color, alpha * 0.9f));
        g.fill(at + 1, top + 1, at + k - 1, top + 11, Theme.alpha(0xFF140D14, alpha));
        g.drawString(font, key, at + 3, top + 2, Theme.alpha(color, alpha), false);
        g.drawString(font, text, at + k + 5, top + 2, Theme.alpha(0xFFF2ECFF, alpha), true);
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class BellRegistration {
        private BellRegistration() {}

        @SubscribeEvent
        public static void registerBellQuestion(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("bell_question", (gui, g, partial, width, height) -> question(g, partial, width, height));
        }
    }
}
