package com.noirm.client.speed;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.speed.SpeedSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Chimney smoke as one light column each. The game's own campfire smoke is dozens of separate things a chimney, each thinking for
 * itself every tick, and a village has a hundred chimneys (12 % of the time a frame took). A column is a few soft puffs drawn from the
 * clock alone, so it costs next to nothing, and it still stands over the roofs when the village is far away. Close by, the game's smoke is back.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class SmokeColumns {
    /** Under this many blocks the game's own smoke rises; between the two they change over. */
    private static final double OWN = 14, WHOLE = 26, GONE = 260;
    private static final int PUFFS = 14, FAR_PUFFS = 8;
    private static final float TALL = 13f, RISE_SECONDS = 11f;
    private static final RenderType SMOKE = RenderType.entityTranslucent(new ResourceLocation(Noirm.MOD_ID, "textures/environment/chimney_smoke.png"));

    /** Chimneys that burn, and when they last said so (game time). */
    private static final Map<BlockPos, Long> CHIMNEYS = new java.util.HashMap<>();
    private static Level of;

    private SmokeColumns() {}

    /** Asked by a burning campfire each tick (client): true when its smoke is ours to draw. */
    public static boolean takes(Level level, BlockPos pos, BlockState state) {
        BlockState under = level.getBlockState(pos.below());
        if (state.getValue(CampfireBlock.SIGNAL_FIRE) || !state.getValue(CampfireBlock.LIT)
                || !(under.is(Blocks.BRICKS) || under.is(Blocks.SANDSTONE) || under.is(Blocks.STONE_BRICKS))) {
            return false; // a camp, not a chimney
        }
        if (of != level) {
            of = level;
            CHIMNEYS.clear();
        }
        CHIMNEYS.put(pos.immutable(), level.getGameTime());
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(Vec3.atCenterOf(pos)) > (OWN + 4) * (OWN + 4);
    }

    @SubscribeEvent
    public static void smokeColumns(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || CHIMNEYS.isEmpty() || mc.level != of) {
            return;
        }
        Vec3 eye = event.getCamera().getPosition();
        long now = mc.level.getGameTime();
        List<BlockPos> shown = new ArrayList<>();
        for (Iterator<Map.Entry<BlockPos, Long>> it = CHIMNEYS.entrySet().iterator(); it.hasNext();) {
            Map.Entry<BlockPos, Long> chimney = it.next();
            BlockPos at = chimney.getKey();
            if (now - chimney.getValue() > 40 || now < chimney.getValue()) {
                it.remove(); // put out, or its land is gone
                continue;
            }
            double d = at.distToCenterSqr(eye);
            if (d > OWN * OWN && d < GONE * GONE && event.getFrustum().isVisible(new AABB(at.getX() - 3, at.getY(), at.getZ() - 3, at.getX() + 4, at.getY() + TALL + 2, at.getZ() + 4))) {
                shown.add(at);
            }
        }
        if (shown.isEmpty()) {
            return;
        }
        shown.sort(Comparator.comparingDouble((BlockPos p) -> p.distToCenterSqr(eye)).reversed()); // the far ones first: they show through the near ones
        int most = SpeedSettings.level().columns;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(SMOKE);
        Matrix4f pose = event.getPoseStack().last().pose();
        Matrix3f normal = event.getPoseStack().last().normal();
        Vector3f left = event.getCamera().getLeftVector(), up = event.getCamera().getUpVector();
        float seconds = (now % 72000 + event.getPartialTick()) / 20f;
        float wind = Mth.sin(seconds * 0.05f) * 0.6f;
        float lean = 0.10f + 0.05f * Mth.sin(seconds * 0.031f) + mc.level.getRainLevel(event.getPartialTick()) * 0.12f;
        for (int i = Math.max(0, shown.size() - most); i < shown.size(); i++) {
            BlockPos at = shown.get(i);
            float d = (float) Math.sqrt(at.distToCenterSqr(eye));
            float near = (float) Mth.clamp((d - OWN) / (WHOLE - OWN), 0, 1), away = 1f - Mth.clamp((d - (float) GONE * 0.7f) / ((float) GONE * 0.3f), 0f, 1f);
            column(out, pose, normal, at, eye, left, up, seconds, wind, lean, near * away, d > 90 ? FAR_PUFFS : PUFFS, LevelRenderer.getLightColor(mc.level, at.above(3)));
        }
        buffers.endBatch(SMOKE);
    }

    private static void column(VertexConsumer out, Matrix4f pose, Matrix3f normal, BlockPos at, Vec3 eye, Vector3f left, Vector3f up, float seconds, float wind,
                               float lean, float alpha, int puffs, int light) {
        int seed = at.hashCode() * 31;
        float own = (seed >>> 4 & 255) / 255f;
        float x0 = (float) (at.getX() + 0.5 - eye.x), y0 = (float) (at.getY() + 0.4 - eye.y), z0 = (float) (at.getZ() + 0.5 - eye.z);
        for (int i = puffs - 1; i >= 0; i--) {
            float age = Mth.frac(seconds / RISE_SECONDS + own + i / (float) puffs); // 0 leaves the chimney, 1 is gone
            int which = seed + i * 7919 + (int) (seconds / RISE_SECONDS + own + i / (float) puffs) * 104729;
            float side = ((which >>> 3 & 63) / 63f - 0.5f), depth = ((which >>> 9 & 63) / 63f - 0.5f);
            float h = TALL * (1f - (1f - age) * (1f - age) * 0.35f - (1f - age) * 0.65f);
            float drift = h * h * lean * 0.12f;
            float x = x0 + Mth.cos(wind) * drift + side * (0.2f + 1.3f * age) + 0.25f * Mth.sin(seconds * 0.7f + i * 2.1f) * age;
            float y = y0 + h;
            float z = z0 + Mth.sin(wind) * drift + depth * (0.2f + 1.3f * age);
            float size = (0.42f + 1.75f * (float) Math.pow(age, 0.75)) * (puffs == PUFFS ? 1f : 1.35f);
            float a = alpha * Math.min(1f, age * 9f) * (float) Math.pow(1f - age, 0.8) * 0.95f;
            if (a < 0.01f) {
                continue;
            }
            float turn = side * 3f + (depth > 0 ? 1 : -1) * age * 1.1f;
            float c = Mth.cos(turn) * size, s = Mth.sin(turn) * size;
            int cell = which >>> 15 & 3;
            float u = (cell & 1) * 0.5f, v = (cell >> 1) * 0.5f;
            float grey = 0.56f + 0.3f * age;
            corner(out, pose, normal, x, y, z, left, up, -c + s, -s - c, u, v + 0.5f, grey, a, light);
            corner(out, pose, normal, x, y, z, left, up, c + s, s - c, u + 0.5f, v + 0.5f, grey, a, light);
            corner(out, pose, normal, x, y, z, left, up, c - s, s + c, u + 0.5f, v, grey, a, light);
            corner(out, pose, normal, x, y, z, left, up, -c - s, -s + c, u, v, grey, a, light);
        }
    }

    private static void corner(VertexConsumer out, Matrix4f pose, Matrix3f normal, float x, float y, float z, Vector3f left, Vector3f up, float a, float b,
                               float u, float v, float grey, float alpha, int light) {
        out.vertex(pose, x - left.x() * a + up.x() * b, y - left.y() * a + up.y() * b, z - left.z() * a + up.z() * b).color(grey, grey, grey * 1.02f, alpha)
                .uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(normal, 0f, 1f, 0f).endVertex();
    }
}
