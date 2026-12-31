package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.client.anim.WeaponStances;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * First-person arms that move like the third-person body: while you fight (combat mode, a move,
 * a guard) your view shows the model's real arms, seen from your eyes, so the stance's fists, a
 * jab, a palm strike or a sword cut look the same as from outside. Outside a fight, and when using
 * items (eating, bows), vanilla's hands are kept.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class FirstPersonArms {
    /** How far the arms are lifted and pushed forward in first person (blocks). */
    private static final float FP_LIFT = 0.08f;
    private static final float FP_FORWARD = 0.3f;

    private FirstPersonArms() {}

    @SubscribeEvent
    public static void renderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !mc.options.getCameraType().isFirstPerson() || player.isUsingItem() || player.isScoping()
                || player.isSpectator() || player.isSleeping() || player.isSwimming() || player.isInvisible()) {
            return;
        }
        ItemStack main = player.getMainHandItem();
        boolean bare = HumanoidAnimator.inRinneGesture(player); // the hands are the technique: whatever they hold is put away
        if (!main.isEmpty() && WeaponStances.kind(main) == null && !bare) {
            return; // tools, blocks, food: vanilla hands
        }
        // (In first person the body is never drawn, so decide from the inputs, not the animator's weights.)
        boolean fight = ClientCombat.isCombatMode() || ClientCombat.isGuarding() || HumanoidAnimator.hasRecentAction(player);
        if (!fight) {
            return;
        }
        event.setCanceled(true);
        if (event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return; // both arms are drawn once, with the main hand
        }
        NoirmPlayerRenderer renderer = NoirmPlayerRenderer.Swap.rendererFor(player);
        if (renderer == null || !(renderer.getModel() instanceof BendyModel<?> raw)) {
            return;
        }
        @SuppressWarnings("unchecked")
        BendyModel<net.minecraft.client.player.AbstractClientPlayer> model = (BendyModel<net.minecraft.client.player.AbstractClientPlayer>) raw;
        float partial = event.getPartialTick();
        pose(model, player, partial);
        draw(renderer, model, player, partial, event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
    }

    /** Runs the full animation for this frame, facing where the camera faces. */
    private static void pose(BendyModel<net.minecraft.client.player.AbstractClientPlayer> model, LocalPlayer player, float partial) {
        model.attackTime = player.getAttackAnim(partial);
        model.riding = player.isPassenger();
        model.young = false;
        model.crouching = player.isCrouching();
        model.rightArmPose = player.getMainHandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        model.leftArmPose = player.getOffhandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        float age = player.tickCount + partial;
        model.prepareMobModel(player, player.walkAnimation.position(partial), player.walkAnimation.speed(partial), partial);
        model.setupAnim(player, player.walkAnimation.position(partial), player.walkAnimation.speed(partial), age, 0f, 0f);
    }

    private static void draw(NoirmPlayerRenderer renderer, BendyModel<net.minecraft.client.player.AbstractClientPlayer> model, LocalPlayer player, float partial,
                             PoseStack poseStack, MultiBufferSource buffers, int light) {
        float want = HumanoidAnimator.inRinneGesture(player) ? inTheWay(model, player, partial, poseStack) : 0f;
        lowered += (want - lowered) * (want > lowered ? 0.6f : 0.15f);
        poseStack.pushPose();
        place(player, partial, poseStack, lowered);
        RenderType type = RenderType.entityTranslucent(player.getSkinTextureLocation());
        model.rightArm.render(poseStack, buffers.getBuffer(type), light, OverlayTexture.NO_OVERLAY);
        model.leftArm.render(poseStack, buffers.getBuffer(type), light, OverlayTexture.NO_OVERLAY);
        renderer.sleeves(poseStack, buffers, light, player, 3);
        MultiBufferSource lit = com.noirm.client.rinnegan.HungerView.lit(buffers, player, partial); // too much chakra under the skin
        if (lit != null) {
            model.rightArm.render(poseStack, lit.getBuffer(type), light, OverlayTexture.NO_OVERLAY);
            model.leftArm.render(poseStack, lit.getBuffer(type), light, OverlayTexture.NO_OVERLAY);
        }
        if (!HumanoidAnimator.inRinneGesture(player)) {
            item(model, player, HumanoidArm.RIGHT, com.noirm.client.wear.Drawing.shown(player, player.getMainHandItem()), poseStack, buffers, light);
            item(model, player, HumanoidArm.LEFT, com.noirm.client.wear.Drawing.sealing(player) ? ItemStack.EMPTY : player.getOffhandItem(), poseStack, buffers, light);
        }
        com.noirm.client.rinnegan.HoardLayer.draw(model, poseStack, buffers, player, partial); // rings of what was eaten
        com.noirm.client.eyes.HyugaLayer.firstPerson(model, poseStack, buffers, player, partial); // lion heads over the fists
        poseStack.popPose();
    }

    /** From the camera to the player's own model space, {@code down} lower than it stands. */
    private static void place(LocalPlayer player, float partial, PoseStack poseStack, float down) {
        float pitch = Mth.lerp(partial, player.xRotO, player.getXRot());
        // Lift the arms a little into view: from the real eye, fists at the chin sit just below the screen.
        poseStack.translate(0, FP_LIFT - down, -FP_FORWARD);
        // Camera space → the player's model space (the camera looks where the body faces).
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        poseStack.translate(0, -player.getEyeHeight(), 0);
        float height = PlayerSkins.renderHeight(player); // character creation height: the body is scaled too
        poseStack.scale(height, height, height);
        // (The camera's yaw and the body's yaw cancel out: the body faces where the camera faces.)
        NoirmPlayerRenderer.applyBody(HumanoidAnimator.bodyTransform(player, com.noirm.client.rinnegan.RinneOpening.clock(player, player.tickCount + partial),
                player.walkAnimation.position(partial), player.walkAnimation.speed(partial)), poseStack);
        poseStack.scale(-1f, -1f, 1f);
        poseStack.scale(0.9375f, 0.9375f, 0.9375f);
        poseStack.translate(0, -1.501f, 0);
    }

    /** How far the arms are let down now, so that hands before the face don't take the whole view away. */
    private static float lowered;

    /** How much lower they have to be for the elbows and hands that come close to the eyes to stay under the middle of the view. */
    private static float inTheWay(BendyModel<net.minecraft.client.player.AbstractClientPlayer> model, LocalPlayer player, float partial, PoseStack poseStack) {
        float most = 0f;
        poseStack.pushPose();
        place(player, partial, poseStack, 0f);
        for (HumanoidArm arm : HumanoidArm.values()) {
            for (int part = 0; part < 2; part++) {
                poseStack.pushPose();
                if (part == 0) {
                    (arm == HumanoidArm.LEFT ? model.leftArm : model.rightArm).translateAndRotate(poseStack);
                } else {
                    model.translateToHand(arm, poseStack);
                }
                org.joml.Vector3f at = poseStack.last().pose().transformPosition(new org.joml.Vector3f(0, part == 0 ? 0.3f : 0.55f, 0));
                poseStack.popPose();
                float ahead = -at.z, near = Mth.clamp((0.95f - ahead) / 0.25f, 0f, 1f);
                most = Math.max(most, near * (at.y + 0.24f + 0.5f * Math.max(0f, ahead)));
            }
        }
        poseStack.popPose();
        return Math.min(most, 1.3f);
    }

    /** A held item in the model's hand, placed like vanilla's third-person item layer. */
    private static void item(BendyModel<?> model, LocalPlayer player, HumanoidArm arm, ItemStack stack, PoseStack poseStack,
                             MultiBufferSource buffers, int light) {
        if (stack.isEmpty()) {
            return;
        }
        boolean left = arm == HumanoidArm.LEFT;
        poseStack.pushPose();
        model.translateToHand(arm, poseStack);
        poseStack.mulPose(Axis.XP.rotationDegrees(-90f));
        poseStack.mulPose(Axis.YP.rotationDegrees(180f));
        poseStack.translate((left ? -1f : 1f) / 16f, 0.125f, -0.625f);
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer().renderItem(player, stack,
                left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left, poseStack, buffers, light);
        poseStack.popPose();
    }
}
