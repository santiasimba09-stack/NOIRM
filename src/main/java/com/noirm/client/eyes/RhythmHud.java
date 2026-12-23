package com.noirm.client.eyes;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.client.ui.Theme;
import com.noirm.dojutsu.HyugaPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * The beat of the 64 Palms round the crosshair: a ring closes on a circle, and the press belongs where they meet. The number
 * of palms the beat throws stands under it, with a mark for each wave. Gold: dead on the beat; pale: close enough; a red
 * ring that breaks: missed.
 */
public final class RhythmHud {
    private static final float CIRCLE = 21, FAR = 52;
    private static HyugaPackets.Rhythm beat;
    private static float since, answeredAt = -100;
    private static int answer;

    private RhythmHud() {}

    static void clear() {
        beat = null;
        answeredAt = -100;
    }

    static void beat(HyugaPackets.Rhythm packet) {
        since = HyugaView.time();
        beat = packet.wave() < 0 ? null : packet;
        if (packet.how() > 0) {
            answer = packet.how();
            answeredAt = since;
        }
    }

    static void render(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        float now = HyugaView.time(), said = now - answeredAt;
        if (beat == null && said > 14 || gui.getMinecraft().options.hideGui) {
            return;
        }
        float cx = width / 2f, cy = height / 2f;
        if (said >= 0 && said < 12) { // how the last press went
            float p = said / 12f, a = (1 - p) * (1 - p);
            int colour = answer == 2 ? 0xFFD97A : answer == 1 ? 0xCFE8FF : 0xE04848;
            if (answer == 3) {
                for (int i = 0; i < 6; i++) { // the ring comes apart
                    float at = Mth.TWO_PI * i / 6f + 0.2f;
                    ring(g, cx + Mth.cos(at) * 10 * p, cy + Mth.sin(at) * 10 * p + 14 * p * p, CIRCLE, CIRCLE + 2.4f, at - 0.4f, at + 0.4f, colour, a);
                }
            } else {
                ring(g, cx, cy, CIRCLE + 18 * p, CIRCLE + 18 * p + 3.5f * (1 - p), 0, Mth.TWO_PI, colour, a);
                if (answer == 2) {
                    ring(g, cx, cy, CIRCLE + 30 * p, CIRCLE + 30 * p + 1.5f, 0, Mth.TWO_PI, 0xFFFFFF, a * 0.8f);
                }
            }
        }
        if (beat == null) {
            return;
        }
        float left = beat.ticks() - (now - since), total = Math.max(1, beat.ticks());
        float close = Mth.clamp(left / total, 0f, 1f);
        boolean near = Math.abs(left) <= 2.2f;
        ring(g, cx, cy, CIRCLE - 0.8f, CIRCLE + 0.8f, 0, Mth.TWO_PI, near ? 0xFFE9A8 : 0xBFE0FF, near ? 1f : 0.65f);
        for (int i = 0; i < 8; i++) { // eight marks, like the trigrams' places
            float a = Mth.TWO_PI * i / 8f;
            ring(g, cx, cy, CIRCLE + 2, CIRCLE + 4.5f, a - 0.05f, a + 0.05f, 0xBFE0FF, 0.6f);
        }
        float r = CIRCLE + (FAR - CIRCLE) * close - (left < 0 ? Math.min(5f, -left) : 0);
        ring(g, cx, cy, r - 1.1f, r + 1.1f, 0, Mth.TWO_PI, near ? 0xFFFFFF : 0x8FC4FF, 0.35f + 0.65f * (1 - close));
        Font font = Minecraft.getInstance().font;
        String count = Component.translatable("hud.noirm.palms", beat.palms()).getString();
        g.drawString(font, count, Math.round(cx - font.width(count) / 2f), Math.round(cy + CIRCLE + 9), near ? 0xFFFFE9A8 : 0xFFE4F2FF, true);
        if (beat.wave() == 0) {
            Component hint = Component.translatable("hud.noirm.palms.hint");
            g.drawString(font, hint, Math.round(cx - font.width(hint) / 2f), Math.round(cy + CIRCLE + 28), 0xFFBFE0FF, true);
        }
        int w = beat.waves() * 7 - 3, x = Math.round(cx - w / 2f), y = Math.round(cy + CIRCLE + 21);
        for (int i = 0; i < beat.waves(); i++) {
            g.fill(x + i * 7, y, x + i * 7 + 4, y + 2, i < beat.wave() ? 0xFFFFD97A : i == beat.wave() ? 0xFFFFFFFF : Theme.alpha(0xFF8FC4FF, 0.35f));
        }
    }

    /** A band of a ring, soft at both edges. */
    static void ring(GuiGraphics g, float cx, float cy, float r0, float r1, float from, float to, int rgb, float alpha) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        int steps = Math.max(2, Math.round((to - from) * 14));
        float soft = 0.7f, red = (rgb >> 16 & 0xFF) / 255f, green = (rgb >> 8 & 0xFF) / 255f, blue = (rgb & 0xFF) / 255f;
        float[] r = {r0 - soft, r0, r1, r1 + soft}, a = {0, alpha, alpha, 0};
        for (int i = 0; i < steps; i++) {
            float a0 = from + (to - from) * i / steps, a1 = from + (to - from) * (i + 1) / steps;
            for (int band = 0; band < 3; band++) {
                b.vertex(m, cx + Mth.cos(a0) * r[band], cy + Mth.sin(a0) * r[band], 0).color(red, green, blue, a[band]).endVertex();
                b.vertex(m, cx + Mth.cos(a1) * r[band], cy + Mth.sin(a1) * r[band], 0).color(red, green, blue, a[band]).endVertex();
                b.vertex(m, cx + Mth.cos(a1) * r[band + 1], cy + Mth.sin(a1) * r[band + 1], 0).color(red, green, blue, a[band + 1]).endVertex();
                b.vertex(m, cx + Mth.cos(a0) * r[band + 1], cy + Mth.sin(a0) * r[band + 1], 0).color(red, green, blue, a[band + 1]).endVertex();
            }
        }
        RenderSystem.disableCull();
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class RhythmRegistration {
        private RhythmRegistration() {}

        @SubscribeEvent
        public static void registerRhythm(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("palms_rhythm", RhythmHud::render);
        }
    }
}
