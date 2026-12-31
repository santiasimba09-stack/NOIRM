package com.noirm.client.science;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** The moon's road on the lake of a dream: broken strokes of light from the far bank (north, where the moon hangs) to whoever looks. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class DreamWater {
    private static final int STROKES = 150;
    private static final float REACH = 36f, LEVEL = com.noirm.science.Simulator.ARENA_Y - 1 + 0.9f;

    private DreamWater() {}

    @SubscribeEvent
    public static void moonOnTheWater(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !DreamSky.inside()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = event.getCamera().getPosition();
        if (eye.y < LEVEL + 0.1) {
            return;
        }
        float time = mc.level.getGameTime() % 24000 + event.getPartialTick();
        Matrix4f m = event.getPoseStack().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        float y = (float) (LEVEL - eye.y);
        double first = Math.floor(eye.z / 0.25) * 0.25; // the strokes stay where they are in the world; the road follows the eye
        for (int i = 4; i < STROKES; i++) {
            double wz = first - i * 0.25;
            float far = (float) (eye.z - wz), seed = Mth.frac(Mth.sin((float) (wz * 4 % 1000) * 12.9898f) * 43758.547f);
            float sway = Mth.sin(time * 0.05f + seed * 40f) * 0.5f + Mth.sin(time * 0.021f + (float) wz) * 0.5f;
            float wide = 0.35f + far * 0.085f, half = wide * (0.25f + 0.75f * seed) * (0.75f + 0.25f * sway), x = sway * wide * 0.45f + (seed - 0.5f) * wide * 0.6f;
            at.set(eye.x + x, LEVEL, wz);
            if (mc.level.getFluidState(at).isEmpty() || !mc.level.getBlockState(at.above()).isAir()) {
                continue;
            }
            int alpha = (int) (150 * (0.35f + 0.65f * Math.abs(sway)) * Mth.clamp((REACH - far) / 8f, 0f, 1f) * Mth.clamp(far / 5f, 0.2f, 1f));
            float z = (float) (wz - eye.z), deep = 0.05f + 0.05f * seed;
            b.vertex(m, x - half, y, z).color(240, 226, 190, 0).endVertex(); // a stroke: pointed at both ends
            b.vertex(m, x, y, z - deep).color(240, 226, 190, alpha).endVertex();
            b.vertex(m, x + half, y, z).color(240, 226, 190, 0).endVertex();
            b.vertex(m, x, y, z + deep).color(240, 226, 190, alpha).endVertex();
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
