package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.entity.EyeCrow;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The crow that carries an eye: folded on its perch, looking about, or flying from one to the next; one red eye. */
public final class EyeCrowRenderer extends EntityRenderer<EyeCrow> {
    private static final ResourceLocation TEXTURE = Noirm.id("textures/entity/crow/crow.png");
    private static final float SIZE = 0.78f;

    public EyeCrowRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.22f;
    }

    @Override
    public void render(EyeCrow crow, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        float time = crow.tickCount + partial;
        stack.pushPose();
        float turn = Mth.rotLerp(partial, crow.yBodyRotO, crow.yBodyRot);
        stack.mulPose(Axis.YP.rotationDegrees(180f - turn));
        int eyes = crow.eyeRests() ? 0 : CrowModel.ONE;
        if (crow.isAirborne()) {
            Vec3 v = crow.position().subtract(crow.xOld, crow.yOld, crow.zOld);
            float climb = (float) Mth.clamp(v.y / Math.max(0.1, v.length()), -0.7, 0.7);
            stack.mulPose(Axis.XP.rotation(climb * 0.8f));
            stack.mulPose(Axis.ZP.rotationDegrees(Mth.clamp(Mth.wrapDegrees(crow.yBodyRot - crow.yBodyRotO) * 2.2f, -35, 35)));
            stack.scale(SIZE, SIZE, SIZE);
            CrowModel.fly(stack, buffers, light, time * (climb > 0.1f ? 1.25f : 0.9f), climb < -0.15f ? 0.85f : 0.1f, eyes);
        } else {
            stack.scale(SIZE, SIZE, SIZE);
            // a bird's head doesn't sweep: it is here, and then it is there
            float step = time / 23f + crow.getId() * 0.37f;
            int at = Mth.floor(step);
            float k = Mth.clamp((step - at) * 6f, 0f, 1f), look = Mth.lerp(k, glance(at - 1), glance(at)), tilt = Mth.lerp(k, glance(at * 3 + 7) * 0.45f, glance(at * 3 + 10) * 0.45f);
            float caw = (time - crow.cawAt) / 14f;
            CrowModel.perch(stack, buffers, light, look, tilt, caw >= 0 && caw < 1 ? Mth.sin(caw * Mth.PI) * (0.7f + 0.3f * Mth.sin(caw * 20)) : 0f, 0f, time, eyes);
        }
        stack.popPose();
        super.render(crow, yaw, partial, stack, buffers, light);
    }

    private static float glance(int n) {
        float r = Mth.frac(Mth.sin(n * 12.9898f) * 43758.547f);
        return (r - 0.5f) * 1.7f;
    }

    @Override
    public ResourceLocation getTextureLocation(EyeCrow crow) {
        return TEXTURE;
    }
}
