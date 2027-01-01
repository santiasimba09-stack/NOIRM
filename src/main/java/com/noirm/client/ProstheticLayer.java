package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.prosthetic.ProstheticData.Side;
import com.noirm.prosthetic.Prosthetics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Prosthetic arms over the skin (docs/WAVE_GENETICS.md G2 part 2): {@code textures/entity/prosthetic/<kind>_<side>.png}
 * from {@code tools/skingen/gen_prosthetics.py}, darker while the arm is broken. A lost arm with nothing fitted isn't
 * drawn at all (BendyModel's severed mask, {@link ClientCells#stumps}).
 */
public class ProstheticLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final String[] KINDS = {"veteran", "combat", "scientific"};
    private static final RenderType[][] ARM = new RenderType[3][2];

    static {
        for (int k = 0; k < KINDS.length; k++) {
            for (Side side : Side.values()) {
                ARM[k][side.ordinal()] = RenderType.entityCutoutNoCull(
                        Noirm.id("textures/entity/prosthetic/" + KINDS[k] + "_" + side.key() + ".png"));
            }
        }
    }

    public ProstheticLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        int arms = ClientCells.arms(Likeness.marks(entity));
        if (arms == 0 || entity.isInvisible()) {
            return;
        }
        M model = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0f);
        for (Side side : Side.values()) {
            int kind = Prosthetics.kindCode(arms, side);
            if (kind == 0) {
                continue;
            }
            float shade = Prosthetics.brokenIn(arms, side) ? 0.45f : 1f;
            model.renderToBuffer(poseStack, buffers.getBuffer(ARM[kind - 1][side.ordinal()]), light, overlay, shade, shade, shade, 1f);
        }
    }
}
