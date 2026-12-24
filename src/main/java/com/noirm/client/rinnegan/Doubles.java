package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.client.ClientPowers;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.client.mind.MindFigures;
import com.noirm.player.ShinobiCapability;
import com.noirm.rinnegan.RinneShade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/**
 * The body an unseen shadow has: whoever casts it, hair, clothes, eyes and all, in black and white. A copy that only this client
 * knows is kept for each shadow; it runs where the shadow runs and strikes when it strikes.
 */
final class Doubles {
    private static final String[] BLOWS = {"strong_fist_jab", "rotating_kick", "elbow_strike", "axe_kick"};

    private final LivingEntity copy;
    private RinneShade.Mood was;
    private int ticked = -1, dressed;

    private Doubles(LivingEntity copy) {
        this.copy = copy;
    }

    /** The one of {@code shade}; null while its owner is nowhere to be seen (it is drawn as rings then). */
    static Doubles of(RinneShade shade) {
        if (shade.drawnAs instanceof Doubles known) {
            return known;
        }
        if (!(shade.level() instanceof ClientLevel level) || !(level.getEntity(shade.ownerId()) instanceof LivingEntity owner)) {
            return null;
        }
        LivingEntity copy = owner instanceof AbstractClientPlayer player ? new RemotePlayer(level, player.getGameProfile())
                : owner.getType().create(level) instanceof LivingEntity one ? one : null;
        if (copy == null) {
            return null;
        }
        copy.setId(-100_000 - shade.getId());
        Doubles made = new Doubles(copy);
        shade.drawnAs = made;
        made.dress(owner);
        made.stand(shade);
        copy.setOldPosAndRot();
        copy.yBodyRotO = copy.yHeadRotO = copy.yBodyRot;
        return made;
    }

    private void dress(LivingEntity owner) {
        var known = owner.getEntityData().getNonDefaultValues();
        if (known != null) {
            copy.getEntityData().assignValues(known);
        }
        if (owner instanceof AbstractClientPlayer theirs && copy instanceof AbstractClientPlayer mine) {
            ShinobiCapability.get(theirs).ifPresent(from -> ShinobiCapability.get(mine).ifPresent(to -> to.copyFrom(from)));
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            copy.setItemSlot(slot, owner.getItemBySlot(slot).copy());
        }
        ClientPowers.like(copy.getId(), owner.getId());
        copy.setInvisible(false);
        copy.setCustomNameVisible(false);
    }

    private void stand(RinneShade shade) {
        copy.setPos(shade.position());
        copy.setYRot(shade.getYRot());
        copy.yBodyRot = copy.yHeadRot = shade.getYRot();
        copy.setXRot(0);
        copy.setOnGround(true);
    }

    /** Once a tick, as if it lived. */
    private void tick(RinneShade shade) {
        if (ticked == shade.tickCount) {
            return;
        }
        ticked = shade.tickCount;
        copy.setOldPosAndRot();
        copy.yBodyRotO = copy.yBodyRot;
        copy.yHeadRotO = copy.yHeadRot;
        copy.tickCount++;
        stand(shade);
        double gone = copy.position().subtract(copy.xo, copy.yo, copy.zo).horizontalDistance();
        copy.setDeltaMovement(copy.getX() - copy.xo, 0, copy.getZ() - copy.zo);
        copy.setSprinting(gone > 0.24);
        copy.walkAnimation.update(Math.min(1f, (float) gone * 4f), 0.4f);
        RinneShade.Mood mood = shade.mood();
        if (mood != was && mood == RinneShade.Mood.WINDS) {
            HumanoidAnimator.playOnPlayer(copy.getId(), Noirm.id(BLOWS[Math.floorMod(shade.getId() + shade.tickCount / 40, BLOWS.length)]), RinneShade.WINDS + RinneShade.STRIKES + 4, shade.level().getGameTime());
        }
        was = mood;
        if (++dressed % 40 == 0 && shade.level().getEntity(shade.ownerId()) instanceof LivingEntity owner) {
            dress(owner);
        }
    }

    /** At the stack's place, which is where the shadow stands. {@code there}: 0-1, it steps out of its owner. */
    boolean draw(PoseStack stack, MultiBufferSource buffers, RinneShade shade, float partial, float there, boolean mine) {
        tick(shade);
        MultiBufferSource ink = MindFigures.inked(buffers, there, !mine);
        if (ink == null) {
            return false;
        }
        @SuppressWarnings("unchecked")
        EntityRenderer<Entity> renderer = (EntityRenderer<Entity>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer((Entity) copy);
        stack.pushPose();
        try {
            PaleBody.drawing(() -> renderer.render(copy, Mth.rotLerp(partial, copy.yRotO, copy.getYRot()), partial, stack, ink, LightTexture.FULL_BRIGHT));
        } catch (RuntimeException e) {
            return false;
        } finally {
            stack.popPose();
        }
        return true;
    }

    void forget() {
        ClientPowers.forget(copy.getId());
        HumanoidAnimator.forgetPlayer(copy.getId());
    }
}
