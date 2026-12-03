package com.noirm.client.toad;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.model.BakedBbModel;
import com.noirm.client.model.BbModels;
import com.noirm.summon.Toad;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The toads of Myōboku (docs/entities/toad.md): our Blockbench model, brought to life by {@link ToadMotion}. */
public final class ToadRenderer extends EntityRenderer<Toad> {
    public static final ResourceLocation MODEL = Noirm.id("toad");
    public static final ResourceLocation TEXTURE = Noirm.id("textures/entity/toad/toad.png");

    public ToadRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.5f;
    }

    @Override
    public ResourceLocation getTextureLocation(Toad toad) {
        return TEXTURE;
    }

    @Override
    public void render(Toad toad, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        BakedBbModel model = BbModels.get(MODEL);
        if (model != null) {
            float scale = toad.scale();
            shadowRadius = 0.45f * scale;
            stack.pushPose();
            stack.mulPose(Axis.YP.rotationDegrees(180f - Mth.rotLerp(partial, toad.yBodyRotO, toad.yBodyRot)));
            stack.scale(scale, scale, scale);
            model.resetPose();
            model.render(stack, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light,
                    LivingEntityRenderer.getOverlayCoords(toad, 0f), 1f, 1f, 1f, 1f);
            stack.popPose();
        }
        super.render(toad, yaw, partial, stack, buffers, light);
    }
}
