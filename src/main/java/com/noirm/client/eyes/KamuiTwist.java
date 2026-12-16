package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.dojutsu.kamui.KamuiVortex;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.WeakHashMap;

/**
 * A creature caught in a Kamui vortex twists toward its centre as the vortex fills: turned around the middle and
 * pulled thin, the way bodies bend into the swirl before they vanish (ch. 276, 502). The right eye's flash
 * ({@link KamuiVortex#flash}) twists the user in and back out as they warp or phase. A phased player passing a
 * wall twists the same way for a moment ({@link #start}, client only). While intangible (a veil,
 * {@link KamuiVortex#veil}) the body ripples gently, never still, so others can tell blows will pass through it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class KamuiTwist {
    /** Entities whose pose this class pushed in {@link #pre}, with the stack it was pushed on. */
    private static final java.util.Map<LivingEntity, PoseStack> TWISTED = new WeakHashMap<>();
    /** Client-only twists (a wall pass): entity → the level tick it ends. */
    private static final java.util.Map<LivingEntity, Long> LOCAL = new WeakHashMap<>();
    private static final int LOCAL_TICKS = 6;

    /** Twists {@code entity} for a moment on this client only. */
    public static void start(LivingEntity entity) {
        LOCAL.put(entity, entity.level().getGameTime() + LOCAL_TICKS);
    }

    private KamuiTwist() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void pre(RenderLivingEvent.Pre<?, ?> event) {
        if (event.isCanceled()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        float twist = twistOf(entity, event.getPartialTick());
        float ripple = twist <= 0.02f && veilOn(entity) != null ? 1f : 0f;
        if (twist <= 0.02f && ripple == 0f) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        if (ripple > 0f) {
            // Intangible: a slow wobble, wider one way then the other, like a reflection in moving water.
            float t = entity.tickCount + event.getPartialTick();
            float mid = entity.getBbHeight() * 0.5f;
            pose.translate(0, mid, 0);
            pose.scale(1f + 0.05f * Mth.sin(t * 0.31f), 1f + 0.02f * Mth.sin(t * 0.23f + 1f), 1f + 0.05f * Mth.cos(t * 0.27f));
            pose.mulPose(Axis.YP.rotationDegrees(3f * Mth.sin(t * 0.19f)));
            pose.translate(0, -mid, 0);
            TWISTED.put(entity, pose);
            return;
        }
        float mid = entity.getBbHeight() * 0.5f;
        pose.translate(0, mid, 0);
        pose.mulPose(Axis.YP.rotationDegrees(twist * 220f + (entity.tickCount + event.getPartialTick()) * twist * 6f));
        float thin = Math.max(0.05f, 1f - 0.45f * twist);
        pose.scale(thin, Math.max(0.05f, 1f - 0.25f * twist), thin);
        pose.translate(0, -mid, 0);
        TWISTED.put(entity, pose);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void post(RenderLivingEvent.Post<?, ?> event) {
        PoseStack pose = TWISTED.remove(event.getEntity());
        if (pose != null) {
            pose.popPose();
        }
    }

    /**
     * A guard: if another mod cancels the render after {@link #pre} pushed (Post then never fires), pop it here once
     * the entities are drawn, so the level's pose stack stays balanced.
     */
    @SubscribeEvent
    public static void afterEntities(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && !TWISTED.isEmpty()) {
            TWISTED.values().forEach(PoseStack::popPose);
            TWISTED.clear();
        }
    }

    /** The wall-pass twist on this client, 0 to 1 and back (0 = none). */
    static float localWave(LivingEntity entity, float partialTick) {
        Long end = LOCAL.get(entity);
        if (end == null) {
            return 0f;
        }
        float left = (end - entity.level().getGameTime() - partialTick) / LOCAL_TICKS;
        if (left <= 0f) {
            LOCAL.remove(entity);
            return 0f;
        }
        return Mth.sin(left * (float) Math.PI);
    }

    /** How twisted {@code entity} is right now (0 = not at all). */
    private static float twistOf(LivingEntity entity, float partialTick) {
        KamuiVortex vortex = vortexOn(entity);
        if (vortex != null) {
            if (vortex.mode() == 3) {
                return 0.5f * vortex.flashWave(partialTick); // the right eye: in and back out
            }
            return Mth.clamp(vortex.progress(), 0f, 1f) * 0.55f + vortex.closing(partialTick);
        }
        return 0.4f * localWave(entity, partialTick);
    }

    /** The swirl on {@code entity} (a charge or a flash), never its veil. */
    static KamuiVortex vortexOn(LivingEntity entity) {
        return find(entity, false);
    }

    /** The veil on {@code entity} while it's intangible, or null. */
    static KamuiVortex veilOn(LivingEntity entity) {
        return find(entity, true);
    }

    private static KamuiVortex find(LivingEntity entity, boolean veil) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        for (KamuiVortex vortex : level.getEntitiesOfClass(KamuiVortex.class, entity.getBoundingBox().inflate(2.0))) {
            if (vortex.targetId() == entity.getId() && vortex.isVeil() == veil) {
                return vortex;
            }
        }
        return null;
    }
}
