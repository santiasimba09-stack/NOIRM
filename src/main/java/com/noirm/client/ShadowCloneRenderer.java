package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.client.workout.GymView;
import com.noirm.entity.ShadowClone;
import com.noirm.entity.SparringNinja;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Draws a shadow clone as an exact copy of its owner: a player's body, face, hair, clothes and height ({@link Likeness}); a ninja's clone as that ninja. */
public class ShadowCloneRenderer extends SparringNinjaRenderer {
    private final PlayerModel<SparringNinja> wide = model;
    private final PlayerModel<SparringNinja> slim = new BendyModel<>(true);

    public ShadowCloneRenderer(EntityRendererProvider.Context context) {
        super(context);
        addLayer(new SageLayer<>(this)); // what a player's skin can carry beside a ninja's
        addLayer(new CellsLayer<>(this));
        addLayer(new ProstheticLayer<>(this));
    }

    @Override
    public void render(SparringNinja ninja, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light) {
        Likeness.Copy copy = Likeness.of(ninja);
        model = copy != null && copy.slim() ? slim : wide;
        super.render(ninja, yaw, partialTick, poseStack, buffers, light);
        if (ninja instanceof ShadowClone clone) {
            job(clone, poseStack, buffers, light);
        }
    }

    /** Its owner knows who that is: the job stands there instead of the name. */
    @Override
    protected boolean shouldShowName(SparringNinja ninja) {
        var me = Minecraft.getInstance().player;
        return !(me != null && ninja instanceof ShadowClone clone && clone.shownJob() != null && clone.isOwnedBy(me) && me.distanceToSqr(clone) <= 12 * 12) && super.shouldShowName(ninja);
    }

    /** Over your own clones at work, close by: what they are at, and for how long still. Nobody else sees it: a copy gives nothing away. */
    private void job(ShadowClone clone, PoseStack pose, MultiBufferSource buffers, int light) {
        var me = Minecraft.getInstance().player;
        String[] shown = clone.shownJob();
        if (me == null || shown == null || shown.length < 2 || !clone.isOwnedBy(me) || Minecraft.getInstance().options.hideGui || me.distanceToSqr(clone) > 12 * 12) {
            return;
        }
        com.noirm.clone.CloneJob.Order order = com.noirm.clone.CloneJob.Order.of(shown[0]);
        long left = Math.max(0, (Long.parseLong(shown[1]) - clone.level().getGameTime()) / 20);
        var font = getFont();
        var text = net.minecraft.network.chat.Component.literal(order.job().glyph + " ").withStyle(s -> s.withColor(order.job().color & 0xFFFFFF))
                .append(order.label().copy().withStyle(net.minecraft.ChatFormatting.WHITE))
                .append(net.minecraft.network.chat.Component.literal("  " + left / 60 + ":" + (left % 60 < 10 ? "0" : "") + left % 60).withStyle(net.minecraft.ChatFormatting.GRAY));
        pose.pushPose();
        pose.translate(0, clone.getBbHeight() + 0.42, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(-0.016f, -0.016f, 0.016f);
        font.drawInBatch(text, -font.width(text) / 2f, 0, -1, false, pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0x50000000, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(SparringNinja ninja) {
        if (ninja instanceof ShadowClone clone) {
            ResourceLocation skin = Likeness.skin(clone);
            if (skin != null) {
                return skin;
            }
            PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null
                    : clone.ownerId().map(id -> Minecraft.getInstance().getConnection().getPlayerInfo(id)).orElse(null);
            if (info != null) {
                return info.getSkinLocation(); // its owner is somewhere else
            }
        }
        return super.getTextureLocation(ninja);
    }

    /** As tall as its owner: players are drawn a little smaller than ninjas. */
    @Override
    protected void scale(SparringNinja ninja, PoseStack poseStack, float partialTick) {
        super.scale(ninja, poseStack, partialTick);
        Likeness.Copy copy = Likeness.of(ninja);
        if (copy != null) {
            float size = 0.9375f * copy.height();
            poseStack.scale(size, size, size);
        }
    }

    @Override
    protected float bodySize(SparringNinja ninja, float partialTick) {
        Likeness.Copy copy = Likeness.of(ninja);
        return copy == null ? 1f : Mth.lerp(GymView.weight(ninja, partialTick), 1f, copy.height());
    }
}
