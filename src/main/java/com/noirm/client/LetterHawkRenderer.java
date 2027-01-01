package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.eyes.CrowModel;
import com.noirm.client.model.BakedBbModel;
import com.noirm.client.model.BbModels;
import com.noirm.living.news.LetterHawk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The messenger hawk (models/bb/hawk.bbmodel, tools/models/gen_hawk.py): gliding, beating its wings, or standing on its letter. */
public final class LetterHawkRenderer extends EntityRenderer<LetterHawk> {
    private static final ResourceLocation MODEL = Noirm.id("hawk"), TEXTURE = Noirm.id("textures/entity/hawk/hawk.png");
    private static final float SIZE = 1.3f;

    public LetterHawkRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.45f;
    }

    @Override
    public void render(LetterHawk hawk, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        BakedBbModel model = BbModels.get(MODEL);
        if (model == null) {
            return;
        }
        float time = hawk.tickCount + partial, caw = (time - hawk.cryAt) / 22f;
        caw = caw >= 0 && caw < 1 ? Mth.sin(caw * Mth.PI) : 0;
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(180f - Mth.rotLerp(partial, hawk.yBodyRotO, hawk.yBodyRot)));
        if (hawk.isAirborne()) {
            Vec3 v = hawk.position().subtract(hawk.xOld, hawk.yOld, hawk.zOld);
            float speed = (float) v.length(), climb = (float) Mth.clamp(v.y / Math.max(0.1, speed), -0.7, 0.9), near = Mth.clamp(1 - speed / 0.45f, 0, 1);
            stack.mulPose(Axis.XP.rotation(climb * 0.7f + near * 0.55f)); // it stands up on its wings to land
            stack.mulPose(Axis.ZP.rotationDegrees(Mth.clamp(Mth.wrapDegrees(hawk.yBodyRot - hawk.yBodyRotO) * 4f, -42, 42)));
            stack.scale(SIZE, SIZE, SIZE);
            // some beats, then a long glide; hard work when it climbs or lands
            float rhythm = Mth.clamp(1.6f * Mth.sin(time * 0.07f + hawk.getId()) + 0.4f, 0, 1), glide = Math.min(rhythm, 1 - Mth.clamp(Math.max(climb * 3, near * 1.6f), 0, 1)) * 0.96f;
            CrowModel.inTheAir(model, time * 0.62f, glide);
            model.part("jaw").xRot = 0.5f * caw;
            for (String leg : new String[] {"leg_l", "leg_r"}) {
                model.part(leg).xRot = hawk.carries() ? Mth.lerp(near, 0.5f, -0.5f) : 1.2f; // the letter hangs under it; feet first when it lands
            }
        } else {
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            float step = time / 31f + hawk.getId() * 0.37f;
            int at = Mth.floor(step);
            float k = Mth.clamp((step - at) * 8f, 0f, 1f), look = Mth.lerp(k, glance(at - 1), glance(at)), tilt = Mth.lerp(k, glance(at * 3 + 7), glance(at * 3 + 10)) * 0.5f;
            if (hawk.carries()) {
                stack.translate(0, 0.075f * SIZE, 0);
            }
            stack.scale(SIZE, SIZE, SIZE);
            stand(model, eye.distanceToSqr(hawk.position()) < 36 ? look * 0.45f : look, tilt, caw, time);
        }
        model.part("letter").visible = hawk.carries();
        model.render(stack, buffers.getBuffer(RenderType.entityCutout(TEXTURE)), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        stack.popPose();
        super.render(hawk, yaw, partial, stack, buffers, light);
    }

    /** Upright, as hawks stand: breast out, wings shut along the back, the tail down. */
    private static void stand(BakedBbModel model, float look, float tilt, float caw, float time) {
        model.resetPose();
        float breath = Mth.sin(time * 0.1f) * 0.02f, up = 0.85f - 0.35f * caw;
        model.part("body").xRot = up;
        model.part("body").y = 3.9f;
        model.part("neck").xRot = -up * 0.45f;
        model.part("head").xRot = -up * 0.45f + 0.35f * caw;
        model.part("head").yRot = look;
        model.part("head").zRot = tilt;
        model.part("jaw").xRot = 0.55f * caw;
        model.part("tail").xRot = -0.15f + breath;
        for (int s = -1; s <= 1; s += 2) {
            BakedBbModel.Part wing = model.part(s > 0 ? "wing_l" : "wing_r"), tip = model.part(s > 0 ? "tip_l" : "tip_r");
            wing.x += s * 1.5f;
            wing.y -= 2.5f;
            wing.yRot = -s * 1.5f;
            wing.zRot = -s * (1.2f + breath); // shut: the flat of the wing lies on its side
            wing.scaleZ = 0.72f;
            wing.scaleX = 0.8f;
            tip.yRot = -s * 0.1f;
            tip.scaleX = 0.62f;
            model.part(s > 0 ? "leg_l" : "leg_r").xRot = -up;
        }
    }

    private static float glance(int n) {
        return (Mth.frac(Mth.sin(n * 12.9898f) * 43758.547f) - 0.5f) * 1.5f;
    }

    @Override
    public ResourceLocation getTextureLocation(LetterHawk hawk) {
        return TEXTURE;
    }
}
