package com.noirm.client.wear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.client.BendyModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * What lies on the skin of the clothes of somebody who is not a player (players have it painted into their own skin): the same body once
 * more in the clothes' picture. Bodies that are not laid out like a player's (an armour stand, a zombie) lend their pose to one that is.
 */
public class SkinLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private final PlayerModel<T> other;

    /** @param ours the renderer's own body has a player's layout */
    public SkinLayer(RenderLayerParent<T, M> parent, boolean ours) {
        super(parent);
        other = ours ? null : new PlayerModel<>(LayerDefinition.create(PlayerModel.createMesh(new CubeDeformation(0.05f), false), 64, 64).bakeRoot(), false);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float partialTick, float age,
                       float yaw, float pitch) {
        ResourceLocation texture = entity.isInvisible() || com.noirm.client.Likeness.look(entity) != null ? null /* (a copy of a player has them painted in already) */ : WearTextures.onSkin(WornBy.of(entity));
        if (texture == null) {
            return;
        }
        HumanoidModel<T> model = getParentModel();
        if (other != null) {
            model.copyPropertiesTo(other);
            other.setAllVisible(true);
            model = other;
        }
        model.renderToBuffer(stack, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light, LivingEntityRenderer.getOverlayCoords(entity, 0f), 1f, 1f, 1f, 1f);
    }
}
