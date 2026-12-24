package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.vfx.Chakra;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneSouls;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/** The soul lamps ({@link RinneSouls}): small lanterns that hang in the air behind somebody's shoulders and swing after them. In each one burns somebody, and looks out. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class LampView {
    private static final int WOOD = 0x241A22, EDGE = 0x4A3A48, PAPER = 0xCFE4F6;

    /** Half the width of the flame's slabs, from below. */
    private static final float[] LICKS = {0.062f, 0.078f, 0.071f, 0.050f, 0.030f};
    private static final float SIZE = 0.62f;

    private static final class Hung {
        int count;
        final Vec3[] at = new Vec3[RinneSouls.MOST], before = new Vec3[RinneSouls.MOST], goes = new Vec3[RinneSouls.MOST];
        /** How far each has come out, 0-1: a new one unfolds, one that is let go folds up. */
        final float[] there = new float[RinneSouls.MOST];
    }

    private static final Map<Integer, Hung> HUNG = new HashMap<>();

    private LampView() {}

    public static void lamps(RinnePackets.Lamps lamps) {
        HUNG.computeIfAbsent(lamps.body(), id -> new Hung()).count = Mth.clamp(lamps.count(), 0, RinneSouls.MOST);
    }

    /** Its place beside {@code body}, at rest. */
    private static Vec3 place(LivingEntity body, int i, float time) {
        float yaw = (body.yBodyRot + 180 + (i == 0 ? 42 : i == 1 ? -42 : 0)) * Mth.DEG_TO_RAD, tall = body.getBbHeight() / 1.8f, far = (i == 2 ? 0.72f : 0.95f) * tall;
        return body.position().add(-Mth.sin(yaw) * far, (i == 2 ? 2.35f : 1.75f) * tall + 0.07f * Mth.sin(time * 0.09f + i * 2.1f), Mth.cos(yaw) * far);
    }

    @SubscribeEvent
    public static void lampsSwing(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || HUNG.isEmpty() || mc.isPaused()) {
            return;
        }
        if (mc.level == null) {
            HUNG.clear();
            return;
        }
        HUNG.entrySet().removeIf(one -> {
            Hung hung = one.getValue();
            if (!(mc.level.getEntity(one.getKey()) instanceof LivingEntity body)) {
                return true;
            }
            float all = 0;
            for (int i = 0; i < RinneSouls.MOST; i++) {
                Vec3 to = place(body, i, body.tickCount);
                if (hung.at[i] == null || hung.at[i].distanceToSqr(to) > 100) {
                    hung.at[i] = to;
                    hung.goes[i] = Vec3.ZERO;
                }
                hung.before[i] = hung.at[i];
                hung.goes[i] = hung.goes[i].scale(0.72).add(to.subtract(hung.at[i]).scale(0.10)); // on a string that isn't there
                hung.at[i] = hung.at[i].add(hung.goes[i]);
                hung.there[i] = Mth.clamp(hung.there[i] + (i < hung.count ? 0.07f : -0.09f), 0f, 1f);
                all += hung.there[i];
            }
            return all <= 0 && hung.count == 0;
        });
    }

    @SubscribeEvent
    public static void lampsInWorld(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || HUNG.isEmpty() || mc.level == null) {
            return;
        }
        float partial = event.getPartialTick(), time = mc.level.getGameTime() + partial;
        WorldDraw.draw(event, (stack, buffers) -> HUNG.forEach((id, hung) -> {
            if (!(mc.level.getEntity(id) instanceof LivingEntity body) || body.isInvisible()) {
                return;
            }
            for (int i = 0; i < RinneSouls.MOST; i++) {
                float there = hung.there[i];
                if (there > 0.01f && hung.at[i] != null) {
                    Vec3 at = hung.before[i].lerp(hung.at[i], partial), lean = hung.goes[i];
                    stack.pushPose();
                    stack.translate(at.x, at.y, at.z);
                    stack.mulPose(Axis.ZP.rotation((float) Mth.clamp(lean.x * 1.6, -0.6, 0.6)));
                    stack.mulPose(Axis.XP.rotation((float) Mth.clamp(-lean.z * 1.6, -0.6, 0.6)));
                    stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, body.yBodyRotO, body.yBodyRot) + 180 + 12 * Mth.sin(time * 0.05f + i)));
                    float s = SIZE * there * there * (3 - 2 * there);
                    stack.scale(s, s, s);
                    lantern(stack, buffers, time, i);
                    stack.popPose();
                }
            }
        }));
    }

    /** One lantern, its middle at the stack's place, about a third of a block high. */
    private static void lantern(PoseStack stack, MultiBufferSource.BufferSource buffers, float time, int i) {
        Matrix4f m = stack.last().pose();
        float w = 0.115f, h = 0.15f, flicker = 0.5f + 0.5f * Mth.sin(time * 0.31f + i * 2f) * Mth.sin(time * 0.17f + i);
        VertexConsumer solid = buffers.getBuffer(RenderType.debugQuads());
        box(solid, m, -w - 0.02f, -h - 0.035f, -w - 0.02f, w + 0.02f, -h, w + 0.02f, WOOD, EDGE);
        box(solid, m, -w - 0.045f, h, -w - 0.045f, w + 0.045f, h + 0.03f, w + 0.045f, WOOD, EDGE);
        box(solid, m, -w * 0.62f, h + 0.03f, -w * 0.62f, w * 0.62f, h + 0.065f, w * 0.62f, WOOD, EDGE);
        box(solid, m, -0.016f, h + 0.065f, -0.016f, 0.016f, h + 0.12f, 0.016f, EDGE, EDGE);
        for (int k = 0; k < 4; k++) {
            float x = k % 2 == 0 ? -w : w, z = k < 2 ? -w : w;
            box(solid, m, x - 0.014f, -h, z - 0.014f, x + 0.014f, h, z + 0.014f, WOOD, EDGE);
        }
        // the one inside: a small flame with two eyes, that looks at whoever looks at it
        float scale = m.getScale(new org.joml.Vector3f()).x;
        stack.pushPose();
        stack.mulPoseMatrix(new Matrix4f(m).invert().mul(facing(m, scale)));
        Matrix4f face = stack.last().pose();
        int soul = RinnePath.HUMAN.color();
        LittleMoonRenderer.ring(buffers.getBuffer(RenderType.lightning()), new Matrix4f(face).translate(0, 0, -0.16f), 0f, 0.40f + 0.04f * flicker, soul, 0.34f, soul, 0f);
        VertexConsumer body = buffers.getBuffer(RenderType.debugQuads());
        for (int k = 0; k < LICKS.length; k++) { // five slabs, the upper ones dance
            float up = k / (LICKS.length - 1f), half = LICKS[k] * (0.92f + 0.12f * flicker), y = -0.125f + k * 0.045f + 0.012f * up * flicker;
            float sway = 0.026f * up * up * Mth.sin(time * 0.33f + k * 0.8f + i * 2);
            int color = Chakra.lerp(Chakra.lerp(soul, 0xFFFFFF, 0.62f), Chakra.lerp(soul, 0x2A4BD0, 0.25f), up);
            slab(body, face, sway - half, y, sway + half, y + 0.046f, half * 0.8f, color, Chakra.lerp(color, 0xFFFFFF, 0.35f));
        }
        boolean blinks = Mth.frac(time / 74f + i * 0.37f) < 0.05f;
        VertexConsumer dark = buffers.getBuffer(RenderType.debugQuads());
        for (int k = -1; k <= 1; k += 2) {
            quad(dark, face, k * 0.034f - 0.012f, blinks ? -0.050f : -0.064f, k * 0.034f + 0.012f, blinks ? -0.042f : -0.018f, 0.082f, 0x101828, 1f);
        }
        stack.popPose();
        // thin paper on four sides
        VertexConsumer paper = buffers.getBuffer(RenderType.lightning());
        for (int k = 0; k < 4; k++) {
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(90 * k));
            quad(paper, stack.last().pose(), -w, -h, w, h, w - 0.004f, PAPER, 0.10f + 0.05f * flicker);
            stack.popPose();
        }
    }

    /** {@code m}'s place, turned to the camera. */
    private static Matrix4f facing(Matrix4f m, float scale) {
        org.joml.Vector3f at = m.transformPosition(new org.joml.Vector3f());
        // (the view's own turn is already in m; without it the axes are the screen's)
        return new Matrix4f().translate(at.x, at.y, at.z).scale(scale);
    }

    private static void slab(VertexConsumer out, Matrix4f m, float x0, float y0, float x1, float y1, float deep, int color, int top) {
        box(out, m, x0, y0, -deep, x1, y1, deep, color, top);
    }

    private static void quad(VertexConsumer out, Matrix4f m, float x0, float y0, float x1, float y1, float z, int color, float alpha) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255, a = (int) (alpha * 255);
        out.vertex(m, x0, y0, z).color(r, g, b, a).endVertex();
        out.vertex(m, x1, y0, z).color(r, g, b, a).endVertex();
        out.vertex(m, x1, y1, z).color(r, g, b, a).endVertex();
        out.vertex(m, x0, y1, z).color(r, g, b, a).endVertex();
    }

    private static void box(VertexConsumer out, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int dark, int lit) {
        float[][] c = {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
        int[][] f = {{0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7}, {1, 5, 6, 2}, {3, 2, 6, 7}, {4, 5, 1, 0}};
        for (int i = 0; i < 6; i++) {
            int color = i == 4 ? lit : i == 5 ? Chakra.lerp(dark, 0, 0.4f) : i < 2 ? dark : Chakra.lerp(dark, lit, 0.4f);
            for (int k : f[i]) {
                out.vertex(m, c[k][0], c[k][1], c[k][2]).color(color >> 16 & 255, color >> 8 & 255, color & 255, 255).endVertex();
            }
        }
    }
}
