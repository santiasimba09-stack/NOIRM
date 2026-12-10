package com.noirm.client.impact;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.impact.FeelSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * Anime speed lines (docs/WAVE_UNIQUE_RUNS.md wave 2): when you move fast (a dash, a dodge, the Body Flicker, a
 * leap in a gate), thin white lines rush in from the screen's edges; others moving that fast leave white streaks in
 * the air behind them. Off with {@code speedLines = false}.
 */
public final class SpeedLines {
    /** Blocks per tick where the lines begin (a sprint is about 0.28) and where they're full. */
    public static final double START = 0.5, FULL = 1.3;
    /** Bigger jumps than this in one tick are teleports, not speed. */
    public static final double TELEPORT = 8;

    private static float intensity;
    private static float shown;

    private SpeedLines() {}

    /** Every client tick: how fast the player moved, and streaks behind fast movers near. */
    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            intensity = 0f;
            return;
        }
        double dx = mc.player.getX() - mc.player.xo, dy = mc.player.getY() - mc.player.yo, dz = mc.player.getZ() - mc.player.zo;
        double speed = Math.sqrt(dx * dx + dy * dy * 0.5 + dz * dz);
        float target = speed > TELEPORT ? 0f : (float) Mth.clamp((speed - START) / (FULL - START), 0, 1);
        if (mc.level.getGameTime() < ImpactClient.SpeedLinesTest.until) {
            target = 1f; // /noirm feel lines
        }
        intensity = target > intensity ? target : Math.max(target, intensity * 0.82f - 0.02f);
        if (FeelSettings.speedLines() && mc.level.getGameTime() % 2 == 0) {
            streaks(mc.level, mc.player);
        }
    }

    public static float intensity() {
        return intensity;
    }

    private static void streaks(ClientLevel level, Entity self) {
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(self.blockPosition()).inflate(32),
                e -> e != self && e.isAlive())) {
            double dx = e.getX() - e.xo, dy = e.getY() - e.yo, dz = e.getZ() - e.zo;
            double sq = dx * dx + dy * dy + dz * dz;
            if (sq < START * START * 1.4 || sq > TELEPORT * TELEPORT) {
                continue;
            }
            for (int i = 0; i < 3; i++) {
                double t = level.random.nextDouble();
                level.addParticle(com.noirm.vfx.Vfx.spark(0xFFFFFF, 0.08f, 6), e.getX() - dx * t,
                        e.getY() + e.getBbHeight() * (0.2 + 0.6 * level.random.nextDouble()) - dy * t, e.getZ() - dz * t,
                        -dx * 0.05, -dy * 0.05, -dz * 0.05);
            }
        }
    }

    /** The HUD overlay: lines rushing in from the edges, flickering every other tick. */
    static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        float target = FeelSettings.speedLines() && !mc.options.hideGui ? intensity : 0f;
        shown += (target - shown) * 0.5f;
        if (shown < 0.03f || mc.level == null) {
            return;
        }
        long seed = mc.level.getGameTime() / 2;
        // White lines with a few dark ones between, so they read on a bright sky and in a dark cave alike.
        rays(g, width / 2f, height / 2f, 56, seed, 0.6f - 0.14f * shown, 0xFFFFFF, 0.8f * shown);
        rays(g, width / 2f, height / 2f, 24, seed + 977, 0.66f - 0.14f * shown, 0x101418, 0.45f * shown);
    }

    /**
     * {@code count} thin wedges from {@code innerFrac} of the screen's half-diagonal out past the corners, pointing at
     * ({@code cx}, {@code cy}), in {@code rgb} at {@code alpha}: one batch of triangles.
     */
    static void rays(GuiGraphics g, float cx, float cy, int count, long seed, float innerFrac, int rgb, float alpha) {
        if (alpha <= 0f) {
            return;
        }
        g.flush();
        float r = ((rgb >> 16) & 0xFF) / 255f, gr = ((rgb >> 8) & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        int w = g.guiWidth(), h = g.guiHeight();
        float half = (float) Math.sqrt(w * w + h * h) * 0.5f;
        Random rng = new Random(seed * 31 + 7);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull(); // the wedges face either way
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        for (int i = 0; i < count; i++) {
            float ang = rng.nextFloat() * Mth.TWO_PI;
            float inner = half * (innerFrac + rng.nextFloat() * 0.18f);
            float outer = half * 1.1f;
            float width = 1f + rng.nextFloat() * 2.5f;
            float cos = Mth.cos(ang), sin = Mth.sin(ang);
            float px = -sin * width, py = cos * width;
            float a = alpha * (0.5f + 0.5f * rng.nextFloat());
            bb.vertex(m, cx + cos * inner, cy + sin * inner, 0).color(r, gr, b, 0f).endVertex();
            bb.vertex(m, cx + cos * outer + px, cy + sin * outer + py, 0).color(r, gr, b, a).endVertex();
            bb.vertex(m, cx + cos * outer - px, cy + sin * outer - py, 0).color(r, gr, b, a).endVertex();
        }
        BufferUploader.drawWithShader(bb.end());
        RenderSystem.enableCull();
    }
}
