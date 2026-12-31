package com.noirm.client.wear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.weapon.NinjaWeapons;
import com.noirm.weapon.TripWire;
import com.noirm.weapon.WardrobeArms;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A strung wire with whatever hangs on it. Thin: whoever looks where they put their feet sees it. */
public class TripWireRenderer extends EntityRenderer<TripWire> {
    private final ItemRenderer items;

    public TripWireRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
    }

    @Override
    public boolean shouldRender(TripWire wire, Frustum frustum, double x, double y, double z) {
        return super.shouldRender(wire, frustum, x, y, z);
    }

    @Override
    public void render(TripWire wire, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Vec3 span = wire.span();
        WireLines.wire(pose, buffers, Vec3.ZERO, span, 0.01f, light);
        ItemStack hung = switch (wire.kind()) {
            case BELL -> new ItemStack(WardrobeArms.BELL_TRAP.get());
            case SPIKES -> new ItemStack(WardrobeArms.SPIKE_TRAP.get());
            case TAG -> new ItemStack(NinjaWeapons.EXPLOSIVE_TAG.get());
            default -> ItemStack.EMPTY;
        };
        if (!hung.isEmpty()) {
            pose.pushPose();
            pose.translate(span.x * 0.5, span.y * 0.5 - 0.16, span.z * 0.5);
            pose.mulPose(Axis.YP.rotationDegrees((float) (-Mth.atan2(span.z, span.x) * Mth.RAD_TO_DEG)));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin((wire.tickCount + partial) * 0.09f) * 5f));
            pose.scale(0.42f, 0.42f, 0.42f);
            items.renderStatic(hung, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buffers, wire.level(), wire.getId());
            pose.popPose();
        }
        super.render(wire, yaw, partial, pose, buffers, light);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureLocation(TripWire wire) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
