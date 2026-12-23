package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.rinnegan.RinneArts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** What grows between two palms before a little moon leaves them: a speck of black that everybody near can see. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class HandSeed {
    private static final String HOLDS = "rinne_seed";
    /** Who holds one (entity id), and since when (game time). */
    private static final Map<Integer, Long> HELD = new HashMap<>();

    private HandSeed() {}

    /** A body starts to move in some way: it takes the seed up, or lets go of it. */
    public static void moves(int id, ResourceLocation how) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && how.getPath().equals(HOLDS)) {
            HELD.put(id, mc.level.getGameTime());
        } else if (!HELD.isEmpty()) {
            HELD.remove(id);
        }
    }

    @SubscribeEvent
    public static void seeds(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || HELD.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            HELD.clear();
            return;
        }
        float partial = event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Iterator<Map.Entry<Integer, Long>> it = HELD.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Long> one = it.next();
            Entity body = mc.level.getEntity(one.getKey());
            float age = mc.level.getGameTime() - one.getValue() + partial;
            if (!(body instanceof LivingEntity holder) || !holder.isAlive() || age > 160 || age < 0) {
                it.remove();
                continue;
            }
            // whole when the moon is: from then on it beats like a heart
            float whole = Mth.clamp(age / (RinneArts.MOON - RinneArts.TAP), 0f, 1f), beat = whole < 1f ? 0f : 0.12f * (float) Math.pow(Math.max(0f, Mth.sin(age * 0.42f)), 3);
            boolean own = body == event.getCamera().getEntity() && !event.getCamera().isDetached();
            float size = (own ? 0.10f : 0.15f) * (0.15f + 0.85f * whole * whole * (3 - 2 * whole)) * (1f + beat);
            Vec3 at = (own ? holder.getEyePosition(partial).add(holder.getViewVector(partial).scale(0.95)).add(holder.getUpVector(partial).scale(-0.26)) : palms(holder, partial)).subtract(eye);
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            LittleMoonRenderer.seed(stack, buffers, at.scale(-1), size, age * 1.4f, 0.25f * whole, 0f);
            stack.popPose();
        }
        buffers.endBatch();
    }

    /** The middle between the palms of {@code holder}, who is bent over them (tools/animgen, rinne_seed). */
    private static Vec3 palms(LivingEntity holder, float partial) {
        float yaw = Mth.rotLerp(partial, holder.yBodyRotO, holder.yBodyRot) * Mth.DEG_TO_RAD, tall = holder.getBbHeight() / 1.8f;
        return holder.getPosition(partial).add(-Mth.sin(yaw) * 0.64 * tall, 1.02 * tall, Mth.cos(yaw) * 0.64 * tall);
    }
}
