package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.vfx.Chakra;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * What everyone can see of a dōjutsu on a face (docs/WAVE_MANGEKYO.md): the skin round the eyes darkening with strain,
 * veins, the tear, the red light of open eyes in the dark, and the whirl of a pattern as it opens. Textures from
 * {@code tools/eyegen/gen_eye_marks.py}. Drawn by {@code client/SharinganEyesLayer}, in the head's space.
 */
public final class EyeMarks {
    private static final RenderType MARKS = RenderType.entityTranslucent(Noirm.id("textures/entity/eye_marks.png"));
    private static final RenderType GLOW = RenderType.eyes(Noirm.id("textures/entity/eye_glow.png"));
    public static final RenderType TOMOE = RenderType.entityCutoutNoCull(Noirm.id("textures/entity/tomoe_discs.png"));
    /** One to three tomoe on red, then the same on white (a child of both clans). */
    public static final int TOMOE_CELLS = 6;
    private static final int SHADE = 0, VEINS = 1, TEAR = 2, HOLLOW = 3, BULGE = 4, CELLS = 5;
    /** From this strain the skin darkens; veins, the tear (the owner's 85). */
    private static final float DARKENS = 25f, VEINED = 55f, WEEPS = 85f;
    private static final float Z = -4.052f;
    /** How long a pattern whirls as it opens (ms). */
    private static final int WHIRL_MS = 950;

    /** What each body's eyes showed last, and since when (ms). */
    private record Shown(int look, long since) {}

    private static final Int2ObjectOpenHashMap<Shown> SHOWN = new Int2ObjectOpenHashMap<>();

    private EyeMarks() {}

    /** {@code entity}'s eyes show {@code look} now (0: closed). Returns how far their opening whirl has come, 1 = done. */
    public static float opening(LivingEntity entity, int look) {
        Shown before = SHOWN.get(entity.getId());
        long now = System.currentTimeMillis();
        if (before == null || before.look() != look) {
            if (SHOWN.size() > 512) {
                SHOWN.clear();
            }
            // someone who comes into view with their eyes open already isn't opening them now
            before = new Shown(look, before == null || look == 0 ? 0 : now);
            SHOWN.put(entity.getId(), before);
        }
        return Mth.clamp((now - before.since()) / (float) WHIRL_MS, 0f, 1f);
    }

    private static final it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap FOUGHT = new it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap();

    /**
     * Are {@code ninja}'s eyes at work? Nobody walks to the market with them open: they open when a fight begins and close
     * some seconds after it. A Mangekyō, a copy in the simulation and a figure in someone's mind always show theirs.
     */
    public static boolean awake(com.noirm.entity.SparringNinja ninja) {
        if (ninja.mangekyoLook() != 0 || ninja.isSimCopy()) {
            return true;
        }
        long now = System.currentTimeMillis();
        if (ninja.isFighting() || ninja.isAggressive() || ninja.hurtTime > 0) {
            if (FOUGHT.size() > 512) {
                FOUGHT.clear();
            }
            FOUGHT.put(ninja.getId(), now);
            return true;
        }
        return now - FOUGHT.get(ninja.getId()) < 6000;
    }

    /** Degrees the pattern is ahead by while it opens: fast, then settling. */
    public static float whirl(float opening) {
        float left = 1f - opening;
        return 1080f * left * left * left;
    }

    /** The skin round the eyes at {@code strain} (0–100). */
    public static void strain(PoseStack stack, MultiBufferSource buffers, float strain, int light) {
        if (strain < DARKENS) {
            return;
        }
        VertexConsumer out = buffers.getBuffer(MARKS);
        half(stack, out, SHADE, Mth.clamp((strain - DARKENS) / 45f, 0f, 1f), light);
        if (strain > 80f) {
            half(stack, out, HOLLOW, Mth.clamp((strain - 80f) / 20f, 0f, 1f) * 0.85f, light);
        }
        if (strain > VEINED) {
            half(stack, out, VEINS, Mth.clamp((strain - VEINED) / 25f, 0f, 1f) * 0.9f, light);
        }
        if (strain >= WEEPS) {
            half(stack, out, TEAR, 1f, light);
        }
    }

