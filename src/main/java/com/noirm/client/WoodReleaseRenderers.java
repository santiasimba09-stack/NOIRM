package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.WoodClone;
import com.noirm.jutsu.WoodColossus;
import com.noirm.jutsu.WoodDragon;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * How Wood Release looks: the Wood Dragon and the Thousand-Arm Colossus are drawn in ink
 * ({@code client/ink/InkWood}) along the shapes the server works out, and wood clones wear bark
 * carved in their owner's likeness.
 */
public final class WoodReleaseRenderers {
    public static final ResourceLocation BARK = Noirm.id("textures/entity/wood_release/bark.png");
    public static final ResourceLocation CLONE = Noirm.id("textures/entity/wood_release/clone.png");

    private WoodReleaseRenderers() {}

    // ================================================================ Wood Dragon

    public static class DragonRenderer extends EntityRenderer<WoodDragon> {
        public DragonRenderer(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0f;
        }

        @Override
        public ResourceLocation getTextureLocation(WoodDragon dragon) {
            return BARK;
        }

        @Override
        public void render(WoodDragon dragon, float yaw, float partialTick, PoseStack stack, MultiBufferSource buffers, int packedLight) {
            float age = dragon.tickCount + partialTick;
            Entity found = dragon.targetId() >= 0 ? dragon.level().getEntity(dragon.targetId()) : null;
            List<Vec3> body;
            float scale = 1f;
            if (found instanceof LivingEntity target) {
                Vec3 feet = target.getPosition(partialTick);
                body = dragon.path(feet, target.getBbWidth(), target.getBbHeight(), age);
                scale = WoodDragon.scaleFor(target.getBbWidth());
            } else {
                body = dragon.path(null, 0, 0, age);
            }
            if (body.size() < 2) {
                return;
            }
            com.noirm.client.ink.InkWood.dragon(body, scale, age, dragon.getId() * 0.71f % 97);
        }
    }

    // ================================================================ Thousand-Arm Colossus

    public static class ColossusRenderer extends EntityRenderer<WoodColossus> {
        public ColossusRenderer(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0f;
        }

        @Override
        public ResourceLocation getTextureLocation(WoodColossus colossus) {
            return BARK;
        }

        @Override
        public boolean shouldRender(WoodColossus colossus, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
            return frustum.isVisible(colossus.getBoundingBoxForCulling());
        }

        @Override
        public void render(WoodColossus c, float yaw, float partialTick, PoseStack stack, MultiBufferSource buffers, int packedLight) {
            com.noirm.client.ink.InkWood.colossus(c, c.tickCount + partialTick);
        }
    }

    // ================================================================ Wood Clone

    /** A wood clone: bark carved with a face and seams, its owner's look laid faintly over the grain. */
    public static class CloneRenderer extends ShadowCloneRenderer {
        public CloneRenderer(EntityRendererProvider.Context context) {
            super(context);
            addLayer(new Likeness(this));
        }

        @Override
        public ResourceLocation getTextureLocation(SparringNinja ninja) {
            return CLONE;
        }

        /** The owner's own skin (what a shadow clone would wear). */
        ResourceLocation likeness(SparringNinja ninja) {
            return super.getTextureLocation(ninja);
        }
    }

    /** The owner's skin over the bark, tinted to wood and mostly see-through: their look in the grain. */
    static final class Likeness extends RenderLayer<SparringNinja, PlayerModel<SparringNinja>> {
        private final CloneRenderer renderer;

        Likeness(CloneRenderer renderer) {
            super((RenderLayerParent<SparringNinja, PlayerModel<SparringNinja>>) renderer);
            this.renderer = renderer;
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, SparringNinja ninja, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (!(ninja instanceof WoodClone) || ninja.isInvisible()) {
                return;
            }
            VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(renderer.likeness(ninja)));
            getParentModel().renderToBuffer(stack, out, light, LivingEntityRenderer.getOverlayCoords(ninja, 0f), 0.62f, 0.66f, 0.5f, 0.45f);
        }
    }
}
