package com.noirm.client.wear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.entity.SparringNinja;
import com.noirm.sound.NoirmSounds;
import com.noirm.wear.Carry;
import com.noirm.wear.WearSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * Weapons come from where they hang (docs/WAVE_WARDROBE.md): the hand goes to the handle on the hip or over the shoulder, and only then is the
 * weapon in it; put away, it goes back the same way. Everybody's own client shows it, from what they hold: nothing waits for it, and a blow struck
 * meanwhile simply has the weapon in the hand.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class Drawing {
    private static final Map<LivingEntity, Hands> HANDS = com.noirm.data.BodyMaps.weak();

    /** What somebody's main hand is doing. {@code from}: what the hand has while it is on its way to the body. */
    private static final class Hands {
        private ItemStack now = ItemStack.EMPTY;
        private ItemStack from = ItemStack.EMPTY;
        private String move = "";
        private int left, grab;
    }

    private Drawing() {}

    @SubscribeEvent
    public static void drawTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused()) {
            return;
        }
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof Player || e instanceof SparringNinja) {
                tick((LivingEntity) e);
            }
        }
    }

    private static void tick(LivingEntity who) {
        ItemStack held = who instanceof SparringNinja ninja && resting(ninja) ? ItemStack.EMPTY : who.getMainHandItem();
        Hands hands = HANDS.get(who);
        if (hands == null) {
            hands = new Hands();
            hands.now = held;
            HANDS.put(who, hands);
            return;
        }
        if (hands.left > 0) {
            hands.left--;
        }
        if (held == hands.now || ItemStack.isSameItem(held, hands.now)) {
            hands.now = held;
            return;
        }
        Carry.Way draws = Carry.way(held), puts = Carry.way(hands.now);
        ItemStack before = hands.now;
        hands.now = held;
        hands.left = 0;
        if (draws == null && puts == null || who.isInvisible() || who.isSleeping() || who instanceof Player player && HumanoidAnimator.hasRecentAction(player) && !busyDrawing(who)) {
            return;
        }
        ItemStack weapon = draws != null ? held : before;
        WearSlot at = WornBy.hangs(who, weapon);
        if (at == null) {
            return;
        }
        boolean big = (draws != null ? draws : puts).big();
        hands.move = (draws != null ? "draw_" : "sheathe_") + (at == WearSlot.BACK ? big ? "big" : "back" : at == WearSlot.LEFT_HIP ? "hip" : "hip_right");
        int ticks = draws != null ? big ? 12 : 7 : big ? 10 : 7;
        hands.left = ticks;
        hands.from = draws != null ? ItemStack.EMPTY : before;
        hands.grab = Math.round(ticks * (draws != null ? 0.55f : 0.35f)); // ticks left when the weapon changes places
        HumanoidAnimator.playHere(who, Noirm.id(hands.move), ticks);
        SoundEvent sound = big ? NoirmSounds.WEAPON_DRAW_BIG.get() : draws != null ? NoirmSounds.WEAPON_DRAW.get() : NoirmSounds.WEAPON_SHEATHE.get();
        who.level().playLocalSound(who.getX(), who.getY() + 1, who.getZ(), sound, who.getSoundSource(), 0.5f, 0.95f + who.getRandom().nextFloat() * 0.1f, false);
    }

    private static boolean busyDrawing(LivingEntity who) {
        HumanoidAnimator.Doing doing = HumanoidAnimator.doing(who);
        return doing != null && (doing.move().startsWith("draw_") || doing.move().startsWith("sheathe_"));
    }

    /** A ninja with nothing to fight carries the weapon instead of holding it. */
    public static boolean resting(SparringNinja ninja) {
        return !ninja.isFighting() && !ninja.isAggressive() && Carry.way(ninja.getMainHandItem()) != null;
    }

    /** Making seals with both hands: what they held hangs in its place meanwhile (one-handed seals leave the weapon where it is). */
    public static boolean sealing(LivingEntity who) {
        HumanoidAnimator.Doing doing = HumanoidAnimator.doing(who);
        return doing != null && (doing.move().startsWith("seals_") || doing.move().equals("cast_seals"));
    }

    /** What is in somebody's main hand to look at: not yet the weapon they reach for, or still the one they put away. */
    public static ItemStack shown(LivingEntity who, ItemStack held) {
        if (sealing(who)) {
            return ItemStack.EMPTY;
        }
        Hands hands = HANDS.get(who);
        if (hands != null && hands.left > hands.grab && busyDrawing(who)) {
            return hands.from;
        }
        return who instanceof SparringNinja ninja && resting(ninja) ? ItemStack.EMPTY : held;
    }

    /**
     * One of our solid weapons in a hand, as Minecraft's own layer places it, but at rest its tip sinks: with the arm hanging, a sword held straight
     * ahead looks like a finger pointing at somebody. True if it was one.
     */
    public static boolean hold(LivingEntity who, EntityModel<?> model, ItemStack stack, ItemDisplayContext how, HumanoidArm arm, PoseStack pose, MultiBufferSource buffers,
                               int light, ItemInHandRenderer items) {
        Carry.Way way = Carry.shape(stack);
        if (way == null || !(model instanceof ArmedModel armed)) {
            return false;
        }
        boolean left = arm == HumanoidArm.LEFT;
        float down = way.big() || !way.hangs() ? 0f : HumanoidAnimator.loose(who) * (arm == who.getMainArm() ? 1f : who.getOffhandItem() == stack ? 1f : 0f);
        pose.pushPose();
        armed.translateToHand(arm, pose);
        pose.mulPose(Axis.XP.rotationDegrees(-90f));
        pose.mulPose(Axis.YP.rotationDegrees(180f));
        pose.translate((left ? -1f : 1f) / 16f, 0.125f, -0.625f);
        float[] wrist = HumanoidAnimator.wrist(who, !left);
        if (wrist != null) {
            // the turn is written in the forearm's own space (down the arm +y, ahead -z); here we already stand in the item's
            pose.translate(0, GRIP_Y, GRIP_Z);
            pose.mulPose(Axis.YP.rotationDegrees(-180f));
            pose.mulPose(Axis.XP.rotationDegrees(90f));
            pose.mulPose(new org.joml.Quaternionf().rotationZYX(wrist[2], wrist[1], wrist[0]));
            pose.mulPose(Axis.XP.rotationDegrees(-90f));
            pose.mulPose(Axis.YP.rotationDegrees(180f));
            pose.translate(0, -GRIP_Y, -GRIP_Z);
        }
        if (down > 0f) {
            pose.translate(0, GRIP_Y, GRIP_Z);
            pose.mulPose(Axis.XP.rotationDegrees(LOOSE * down));
            pose.translate(0, -GRIP_Y, -GRIP_Z);
        }
        items.renderItem(who, stack, how, left, pose, buffers, light);
        pose.popPose();
        return true;
    }

    /** Where the middle of the grip is in the hand (the solid models' own display transform), and how far a carried sword's tip sinks (degrees). */
    private static final float GRIP_Y = -1.33f / 16f, GRIP_Z = 1.44f / 16f, LOOSE = -46f;

    /** The hands' things, as this class says. */
    public static class HandLayer<T extends LivingEntity, M extends EntityModel<T> & ArmedModel & HeadedModel> extends ItemInHandLayer<T, M> {
        private final ItemInHandRenderer items;

        public HandLayer(RenderLayerParent<T, M> parent, ItemInHandRenderer items) {
            super(parent, items);
            this.items = items;
        }

        @Override
        protected void renderArmWithItem(LivingEntity who, ItemStack stack, ItemDisplayContext how, HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light) {
            ItemStack seen = arm == who.getMainArm() ? shown(who, stack) : sealing(who) ? ItemStack.EMPTY : stack;
            if (!hold(who, getParentModel(), seen, how, arm, pose, buffers, light, items)) {
                super.renderArmWithItem(who, seen, how, arm, pose, buffers, light);
            }
        }
    }
}
