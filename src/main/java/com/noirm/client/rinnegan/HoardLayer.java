package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.client.BendyModel;
import com.noirm.client.vfx.Chakra;
import com.noirm.rinnegan.RinneHunger;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;

/** What the Hungry have eaten beyond their fill: rings of it round both forearms, from the wrist up, each in the colour it had. */
public final class HoardLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final int SIDES = 20;

    public HoardLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, T body, float limbSwing, float limbSwingAmount, float partial, float age, float netHeadYaw, float headPitch) {
        if (!body.isInvisible()) {
            draw(getParentModel(), stack, buffers, body, partial);
        }
    }

    /** On the arms of {@code model} as they stand now (also your own, seen by yourself). */
    public static void draw(HumanoidModel<?> model, PoseStack stack, MultiBufferSource buffers, LivingEntity body, float partial) {
        HungerView.Shown shown = HungerView.shown(body.getId());
        if (shown == null || shown.full(partial) <= 0.004f) {
            return;
        }
        float time = body.tickCount + partial, breaks = shown.breaks(partial);
        for (int side = 0; side < 2; side++) {
            ModelPart arm = side == 0 ? model.rightArm : model.leftArm;
            stack.pushPose();
            arm.translateAndRotate(stack);
            float wrist;
            if (model instanceof BendyModel<?> bendy) {
                (side == 0 ? bendy.rightForearm : bendy.leftForearm).translateAndRotate(stack);
                wrist = 4.7f;
            } else {
                wrist = 9.2f;
                stack.translate((side == 0 ? -1f : 1f) / 16f, 0, 0);
            }
            rings(stack, buffers, shown, partial, wrist, time, side, breaks);
            stack.popPose();
        }
    }

    private static void rings(PoseStack stack, MultiBufferSource buffers, HungerView.Shown shown, float partial, float wrist, float time, int side, float breaks) {
        int[] colors = shown.hoard.rings();
        float full = shown.full(partial) * RinneHunger.RINGS, worse = breaks > 0 ? 1f - Math.min(1f, breaks / RinneHunger.BREAKS) : 0f;
        for (int pass = 0; pass < 2; pass++) { // the bands themselves, then their light
            VertexConsumer out = buffers.getBuffer(pass == 0 ? RenderType.debugQuads() : RenderType.lightning());
            for (int i = 0; i < RinneHunger.RINGS && i < colors.length; i++) {
                float there = Mth.clamp(full - i, 0f, 1f);
                if (there <= 0f) {
                    continue;
                }
                int color = colors[i] == 0 ? com.noirm.rinnegan.RinnePath.PRETA.color() : colors[i];
                float shake = breaks > 0 ? (0.15f + 0.5f * worse) * Mth.sin(time * (2.9f + i) + i * 7 + side) : 0f;
                float y = (wrist - i * 1.02f + 0.10f * Mth.sin(time * 0.11f + i * 1.7f + side)) / 16f, r = (3.02f + 0.10f * Mth.sin(time * 0.16f + i) + shake + 1.6f * (1 - there)) / 16f;
                float turn = time * (i % 2 == 0 ? 0.05f : -0.065f) * (breaks > 0 ? 3f : 1f), tilt = 0.06f * Mth.sin(time * 0.07f + i * 2.1f);
                if (pass == 0) {
                    band(out, stack.last().pose(), y, r, 0.27f / 16f, turn, tilt, Chakra.lerp(color, 0xFFFFFF, 0.35f + 0.5f * worse), there, there, worse, i);
                } else {
                    band(out, stack.last().pose(), y, r + 0.1f / 16f, 0.9f / 16f, turn, tilt, color, 0f, 0.55f * there, worse, i);
                }
            }
        }
    }

    /** One ring like a cuff: brightest along its middle; it cracks open where it gives. */
    private static void band(VertexConsumer out, Matrix4f m, float y, float r, float half, float turn, float tilt, int color, float edge, float middle, float worse, int seed) {
        for (int i = 0; i < SIDES; i++) {
            if (worse > 0f && Mth.frac(Mth.sin((i / 2 + 1) * 12.9898f + seed * 78.233f) * 43758.547f) < worse * 0.55f) {
                continue;
            }
            float a0 = turn + i * Mth.TWO_PI / SIDES, a1 = turn + (i + 1) * Mth.TWO_PI / SIDES;
            for (int part = 0; part < 2; part++) {
                float y0 = part == 0 ? -half : 0, y1 = part == 0 ? 0 : half, e0 = part == 0 ? edge : middle, e1 = part == 0 ? middle : edge;
                for (int face = 0; face < 2; face++) {
                    float b0 = face == 0 ? a0 : a1, b1 = face == 0 ? a1 : a0;
                    put(out, m, b0, r, y + y0 + tilt * r * Mth.cos(b0 - turn), color, e0);
                    put(out, m, b1, r, y + y0 + tilt * r * Mth.cos(b1 - turn), color, e0);
                    put(out, m, b1, r, y + y1 + tilt * r * Mth.cos(b1 - turn), color, e1);
                    put(out, m, b0, r, y + y1 + tilt * r * Mth.cos(b0 - turn), color, e1);
                }
            }
        }
    }

    private static void put(VertexConsumer out, Matrix4f m, float a, float r, float y, int color, float alpha) {
        out.vertex(m, Mth.cos(a) * r, y, Mth.sin(a) * r).color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (255 * Mth.clamp(alpha, 0f, 1f))).endVertex();
    }
}
