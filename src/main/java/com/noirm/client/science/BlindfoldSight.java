package com.noirm.client.science;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.ByakuganVision;
import com.noirm.science.TrainingGear;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Training blindfolded (docs/WAVE_SCIENCE.md): the world goes almost black, and what's alive nearby shows as a faint
 * shape of chakra, the way a ninja feels it. Clearer the closer it is; hostile things show warmer. Your hand and the
 * HUD stay.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class BlindfoldSight {
    /** How far chakra can be felt. */
    public static final double RANGE = 14;
    public static final int MAX_SHAPES = 16;
    private static final int DARK = 0xE6020306;

    private BlindfoldSight() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !TrainingGear.blindfolded(mc.player)) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        buffers.endBatch();
        // The dark: a box around the eye, inside faces, drawn first.
        VertexConsumer vc = ByakuganVision.silhouetteBuffer(buffers);
        box(vc, pose.last().pose(), 0.5f, DARK);
        float t = mc.level.getGameTime() + event.getPartialTick();
        List<LivingEntity> near = mc.level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(RANGE),
                e -> e != mc.player && e.isAlive() && !e.isInvisible());
        near.sort((a, b) -> Double.compare(a.distanceToSqr(mc.player), b.distanceToSqr(mc.player)));
        int shown = 0;
        for (LivingEntity e : near) {
            if (shown++ >= MAX_SHAPES) {
                break;
            }
            double d = e.distanceTo(mc.player);
            float clear = (float) Mth.clamp(1 - d / RANGE, 0.15, 1);
            float flicker = 0.85f + 0.15f * Mth.sin(t * 0.3f + e.getId());
            int a = (int) (0x70 * clear * flicker);
            int rgb = e instanceof Enemy ? 0xFFA070 : 0x8FD8FF;
            ByakuganVision.silhouette(e, event.getPartialTick(), cam, pose, buffers, (a << 24) | rgb);
        }
        ByakuganVision.flushSilhouettes(buffers);
    }

    private static void box(VertexConsumer vc, Matrix4f m, float s, int argb) {
        int a = argb >>> 24, r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        float[][] faces = {
                {-s, -s, -s, s, -s, -s, s, s, -s, -s, s, -s}, {-s, -s, s, -s, s, s, s, s, s, s, -s, s},
                {-s, -s, -s, -s, s, -s, -s, s, s, -s, -s, s}, {s, -s, -s, s, -s, s, s, s, s, s, s, -s},
                {-s, s, -s, s, s, -s, s, s, s, -s, s, s}, {-s, -s, -s, -s, -s, s, s, -s, s, s, -s, -s}};
        for (float[] f : faces) {
            for (int i = 0; i < 4; i++) {
                vc.vertex(m, f[i * 3], f[i * 3 + 1], f[i * 3 + 2]).color(r, g, b, a).endVertex();
            }
        }
    }
}
