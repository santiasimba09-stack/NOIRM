package com.noirm.client;

import com.noirm.entity.NinjaLook;
import com.noirm.entity.VillageMerchant;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws a village merchant with the player model and a villager's look built by
 * {@link NinjaSkins}, with its 3D hair ({@link HairLayer}) and living face ({@link SharinganEyesLayer}). Each merchant
 * always has the same look, picked from their UUID.
 */
public class VillageMerchantRenderer extends HumanoidMobRenderer<VillageMerchant, PlayerModel<VillageMerchant>> {
    public VillageMerchantRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        addLayer(new GoreMarksLayer<>(this)); // bruises, dirt, soot and cuts
        addLayer(new SharinganEyesLayer<>(this));
        addLayer(new com.noirm.client.wear.SkinLayer<>(this, true)); // their clothes (docs/WAVE_WARDROBE.md)
        addLayer(new com.noirm.client.wear.WearLayer<>(this));
        addLayer(new DrapeLayer<>(this));
        addLayer(new HairLayer<>(this));
        addLayer(new com.noirm.client.eyes.HyugaLayer<>(this)); // chakra lines for an open Byakugan
    }

    @Override
    public void render(VillageMerchant merchant, float yaw, float part, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.MultiBufferSource out, int light) {
        model.crouching = merchant.isCrouching(); // a bow (wear/Uniforms)
        super.render(merchant, yaw, part, pose, out, light);
    }

    /** The merchant's look key (the same for the same merchant, every time). */
    static String lookKey(VillageMerchant merchant) {
        return NinjaLook.key("villager", merchant.getUUID().getLeastSignificantBits() & 0xFFFF_FFFF_FFFFL);
    }

    @Override
    public ResourceLocation getTextureLocation(VillageMerchant merchant) {
        return NinjaSkins.texture(lookKey(merchant));
    }
}
