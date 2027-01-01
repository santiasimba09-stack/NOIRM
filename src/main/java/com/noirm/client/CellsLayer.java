package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.dna.HashiramaCells;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Hashirama cells on the body (docs/WAVE_DNA.md): wood grain creeping over the skin as the cells take over
 * ({@code textures/entity/dna/wood_grain_<1-4>.png}: the right arm, then the chest and side, then everything but
 * the face, then all of it), drawn by {@code tools/skingen/gen_cells.py}. The stage reached is drawn fully, the next
 * fades in, like the sage path's stone skin.
 */
public class CellsLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final RenderType[] GRAIN = new RenderType[4];
    /** The grain starts to show below the first stage, faintly. */
    private static final float FIRST = 12f;

    static {
        for (int i = 0; i < GRAIN.length; i++) {
            GRAIN[i] = RenderType.entityTranslucent(Noirm.id("textures/entity/dna/wood_grain_" + (i + 1) + ".png"));
        }
    }

    public CellsLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        float takeover = ClientCells.takeover(Likeness.marks(entity));
        if (takeover < FIRST || entity.isInvisible()) {
            return;
        }
        M model = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0f);
        // Stages at 25, 50, 75, 100 (HashiramaCells.STAGE_*): each fully drawn once reached, the next fading in.
        float s = takeover / HashiramaCells.STAGE_GRAIN;
        int full = Math.min(4, (int) s);
        float next = s - full;
        if (full > 0) {
            model.renderToBuffer(poseStack, buffers.getBuffer(GRAIN[full - 1]), light, overlay, 1f, 1f, 1f, 1f);
        }
        if (full < 4 && next > 0.1f) {
            model.renderToBuffer(poseStack, buffers.getBuffer(GRAIN[full]), light, overlay, 1f, 1f, 1f, next);
        }
    }
}
