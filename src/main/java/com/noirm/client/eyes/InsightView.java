package com.noirm.client.eyes;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.dojutsu.EyePackets;
import com.noirm.dojutsu.Insight;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What open Sharingan eyes see (docs/WAVE_SHARINGAN.md, the insight kit): every ninja burning in the colour of their
 * own chakra, a mark over whoever isn't what they seem, a jutsu's name over the hands that weave it, and words read
 * from far lips. The server decides what can be read ({@link Insight}); this draws it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class InsightView {
    /** Nearer than this the flames also show through walls, faintly. */
    static final double THROUGH_WALLS = 12;
    private static final int TONGUES = 13;

    private static final class Told {
        final EyePackets.Words words;
        final long at = System.currentTimeMillis();

        Told(EyePackets.Words words) {
            this.words = words;
        }

        float left() {
            return words.ticks() * 50f - (System.currentTimeMillis() - at);
        }
    }

    private static List<EyePackets.Reading> readings = List.of();
    private static final Map<Integer, Told> SEALS = new LinkedHashMap<>(), LIPS = new LinkedHashMap<>();

    private InsightView() {}

    public static void readings(EyePackets.Readings packet) {
        readings = packet.all();
        if (readings.isEmpty()) {
            LIPS.clear();
        }
    }

    public static void words(EyePackets.Words packet) {
        (packet.lips() ? LIPS : SEALS).put(packet.entity(), new Told(packet));
    }

    static void reset() {
        readings = List.of();
        SEALS.clear();
        LIPS.clear();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || readings.isEmpty() && SEALS.isEmpty() && LIPS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || AwakeningScene.eyesShut()) {
            return;
        }
        Camera camera = event.getCamera();
        float partial = event.getPartialTick();
        PoseStack pose = event.getPoseStack();
        List<EyePackets.Reading> near = new ArrayList<>();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc(); // (added light would vanish against a bright sky)
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableDepthTest();
        flames(mc, readings, camera, pose, partial, 1f);
        for (EyePackets.Reading r : readings) {
            Entity e = mc.level.getEntity(r.entity());
            if (e != null && e.distanceTo(mc.player) <= (ClientGrowth.uses(com.noirm.dojutsu.EyeSkill.TRUTH) ? Insight.CHAKRA_RANGE * 2 : THROUGH_WALLS) && !mc.player.hasLineOfSight(e)) {
                near.add(r);
            }
        }
        RenderSystem.disableDepthTest();
        flames(mc, near, camera, pose, partial, 0.45f);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();

        for (EyePackets.Reading r : readings) {
            Entity e = mc.level.getEntity(r.entity());
            if (r.flags() != 0 && e != null) {
                label(mc, camera, pose, partial, e, mark(r.flags()), (r.flags() & Insight.OPENING) != 0 ? 0xFFFFC050 : 0xFFFF5048, 0.62f, 0.028f, 1f);
            }
            if (r.level() >= 0 && e != null && e.isAlive()) { // how much chakra they have left, as a row of small flames
                label(mc, camera, pose, partial, e, level(r.level()), 0xFF000000 | mix(r.colour(), 0xFFFFFF, 0.35f), 0.40f, 0.022f, 0.95f);
            }
        }
        told(mc, SEALS, camera, pose, partial, 0.95f, 0.034f);
        told(mc, LIPS, camera, pose, partial, 0.62f, 0.030f);
    }

    /** Ten marks, as many full as they have tenths of their chakra ({@code level}: 0-20). */
    private static Component level(int level) {
        int full = Mth.clamp(Math.round(level / 2f), 0, 10);
        return Component.literal("■".repeat(full) + "□".repeat(10 - full));
    }

    /** What is off about someone, as one line: a sign and a word for each. */
    static Component mark(int flags) {
        var text = Component.empty();
        String[] keys = {"genjutsu", "disguised", "hidden", "clone", "opening"};
        boolean more = false;
        for (int i = 0; i < keys.length; i++) {
            if ((flags & 1 << i) != 0) {
                text.append(more ? " · " : "").append(Component.translatable("insight.noirm." + keys[i]));
                more = true;
            }
        }
        return text;
    }

    private static void told(Minecraft mc, Map<Integer, Told> all, Camera camera, PoseStack pose, float partial, float above, float scale) {
        for (Iterator<Told> it = all.values().iterator(); it.hasNext(); ) {
            Told told = it.next();
            Entity e = mc.level.getEntity(told.words.entity());
            float left = told.left();
            if (left <= 0 || e == null || !e.isAlive()) {
                it.remove();
                continue;
            }
            float in = Mth.clamp((System.currentTimeMillis() - told.at) / 120f, 0f, 1f);
            Component text = told.words.lips() ? Component.literal("“").append(told.words.text()).append("”") : told.words.text();
            // it grows with distance, so it can still be read across a field
            float far = Math.max(1f, e.distanceTo(mc.player) / 9f);
            label(mc, camera, pose, partial, e, text, 0xFF000000 | told.words.colour(), above, scale * Math.min(far, 3.2f) * (0.7f + 0.3f * in),
                    Math.min(in, Math.min(1f, left / 250f)));
        }
    }

    private static void label(Minecraft mc, Camera camera, PoseStack pose, float partial, Entity e, Component text, int color, float above, float scale,
                              float alpha) {
        int a = (int) (255 * alpha);
        if (a < 8) {
            return;
        }
        Vec3 at = e.getPosition(partial).add(0, e.getBbHeight() + above, 0).subtract(camera.getPosition());
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(camera.rotation());
        pose.scale(-scale, -scale, scale);
        Matrix4f m = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        float x = -mc.font.width(text) / 2f;
        // the see-through text type needs the depth test off already; the panel first, then the words over it
        RenderSystem.disableDepthTest();
        mc.font.drawInBatch(text, x, 0, 0x08000000 | color & 0xFFFFFF, false, m, buffers, Font.DisplayMode.SEE_THROUGH, (int) (a * 0.62f) << 24 | 0x100204, 0xF000F0);
        buffers.endBatch();
        mc.font.drawInBatch(text, x, 0, a << 24 | color & 0xFFFFFF, false, m, buffers, Font.DisplayMode.SEE_THROUGH, 0, 0xF000F0);
        buffers.endBatch();
        RenderSystem.enableDepthTest();
        pose.popPose();
    }

    /** Tongues of chakra around each body, on the plane that faces you and just behind it. */
    private static void flames(Minecraft mc, List<EyePackets.Reading> bodies, Camera camera, PoseStack pose, float partial, float strength) {
        if (bodies.isEmpty()) {
            return;
        }
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = pose.last().pose();
        Vector3f left = camera.getLeftVector(), look = camera.getLookVector();
        float time = (mc.level.getGameTime() % 24000 + partial) / 20f;
        for (EyePackets.Reading r : bodies) {
            Entity e = mc.level.getEntity(r.entity());
            if (e == null || !e.isAlive() || e == camera.getEntity() && !camera.isDetached()) {
                continue;
            }
            Vec3 at = e.getPosition(partial).subtract(camera.getPosition());
            float w = e.getBbWidth() * 0.62f, h = e.getBbHeight();
            float bx = (float) at.x + look.x() * w, by = (float) at.y, bz = (float) at.z + look.z() * w; // behind the body
            float fade = strength * Mth.clamp(1.25f - e.distanceTo(mc.player) / (float) Insight.CHAKRA_RANGE, 0.25f, 1f);
            int core = mix(r.colour(), 0xFFFFFF, 0.45f);
            for (int i = 0; i < TONGUES; i++) {
                float f = i / (TONGUES - 1f) * 2 - 1; // across, -1 to 1
                float wave = Mth.sin(time * (5.1f + i % 3) + i * 2.3f + e.getId());
                float side = f * w * 1.95f;
                float root = h * (0.05f + 0.55f * (1 - Math.abs(f)) * (0.4f + 0.6f * ((i * 7 % 5) / 4f)));
                float tall = h * (0.92f + 0.26f * (1 - f * f) + 0.17f * wave);
                float sway = 0.10f * h * Mth.sin(time * 3.3f + i * 1.7f);
                float half = w * (0.42f + 0.07f * wave);
                tongue(b, m, left, bx, by, bz, side, root, tall, half, sway, r.colour(), 0.78f * fade);
                tongue(b, m, left, bx, by, bz, side, root, tall * 0.6f, half * 0.5f, sway * 0.6f, core, 0.55f * fade);
            }
        }
        BufferUploader.drawWithShader(b.end());
    }

    private static void tongue(BufferBuilder b, Matrix4f m, Vector3f left, float bx, float by, float bz, float side, float root, float tall, float half,
                               float sway, int colour, float alpha) {
        int n = 7;
        for (int i = 0; i < n; i++) {
            float f0 = i / (float) n, f1 = (i + 1f) / n;
            float w0 = half * width(f0), w1 = half * width(f1);
            float s0 = side + sway * f0 * f0, s1 = side + sway * f1 * f1;
            float y0 = root + tall * f0, y1 = root + tall * f1;
            float a0 = alpha * shine(f0), a1 = alpha * shine(f1);
            for (int d = -1; d <= 1; d += 2) { // two halves: bright in the middle, nothing at the edge
                point(b, m, left, bx, by, bz, s0, y0, colour, a0);
                point(b, m, left, bx, by, bz, s0 + d * w0, y0, colour, 0);
                point(b, m, left, bx, by, bz, s1 + d * w1, y1, colour, 0);
                point(b, m, left, bx, by, bz, s0, y0, colour, a0);
                point(b, m, left, bx, by, bz, s1 + d * w1, y1, colour, 0);
                point(b, m, left, bx, by, bz, s1, y1, colour, a1);
            }
        }
    }

    private static float width(float f) {
        return Mth.sin((float) Math.PI * (0.18f + 0.82f * f));
    }

    private static float shine(float f) {
        return Math.min(1f, f * 4f) * (1 - f * f);
    }

    private static void point(BufferBuilder b, Matrix4f m, Vector3f left, float bx, float by, float bz, float side, float y, int c, float alpha) {
        b.vertex(m, bx + left.x() * side, by + y, bz + left.z() * side)
                .color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, (int) (255 * Mth.clamp(alpha, 0f, 1f))).endVertex();
    }

    private static int mix(int a, int b, float t) {
        int r = (int) Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF), g = (int) Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF);
        return r << 16 | g << 8 | (int) Mth.lerp(t, a & 0xFF, b & 0xFF);
    }
}