    /** An open Byakugan's veins, standing out as it opens and beating faintly with the heart. */
    public static void bulge(PoseStack stack, MultiBufferSource buffers, float opening, float time, int light) {
        float beat = 0.9f + 0.1f * Mth.sin(time * 0.32f);
        half(stack, buffers.getBuffer(MARKS), BULGE, Mth.clamp(opening * 2.2f - 0.25f, 0f, 1f) * beat, light);
    }

    /** One mark, on both halves of the face. */
    private static void half(PoseStack stack, VertexConsumer out, int cell, float alpha, int light) {
        Matrix4f pose = stack.last().pose();
        Matrix3f normal = stack.last().normal();
        float u0 = cell / (float) CELLS, u1 = (cell + 1) / (float) CELLS, z = (Z - cell * 0.002f) / 16f;
        for (int side = -1; side <= 1; side += 2) {
            float outer = side * 4f / 16f;
            int a = (int) (255 * alpha);
            float[][] at = {{outer, -0.5f, u0, 0}, {0, -0.5f, u1, 0}, {0, 0, u1, 1}, {outer, 0, u0, 1}};
            for (float[] p : at) {
                out.vertex(pose, p[0], p[1], z).color(255, 255, 255, a).uv(p[2], p[3]).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                        .normal(normal, 0, 0, -1).endVertex();
            }
        }
    }

    /** Open eyes shine where it's dark; {@code opening} flares them. */
    public static void glow(PoseStack stack, MultiBufferSource buffers, float x, float y, int color, int light, float opening) {
        glow(stack, buffers, x, y, color, light, opening, -1, 0.20f, 0f);
    }

    /** Light of their own even by day, {@code base} strong, {@code wide} further than other eyes shine. */
    public static void shine(PoseStack stack, MultiBufferSource buffers, float x, float y, int color, int light, float opening, boolean both, float base, float wide) {
        glow(stack, buffers, x, y, color, light, opening, both ? -1 : 1, base, wide);
    }

    private static void glow(PoseStack stack, MultiBufferSource buffers, float x, float y, int color, int light, float opening, int from, float base, float wide) {
        float sky = LightTexture.sky(light) / 15f, block = LightTexture.block(light) / 15f;
        var level = net.minecraft.client.Minecraft.getInstance().level;
        float day = level == null ? 1f : level.getSkyDarken(1f);
        float dark = 1f - Math.max(block, sky * day);
        float strength = Mth.clamp(base + 0.80f * dark + 0.9f * (1f - opening) * Math.min(1f, opening * 6f), 0f, 1f);
        float r = 1.15f + wide + (1.1f + wide) * dark + 1.6f * (1f - opening);
        Matrix4f pose = stack.last().pose();
        Matrix3f normal = stack.last().normal();
        if (Chakra.inWorld() && com.noirm.client.speed.Speed.shaderPack()) {
            for (int side = from; side <= 1; side += 2) {
                ChakraFeet.shine(pose, side * x / 16f, y / 16f, -4.35f / 16f, 1.3f * r / 16f, 0.9f * r / 16f, color, strength * 0.7f);
            }
            return;
        }
        VertexConsumer out = buffers.getBuffer(GLOW);
        int red = (int) ((color >> 16 & 0xFF) * strength), green = (int) ((color >> 8 & 0xFF) * strength), blue = (int) ((color & 0xFF) * strength);
        for (int side = from; side <= 1; side += 2) {
            float[][] at = {{-1.5f * r, -r, 0, 0}, {-1.5f * r, r, 0, 1}, {1.5f * r, r, 1, 1}, {1.5f * r, -r, 1, 0}};
            for (float[] p : at) {
                out.vertex(pose, (side * x + p[0]) / 16f, (y + p[1]) / 16f, -4.35f / 16f).color(red, green, blue, 255).uv(p[2], p[3])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(normal, 0, 0, -1).endVertex();
            }
        }
    }
}
