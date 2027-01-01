package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;

/**
 * The sage path on the body (players): <b>petrification</b> as stone creeping over the skin
 * ({@code textures/entity/sage/petrify_<1-3>.png}: hands and feet, then the limbs, then all but
 * the face; a statue is all stone, {@code petrify_4}), and in <b>Sage Mode</b> the pigment marks
 * around the eyes with sage eyes: painted into the face ({@link SharinganEyesLayer}), or for an account's own skin an overlay
 * ({@code textures/entity/sage/sage_eyes_round.png}). All drawn at the skin's 4× resolution by
 * {@code tools/skingen/gen_sage.py}.
 */
public class SageLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final RenderType EYES = RenderType.entityCutoutNoCull(Noirm.id("textures/entity/sage/sage_eyes_round.png"));
    private static final RenderType[] STONE = new RenderType[4];
    /** The irises glow a little (not full-bright: the marks are paint, not light). */
    private static final int EYE_LIGHT = 0xA000A0;

    static {
        for (int i = 0; i < STONE.length; i++) {
            STONE[i] = RenderType.entityTranslucent(Noirm.id("textures/entity/sage/petrify_" + (i + 1) + ".png"));
        }
    }

    public SageLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible()) {
            return;
        }
        int id = Likeness.marks(entity);
        M model = getParentModel();
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0f);
        if (ClientSage.sage(id) && (GoreClient.severed(id) & 1) == 0 && Faces.of(entity) == null) {
            model.head.render(poseStack, buffers.getBuffer(EYES), Math.max(light, EYE_LIGHT), OverlayTexture.NO_OVERLAY);
        }
        float stone = ClientSage.petrification(id);
        if (ClientSage.statue(id)) {
            model.renderToBuffer(poseStack, buffers.getBuffer(STONE[3]), light, overlay, 1f, 1f, 1f, 1f);
        } else if (stone > 0f) {
            // The stage reached fully, the next one fading in (like gore marks).
            float s = stone / 25f;
            int full = Math.min(3, (int) s);
            float next = s - full;
            if (full > 0) {
                model.renderToBuffer(poseStack, buffers.getBuffer(STONE[full - 1]), light, overlay, 1f, 1f, 1f, 1f);
            }
            if (full < 3 && next > 0.12f) {
                model.renderToBuffer(poseStack, buffers.getBuffer(STONE[full]), light, overlay, 1f, 1f, 1f, next);
            }
        }
    }
}
