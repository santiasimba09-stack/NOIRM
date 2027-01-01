package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.client.model.BakedBbModel;
import com.noirm.client.model.BbModels;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * The one crow (models/bb/crow.bbmodel): what a body bursts into, what circles it, and the crow that carries an eye. The
 * stack stands at its feet, facing -z.
 */
public final class CrowModel {
    private static final ResourceLocation MODEL = Noirm.id("crow"), EYES = Noirm.id("textures/entity/crow/crow_eye.png"), ONE_EYE = Noirm.id("textures/entity/crow/crow_one_eye.png");
    /** Which of its eyes burn red. */
    static final int BOTH = 2, ONE = 1;

    private CrowModel() {}

    /** In the air: {@code beat} turns the wings' stroke, {@code glide} (0-1) holds them out still. False if the model is missing. */
    public static boolean fly(PoseStack stack, MultiBufferSource buffers, int light, float beat, float glide, boolean red) {
        return fly(stack, buffers, light, beat, glide, red ? BOTH : 0);
    }

    static boolean fly(PoseStack stack, MultiBufferSource buffers, int light, float beat, float glide, int red) {
        BakedBbModel model = BbModels.get(MODEL);
        if (model == null) {
            return false;
        }
        inTheAir(model, beat, glide);
        draw(stack, buffers, light, model, red);
        return true;
    }

    /** The pose alone, for any bird on this skeleton (the messenger hawk too). */
    public static void inTheAir(BakedBbModel model, float beat, float glide) {
        model.resetPose();
        float stroke = Mth.sin(beat) * (1f - glide), late = Mth.sin(beat - 0.9f) * (1f - glide);
        for (int s = -1; s <= 1; s += 2) {
            BakedBbModel.Part wing = model.part(s > 0 ? "wing_l" : "wing_r"), tip = model.part(s > 0 ? "tip_l" : "tip_r"), leg = model.part(s > 0 ? "leg_l" : "leg_r");
            wing.zRot = s * (0.18f * glide + stroke * 0.85f);
            wing.yRot = s * (0.12f + 0.12f * late);
            tip.zRot = s * (0.10f * glide + late * 0.7f);
            tip.yRot = s * (0.10f - 0.28f * Math.max(0f, late)); // the hand folds back on the way up
            leg.xRot = 1.25f;
        }
        model.part("body").y = -stroke * 0.7f;
        model.part("neck").xRot = 0.55f;
        model.part("head").xRot = -0.35f;
        model.part("tail").xRot = -0.08f + 0.1f * late;
    }

    /** On the ground, wings folded: {@code look} and {@code tilt} turn its head (radians), {@code caw} (0-1) opens the beak, {@code hop} its step. */
    public static boolean perch(PoseStack stack, MultiBufferSource buffers, int light, float look, float tilt, float caw, float hop, float time, int red) {
        BakedBbModel model = BbModels.get(MODEL);
        if (model == null) {
            return false;
        }
        onItsFeet(model, look, tilt, caw, hop, time);
        draw(stack, buffers, light, model, red);
        return true;
    }

    public static void onItsFeet(BakedBbModel model, float look, float tilt, float caw, float hop, float time) {
        model.resetPose();
        float breath = Mth.sin(time * 0.12f) * 0.03f;
        model.part("body").xRot = -0.42f - 0.25f * caw;
        model.part("neck").xRot = 0.2f + 0.3f * caw;
        model.part("head").yRot = look;
        model.part("head").zRot = tilt;
        model.part("head").xRot = 0.25f - 0.3f * caw;
        model.part("jaw").xRot = 0.5f * caw;
        model.part("tail").xRot = 0.1f + breath;
        for (int s = -1; s <= 1; s += 2) { // folded along the back: the arm turns back, the hand lies under it
            BakedBbModel.Part wing = model.part(s > 0 ? "wing_l" : "wing_r"), tip = model.part(s > 0 ? "tip_l" : "tip_r"), leg = model.part(s > 0 ? "leg_l" : "leg_r");
            wing.yRot = -s * 1.32f;
            wing.zRot = -s * (0.30f + breath);
            wing.scaleX = 0.8f;
            tip.yRot = -s * 0.12f;
            tip.scaleX = 0.7f;
            leg.xRot = 0.42f + s * hop * 0.6f;
        }
    }

    private static void draw(PoseStack stack, MultiBufferSource buffers, int light, BakedBbModel model, int red) {
        model.render(stack, buffers.getBuffer(RenderType.entityCutoutNoCull(model.texture)), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        if (red > 0) {
            model.render(stack, buffers.getBuffer(RenderType.eyes(red == ONE ? ONE_EYE : EYES)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        }
    }
}
