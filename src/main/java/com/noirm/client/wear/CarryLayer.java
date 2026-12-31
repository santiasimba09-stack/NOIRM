package com.noirm.client.wear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.BendyModel;
import com.noirm.wear.WearSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;

/** Weapons hanging where they are carried: across the back, in a sheath on the hip. */
public class CarryLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final ResourceLocation KATANA_SHEATH = Noirm.id("item/3d/katana_sheath");

    public CarryLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float partialTick, float age,
                       float yaw, float pitch) {
        if (entity.isInvisible()) {
            return;
        }
        float step = Mth.cos(limbSwing * 0.6662f) * limbSwingAmount;
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0f);
        for (Map.Entry<WearSlot, ItemStack> e : WornBy.carried(entity).entrySet()) {
            stack.pushPose();
            if (getParentModel().young) {
                BendyModel.childBody(stack);
            }
            getParentModel().body.translateAndRotate(stack);
            BakedModel sheath = sheath(e.getValue());
            if (e.getKey() == WearSlot.BACK) {
                stack.translate(-3.9f / 16f, 0.2f / 16f, (sheath == null ? 3.9f : 3.4f) / 16f);
                stack.mulPose(Axis.ZP.rotationDegrees(151f + step * 1.5f));
            } else {
                float side = e.getKey() == WearSlot.LEFT_HIP ? 1f : -1f;
                stack.translate(side * 5.3f / 16f, 8.6f / 16f, -2.2f / 16f);
                stack.mulPose(Axis.XP.rotationDegrees(-118f + step * 7f));
                stack.mulPose(Axis.ZP.rotationDegrees(side * 5f));
                stack.mulPose(Axis.YP.rotationDegrees(-90f));
            }
            stack.mulPose(Axis.XP.rotationDegrees(180f));
            var items = Minecraft.getInstance().getItemRenderer();
            items.render(e.getValue(), ItemDisplayContext.NONE, false, stack, buffers, light, overlay, items.getModel(e.getValue(), entity.level(), entity, 0));
            if (sheath != null) {
                items.render(e.getValue(), ItemDisplayContext.NONE, false, stack, buffers, light, overlay, sheath);
            }
            stack.popPose();
        }
    }

    private static BakedModel sheath(ItemStack weapon) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(weapon.getItem());
        return id != null && id.getPath().equals("katana") ? Minecraft.getInstance().getModelManager().getModel(KATANA_SHEATH) : null;
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class SheathModels {
        private SheathModels() {}

        @SubscribeEvent
        public static void registerSheaths(ModelEvent.RegisterAdditional event) {
            event.register(KATANA_SHEATH);
        }
    }
}
