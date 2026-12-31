package com.noirm.client.wear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.BendyModel;
import com.noirm.wear.Carry;
import com.noirm.wear.WearSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.stream.Stream;

/** Weapons hanging where they are carried: across the back, in a sheath on the hip. */
public class CarryLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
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
        WornBy.carried(entity).forEach((slot, weapon) -> hang(stack, buffers, light, overlay, entity, slot, weapon, true, step));
        ItemStack main = Drawing.shown(entity, entity.getMainHandItem()), off = Drawing.sealing(entity) ? ItemStack.EMPTY : entity.getOffhandItem();
        for (Map.Entry<WearSlot, ItemStack> e : WornBy.hung(entity).entrySet()) { // one that is in a hand has only its sheath here
            boolean there = true;
            if (e.getValue().getItem() == entity.getMainHandItem().getItem() && swingsSheath(entity) && sheathInHand(stack, buffers, light, overlay, entity, e.getValue())) {
                main = ItemStack.EMPTY;
                continue;
            }
            if (ItemStack.isSameItem(e.getValue(), main)) {
                there = false;
                main = ItemStack.EMPTY;
            } else if (ItemStack.isSameItem(e.getValue(), off)) {
                there = false;
                off = ItemStack.EMPTY;
            }
            hang(stack, buffers, light, overlay, entity, e.getKey(), e.getValue(), there, step);
        }
    }

    /** The other hand is striking with the sheath (weapon/WeaponFeel's second weapon). */
    private static boolean swingsSheath(LivingEntity entity) {
        var doing = com.noirm.client.anim.HumanoidAnimator.doing(entity);
        return doing != null && doing.move().startsWith("sheath_") && entity.getOffhandItem().isEmpty();
    }

    private boolean sheathInHand(PoseStack stack, MultiBufferSource buffers, int light, int overlay, T entity, ItemStack weapon) {
        Carry.Way way = Carry.way(weapon);
        if (way == null || way.sheath().isEmpty()) {
            return false;
        }
        boolean left = entity.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        stack.pushPose();
        getParentModel().translateToHand(entity.getMainArm().getOpposite(), stack);
        stack.mulPose(Axis.XP.rotationDegrees(-90f));
        stack.mulPose(Axis.YP.rotationDegrees(180f));
        stack.translate((left ? -1f : 1f) / 16f, 0.125f, -0.625f); // the grip in the palm, as the weapons themselves
        Minecraft.getInstance().getItemRenderer().render(weapon, left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left, stack, buffers, light, overlay, part(way.sheath()));
        stack.popPose();
        return true;
    }

    private void hang(PoseStack stack, MultiBufferSource buffers, int light, int overlay, T entity, WearSlot slot, ItemStack weapon, boolean there, float step) {
        Carry.Way way = Carry.way(weapon);
        if (way == null || !there && way.sheath().isEmpty()) {
            return;
        }
        stack.pushPose();
        if (getParentModel().young) {
            BendyModel.childBody(stack);
        }
        getParentModel().body.translateAndRotate(stack);
        if (slot == WearSlot.BACK) {
            // the handle over the right shoulder; what is too long for the legs stands higher
            float lean = way.tip() > 1.5f ? 156f : 148f, high = Math.max(0f, way.tip() * Mth.cos((180f - lean) * Mth.DEG_TO_RAD) - 1.32f);
            stack.translate(-3.9f / 16f, 0.4f / 16f - high, (way.sheath().isEmpty() ? 4.2f : 3.6f) / 16f);
            stack.mulPose(Axis.ZP.rotationDegrees(lean + step * 1.5f));
        } else {
            float side = slot == WearSlot.LEFT_HIP ? 1f : -1f;
            stack.translate(side * 5.3f / 16f, 8.6f / 16f, -2.2f / 16f);
            stack.mulPose(Axis.XP.rotationDegrees((way.tip() > 1.2f ? -112f : -128f) + step * 7f));
            stack.mulPose(Axis.ZP.rotationDegrees(side * 5f));
            stack.mulPose(Axis.YP.rotationDegrees(-90f));
        }
        stack.mulPose(Axis.XP.rotationDegrees(180f));
        var items = Minecraft.getInstance().getItemRenderer();
        if (there) {
            BakedModel body = way.body().isEmpty() ? items.getModel(weapon, entity.level(), entity, 0) : part(way.body());
            items.render(weapon, ItemDisplayContext.NONE, false, stack, buffers, light, overlay, body);
        }
        if (!way.sheath().isEmpty()) {
            items.render(weapon, ItemDisplayContext.NONE, false, stack, buffers, light, overlay, part(way.sheath()));
        }
        stack.popPose();
    }

    private static BakedModel part(String name) {
        return Minecraft.getInstance().getModelManager().getModel(Noirm.id("item/3d/" + name));
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class SheathModels {
        private SheathModels() {}

        @SubscribeEvent
        public static void registerSheaths(ModelEvent.RegisterAdditional event) {
            Carry.ways().values().stream().flatMap(w -> Stream.of(w.sheath(), w.body())).filter(n -> !n.isEmpty()).distinct().forEach(n -> event.register(Noirm.id("item/3d/" + n)));
        }
    }
}
