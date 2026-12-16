package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.dojutsu.kamui.KamuiVortex;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * A creature caught in a Kamui vortex twists toward its centre as the vortex fills: turned around the middle and
 * pulled thin, the way bodies bend into the swirl before they vanish (ch. 276, 502).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class KamuiTwist {
    private static final Set<LivingEntity> TWISTED = Collections.newSetFromMap(new WeakHashMap<>());

    private KamuiTwist() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void pre(RenderLivingEvent.Pre<?, ?> event) {
        if (event.isCanceled()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        KamuiVortex vortex = vortexOn(entity);
        if (vortex == null) {
            return;
        }
        float p = Mth.clamp(vortex.progress(), 0f, 1f);
        float closing = vortex.closing(event.getPartialTick());
        float twist = p * 0.55f + closing;
        if (twist <= 0.02f) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        float mid = entity.getBbHeight() * 0.5f;
        pose.translate(0, mid, 0);
        pose.mulPose(Axis.YP.rotationDegrees(twist * 220f + (entity.tickCount + event.getPartialTick()) * twist * 6f));
        float thin = Math.max(0.05f, 1f - 0.45f * twist);
        pose.scale(thin, Math.max(0.05f, 1f - 0.25f * twist), thin);
        pose.translate(0, -mid, 0);
        TWISTED.add(entity);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void post(RenderLivingEvent.Post<?, ?> event) {
        if (TWISTED.remove(event.getEntity())) {
            event.getPoseStack().popPose();
        }
    }

    private static KamuiVortex vortexOn(LivingEntity entity) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        for (KamuiVortex vortex : level.getEntitiesOfClass(KamuiVortex.class, entity.getBoundingBox().inflate(2.0))) {
            if (vortex.targetId() == entity.getId()) {
                return vortex;
            }
        }
        return null;
    }
}
